package com.fluentfast.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        styleWindow()
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Colors.BG)
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(20), dp(20), dp(20), dp(32))
        scroll.addView(root)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun open(mode: String) {
        if (mode == "review" && Progress(this).mistakes().isEmpty()) {
            Toast.makeText(this, "No mistakes to review. Great job!", Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(Intent(this, SessionActivity::class.java).putExtra("mode", mode))
    }

    private fun render() {
        root.removeAllViews()
        val p = Progress(this)
        val mistakes = p.mistakes().size

        root.addView(label("Fluent Fast", 30f, Colors.TEXT, true))
        root.addView(label("Speak correct English, faster. 10 minutes a day.", 15f, Colors.SUB), vlp(2))

        // Stats row
        val stats = LinearLayout(this)
        stats.orientation = LinearLayout.HORIZONTAL
        stats.addView(stat("🔥 ${p.streak}", "day streak"), weightLp())
        stats.addView(stat("📝 $mistakes", "to fix"), weightLp(10))
        stats.addView(stat("🗣 ${p.avgWpm ?: "–"}", "words / min"), weightLp(10))
        root.addView(stats, vlp(18))

        // Daily session card
        val daily = card(Colors.PRIMARY)
        daily.addView(label("Daily 10", 22f, Colors.WHITE, true))
        daily.addView(
            label(
                "About 10 minutes: verbs, real-life sentences, common mistakes and speaking. " +
                    "Your old mistakes and weak topics come first.",
                14f, 0xDDFFFFFF.toInt()
            ), vlp(4)
        )
        val dailyText = if (p.practicedToday) "✓ Done today — one more round" else "▶  Start today's practice"
        daily.addView(button(dailyText, Colors.WHITE, Colors.PRIMARY) { open("daily") }, vlp(14))
        root.addView(daily, vlp(18))

        // Modes
        root.addView(label("Practice one skill", 18f, Colors.TEXT, true), vlp(24))
        root.addView(modeCard("🔤", "Right Verb", "is/are, was/were, have been, did/does…", "verbs"), vlp(10))
        root.addView(modeCard("💬", "Right Sentence", "What to say in real situations", "choose"), vlp(10))
        root.addView(modeCard("🛠", "Fix the Mistake", "Common Indian-English errors", "fix"), vlp(10))
        root.addView(modeCard("🎤", "Speak It", "Say it out loud — grammar + speed check", "speak"), vlp(10))
        root.addView(modeCard("🔁", "Review Mistakes ($mistakes)", "Wrong answers come back until you get them right twice", "review"), vlp(10))

        // Weak topics
        val weak = p.weakTopics()
        val weakCard = card()
        weakCard.addView(label("🎯 Your weak topics", 17f, Colors.TEXT, true))
        if (weak.isEmpty()) {
            val msg = if (p.answered < 10) "Answer a few questions and your weak topics will show here."
            else "No weak topics right now. Nice!"
            weakCard.addView(label(msg, 14f, Colors.SUB), vlp(6))
        } else {
            for ((tag, pct) in weak.take(5)) {
                val color = if (pct < 50) Colors.RED else Colors.ORANGE
                weakCard.addView(label("•  $tag — $pct% correct", 15f, color), vlp(6))
            }
            weakCard.addView(label("Daily 10 gives you more of these automatically.", 13f, Colors.SUB), vlp(8))
        }
        root.addView(weakCard, vlp(24))

        // Rule of the day
        val verbs = Content.all(this)["verbs"].orEmpty()
        if (verbs.isNotEmpty()) {
            val day = (System.currentTimeMillis() / 86_400_000L).toInt()
            val item = verbs[day % verbs.size]
            val rule = card(Colors.ORANGE_SOFT)
            rule.addView(label("💡 Rule of the day — ${item.tag}", 15f, Colors.ORANGE, true))
            rule.addView(label(item.tip, 15f, Colors.TEXT), vlp(6))
            rule.addView(label("Example: ${item.fullSentence()}", 14f, Colors.SUB), vlp(6))
            root.addView(rule, vlp(14))
        }

        // Accent setting
        val accentName = if (p.accent == "en-IN") "Indian English" else "US English"
        val accent = button("🎙 Speech accent: $accentName (tap to change)", Colors.CARD, Colors.SUB) {
            p.accent = if (p.accent == "en-IN") "en-US" else "en-IN"
            render()
        }
        accent.textSize = 14f
        accent.background = roundRect(Colors.CARD, 14, Colors.BORDER)
        root.addView(accent, vlp(14))

        val how = label(
            "How to get fluent fast: do Daily 10 every day, always speak the answer out loud, " +
                "and try to speak a little faster each time (aim for 110+ words per minute).",
            13f, Colors.SUB
        )
        how.gravity = Gravity.CENTER
        root.addView(how, vlp(16))
    }

    private fun stat(big: String, small: String): LinearLayout {
        val c = card()
        c.setPadding(dp(10), dp(12), dp(10), dp(12))
        c.gravity = Gravity.CENTER_HORIZONTAL
        val b = label(big, 19f, Colors.TEXT, true)
        b.gravity = Gravity.CENTER
        val s = label(small, 12f, Colors.SUB)
        s.gravity = Gravity.CENTER
        c.addView(b)
        c.addView(s)
        return c
    }

    private fun modeCard(icon: String, title: String, sub: String, mode: String): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(16), dp(14), dp(16), dp(14))
        row.background = android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x22000000),
            roundRect(Colors.CARD, 16, Colors.BORDER), null
        )
        row.isClickable = true
        row.setOnClickListener { open(mode) }

        val ic = label(icon, 24f)
        ic.gravity = Gravity.CENTER
        ic.background = roundRect(Colors.PRIMARY_SOFT, 12)
        row.addView(ic, LinearLayout.LayoutParams(dp(48), dp(48)))

        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        texts.addView(label(title, 16f, Colors.TEXT, true))
        texts.addView(label(sub, 13f, Colors.SUB))
        row.addView(texts, weightLp(14))

        row.addView(label("›", 26f, Colors.SUB))
        return row
    }
}
