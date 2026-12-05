package com.fluentfast.app

import android.content.Context
import java.util.Locale

enum class Kind { MCQ, SPEAK }

data class Item(
    val id: String,
    val kind: Kind,
    val category: String,
    val prompt: String,
    val answer: String,
    val wrong: List<String>,
    val tip: String,
    val tag: String,
    val keywords: List<String> = emptyList()
) {
    /** The full correct sentence, used for "Listen" and "Say it". */
    fun fullSentence(): String =
        if (category == "verbs") prompt.replace("___", answer) else answer
}

object Content {
    val categories = listOf("verbs", "choose", "fix", "speak")
    private var cache: Map<String, List<Item>>? = null

    fun all(ctx: Context): Map<String, List<Item>> {
        cache?.let { return it }
        val m = categories.associateWith { load(ctx, it) }
        cache = m
        return m
    }

    fun byId(ctx: Context): Map<String, Item> =
        all(ctx).values.flatten().associateBy { it.id }

    private fun load(ctx: Context, cat: String): List<Item> {
        val lines = try {
            ctx.assets.open("$cat.txt").bufferedReader().readLines()
        } catch (e: Exception) {
            emptyList()
        }
        val out = mutableListOf<Item>()
        var n = 0
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val p = line.split("|").map { it.trim() }
            n++
            if (cat == "speak") {
                if (p.size < 3) continue
                val kws = p[2].split(",").map { it.trim() }.filter { it.isNotEmpty() }
                out.add(
                    Item(
                        "$cat:$n", Kind.SPEAK, cat, p[0], p[1], emptyList(),
                        p.getOrElse(3) { "" }, p.getOrElse(4) { "speaking" }, kws
                    )
                )
            } else {
                if (p.size < 3) continue
                val wrong = p[2].split(";").map { it.trim() }.filter { it.isNotEmpty() }
                out.add(
                    Item(
                        "$cat:$n", Kind.MCQ, cat, p[0], p[1], wrong,
                        p.getOrElse(3) { "" }, p.getOrElse(4) { cat }
                    )
                )
            }
        }
        return out
    }
}

object SessionBuilder {
    fun build(ctx: Context, mode: String): List<Item> {
        val all = Content.all(ctx)
        val p = Progress(ctx)
        val byId = Content.byId(ctx)
        val mistakes = p.mistakes().keys.mapNotNull { byId[it] }

        return when (mode) {
            "review" -> mistakes.shuffled().take(15)
            "daily" -> {
                val due = mistakes.shuffled().take(4)
                val used = due.toMutableList()
                val verbs = pick(p, all["verbs"].orEmpty(), "verbs", 4, used); used += verbs
                val choose = pick(p, all["choose"].orEmpty(), "choose", 3, used); used += choose
                val fix = pick(p, all["fix"].orEmpty(), "fix", 3, used); used += fix
                val speak = pick(p, all["speak"].orEmpty(), "speak", 4, used)

                // Mistakes first, then mix: every third item is a speaking task.
                val mcq = (verbs + choose + fix).shuffled().toMutableList()
                val sp = speak.toMutableList()
                val out = due.toMutableList()
                var count = 0
                while (mcq.isNotEmpty() || sp.isNotEmpty()) {
                    count++
                    if ((count % 3 == 0 && sp.isNotEmpty()) || mcq.isEmpty()) out.add(sp.removeAt(0))
                    else out.add(mcq.removeAt(0))
                }
                out
            }
            else -> pick(p, all[mode].orEmpty(), mode, 10, emptyList())
        }
    }

    private fun pick(p: Progress, items: List<Item>, cat: String, n: Int, exclude: List<Item>): List<Item> {
        val ex = exclude.map { it.id }.toSet()
        val seen = p.seen()
        var pool = items.filter { it.id !in seen && it.id !in ex }
        if (pool.size < n) {
            p.clearSeen(cat)
            pool = items.filter { it.id !in ex }
        }
        // Weak topics get priority. Scores are computed once (stable sort).
        return pool
            .map { it to ((if (p.isWeak(it.tag)) -0.6 else 0.0) + Math.random()) }
            .sortedBy { it.second }
            .map { it.first }
            .take(n)
    }
}

data class Eval(val pass: Boolean, val said: String, val overlap: Double, val missing: List<String>)

object Grader {
    private val replacements = listOf(
        "won't" to "will not", "can't" to "can not", "cannot" to "can not",
        "shan't" to "shall not", "let's" to "let us", "gonna" to "going to",
        "wanna" to "want to", "n't" to " not", "'m" to " am", "'re" to " are",
        "'ve" to " have", "'ll" to " will", "'d" to " would", "'s" to " is"
    )
    private val nums = mapOf(
        "one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5",
        "six" to "6", "seven" to "7", "eight" to "8", "nine" to "9", "ten" to "10"
    )
    private val nonWord = Regex("[^a-z0-9 ]")
    private val spaces = Regex("\\s+")

    fun normalize(s: String): String {
        var t = " " + s.lowercase(Locale.US).replace('’', '\'').replace('‘', '\'') + " "
        for ((a, b) in replacements) t = t.replace(a, b)
        return t.replace(nonWord, " ").replace(spaces, " ").trim()
    }

    fun words(s: String): List<String> =
        normalize(s).split(" ").filter { it.isNotEmpty() }.map { nums[it] ?: it }

    private fun hasPhrase(said: List<String>, phrase: String): Boolean {
        val p = words(phrase)
        if (p.isEmpty()) return true
        val text = " " + said.joinToString(" ") + " "
        return text.contains(" " + p.joinToString(" ") + " ")
    }

    /** Picks the best of the recognizer's guesses and checks it. */
    fun grade(model: String, keywords: List<String>, results: List<String>, minOverlap: Double): Eval {
        val m = words(model).toSet()
        var best: Eval? = null
        val guesses = if (results.isEmpty()) listOf("") else results
        for (r in guesses) {
            val w = words(r)
            val ws = w.toSet()
            val overlap = if (m.isEmpty()) 1.0 else m.count { it in ws }.toDouble() / m.size
            val missing = keywords
                .filter { kw -> kw.split("/").none { alt -> hasPhrase(w, alt) } }
                .map { it.split("/").first().trim() }
            val e = Eval(missing.isEmpty() && overlap >= minOverlap, r, overlap, missing)
            val b = best
            if (b == null || score(e) > score(b)) best = e
        }
        return best ?: Eval(false, "", 0.0, keywords)
    }

    private fun score(e: Eval): Double = (if (e.pass) 10.0 else 0.0) - e.missing.size + e.overlap
}
