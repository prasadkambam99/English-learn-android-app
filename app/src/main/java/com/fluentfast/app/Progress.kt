package com.fluentfast.app

import android.content.Context
import java.util.TimeZone

class Progress(ctx: Context) {
    private val sp = ctx.getSharedPreferences("progress", Context.MODE_PRIVATE)

    private fun dayNumber(): Long {
        val now = System.currentTimeMillis()
        return (now + TimeZone.getDefault().getOffset(now)) / 86_400_000L
    }

    private fun set(key: String): MutableSet<String> =
        (sp.getStringSet(key, null) ?: emptySet()).toMutableSet()

    // ---- Streak ----
    val streak: Int
        get() {
            val last = sp.getLong("lastDay", -10L)
            return if (last >= dayNumber() - 1) sp.getInt("streak", 0) else 0
        }

    val practicedToday: Boolean
        get() = sp.getLong("lastDay", -10L) == dayNumber()

    fun finishSession() {
        val today = dayNumber()
        val last = sp.getLong("lastDay", -10L)
        val old = sp.getInt("streak", 0)
        val s = when (last) {
            today -> maxOf(old, 1)
            today - 1 -> old + 1
            else -> 1
        }
        sp.edit().putLong("lastDay", today).putInt("streak", s)
            .putInt("sessions", sp.getInt("sessions", 0) + 1).apply()
    }

    // ---- Mistakes (each wrong item must be answered right 2 times to leave) ----
    fun mistakes(): MutableMap<String, Int> {
        val m = mutableMapOf<String, Int>()
        for (e in set("mistakes")) {
            val i = e.lastIndexOf('=')
            if (i > 0) m[e.substring(0, i)] = e.substring(i + 1).toIntOrNull() ?: 1
        }
        return m
    }

    fun record(item: Item, correct: Boolean) {
        val m = mistakes()
        if (correct) {
            val c = m[item.id]
            if (c != null) {
                if (c <= 1) m.remove(item.id) else m[item.id] = c - 1
            }
        } else {
            m[item.id] = 2
        }
        val key = (if (correct) "r_" else "w_") + item.tag
        val tags = set("tags").apply { add(item.tag) }
        val seen = set("seen").apply { add(item.id) }
        sp.edit()
            .putStringSet("mistakes", m.map { "${it.key}=${it.value}" }.toSet())
            .putInt(key, sp.getInt(key, 0) + 1)
            .putStringSet("tags", tags)
            .putStringSet("seen", seen)
            .putInt("answered", sp.getInt("answered", 0) + 1)
            .apply()
    }

    fun seen(): Set<String> = set("seen")

    fun clearSeen(category: String) {
        val s = set("seen").filterNot { it.startsWith("$category:") }.toSet()
        sp.edit().putStringSet("seen", s).apply()
    }

    // ---- Weak topics ----
    private fun stats(tag: String): Pair<Int, Int> {
        val r = sp.getInt("r_$tag", 0)
        return r to (r + sp.getInt("w_$tag", 0))
    }

    fun isWeak(tag: String): Boolean {
        val (r, n) = stats(tag)
        return n >= 3 && r * 100 / n < 75
    }

    /** Topics with under 80% correct (at least 3 tries), weakest first. */
    fun weakTopics(): List<Pair<String, Int>> =
        set("tags").mapNotNull { t ->
            val (r, n) = stats(t)
            if (n >= 3) t to (r * 100 / n) else null
        }.filter { it.second < 80 }.sortedBy { it.second }

    val answered: Int get() = sp.getInt("answered", 0)

    // ---- Speaking speed ----
    fun addWpm(wpm: Int) {
        val list = recentWpm().toMutableList()
        list.add(wpm)
        while (list.size > 15) list.removeAt(0)
        sp.edit().putString("wpm", list.joinToString(",")).apply()
    }

    private fun recentWpm(): List<Int> =
        (sp.getString("wpm", "") ?: "").split(",").mapNotNull { it.trim().toIntOrNull() }

    val avgWpm: Int?
        get() {
            val l = recentWpm()
            return if (l.isEmpty()) null else l.sum() / l.size
        }

    // ---- Settings ----
    var accent: String
        get() = sp.getString("accent", "en-IN") ?: "en-IN"
        set(v) {
            sp.edit().putString("accent", v).apply()
        }
}
