package com.fluentfast.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class SessionActivity : Activity() {
    private val reqMic = 7

    private var mode = "daily"
    private var items: List<Item> = emptyList()
    private var index = 0
    private var answeredCount = 0
    private var correctCount = 0
    private val wpms = mutableListOf<Int>()
    private var mistakeIds = setOf<String>()

    private lateinit var progress: Progress
    private lateinit var scroll: ScrollView
    private lateinit var content: LinearLayout
    private lateinit var counter: TextView
    private lateinit var bar: ProgressBar

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null
    private var pendingListen: (() -> Unit)? = null
    private var shownAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        styleWindow()
        progress = Progress(this)
        mode = intent.getStringExtra("mode") ?: "daily"
        loadItems()
        if (items.isEmpty()) {
            Toast.makeText(this, "Nothing to practise here yet.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.setLanguage(Locale.US)
                tts?.setSpeechRate(0.95f)
                ttsReady = true
            }
        }

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Colors.BG)

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(dp(12), dp(10), dp(20), dp(6))
        val close = label("✕", 22f, Colors.SUB)
        close.setPadding(dp(10), dp(6), dp(14), dp(6))
        close.setOnClickListener { finish() }
        top.addView(close)
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        bar.progressTintList = ColorStateList.valueOf(Colors.PRIMARY)
        top.addView(bar, weightLp())
        counter = label("", 14f, Colors.SUB, true)
        counter.setPadding(dp(12), 0, 0, 0)
        top.addView(counter)
        root.addView(top)

        scroll = ScrollView(this)
        content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(20), dp(8), dp(20), dp(40))
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(root)
        showItem()
    }

    private fun loadItems() {
        items = SessionBuilder.build(this, mode)
        mistakeIds = progress.mistakes().keys.toSet()
        index = 0
        answeredCount = 0
        correctCount = 0
        wpms.clear()
    }

    override fun onDestroy() {
        stopListening()
        tts?.shutdown()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ flow

    private fun record(item: Item, ok: Boolean) {
        progress.record(item, ok)
        answeredCount++
        if (ok) correctCount++
    }

    private fun next() {
        index++
        showItem()
    }

    private fun showItem() {
        stopListening()
        tts?.stop()
        content.removeAllViews()
        scroll.scrollTo(0, 0)
        bar.max = items.size
        if (index >= items.size) {
            showSummary()
            return
        }
        bar.progress = index
        counter.text = "${index + 1} / ${items.size}"
        val item = items[index]
        shownAt = SystemClock.elapsedRealtime()

        val title = when (item.category) {
            "verbs" -> "RIGHT VERB"
            "choose" -> "RIGHT SENTENCE"
            "fix" -> "FIX THE MISTAKE"
            else -> "SPEAK IT"
        }
        val chipRow = LinearLayout(this)
        chipRow.orientation = LinearLayout.HORIZONTAL
        chipRow.addView(chip(title, Colors.PRIMARY_SOFT, Colors.PRIMARY))
        if (item.id in mistakeIds) {
            val r = chip("REVIEW", Colors.ORANGE_SOFT, Colors.ORANGE)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.leftMargin = dp(8)
            chipRow.addView(r, lp)
        }
        content.addView(chipRow, vlp(8))

        if (item.kind == Kind.MCQ) showMcq(item) else showSpeak(item)
    }

    private fun chip(text: String, bg: Int, fg: Int): TextView {
        val c = label(text, 11f, fg, true)
        c.letterSpacing = 0.08f
        c.setPadding(dp(10), dp(4), dp(10), dp(4))
        c.background = roundRect(bg, 20)
        return c
    }

    // ------------------------------------------------------------------ multiple choice

    private fun showMcq(item: Item) {
        val instruction = when (item.category) {
            "verbs" -> "Choose the right word"
            "choose" -> "What is the best thing to say?"
            else -> "This sentence is wrong. Which one is correct?"
        }
        content.addView(label(instruction, 14f, Colors.SUB), vlp(14))
        val promptText = if (item.category == "fix") "❌  ${item.prompt}" else item.prompt
        content.addView(label(promptText, 22f, Colors.TEXT, true), vlp(6))

        val options = (item.wrong + item.answer).shuffled()
        val buttons = mutableListOf<TextView>()
        val after = LinearLayout(this)
        after.orientation = LinearLayout.VERTICAL
        var answered = false

        for (opt in options) {
            val b = option(opt)
            b.setOnClickListener {
                if (!answered) {
                    answered = true
                    val ok = opt == item.answer
                    val secs = (SystemClock.elapsedRealtime() - shownAt) / 1000.0
                    for ((i, bt) in buttons.withIndex()) {
                        when {
                            options[i] == item.answer -> paint(bt, Colors.GREEN_SOFT, Colors.GREEN, "✓  ")
                            bt === b -> paint(bt, Colors.RED_SOFT, Colors.RED, "✗  ")
                            else -> bt.alpha = 0.45f
                        }
                    }
                    record(item, ok)
                    mcqFeedback(after, item, ok, secs)
                }
            }
            buttons.add(b)
            content.addView(b, vlp(10))
        }
        content.addView(after, vlp(14))
    }

    private fun option(text: String): TextView {
        val t = label(text, 17f, Colors.TEXT)
        t.setPadding(dp(16), dp(14), dp(16), dp(14))
        t.background = RippleDrawable(
            ColorStateList.valueOf(0x22000000),
            roundRect(Colors.CARD, 14, Colors.BORDER), null
        )
        t.isClickable = true
        return t
    }

    private fun paint(t: TextView, bg: Int, fg: Int, prefix: String) {
        t.background = roundRect(bg, 14, fg)
        t.setTextColor(fg)
        t.text = prefix + t.text
    }

    private fun mcqFeedback(box: LinearLayout, item: Item, ok: Boolean, secs: Double) {
        val time = String.format(Locale.US, "%.1f", secs)
        val verdict = if (ok) {
            if (secs < 6) "✓ Correct!  ⚡ $time s — fast!" else "✓ Correct!  ($time s — try to answer faster)"
        } else "✗ Not quite."
        box.addView(label(verdict, 18f, if (ok) Colors.GREEN else Colors.RED, true))

        val sentenceCard = card(Colors.GREEN_SOFT)
        sentenceCard.addView(label("Correct sentence", 12f, Colors.GREEN, true))
        sentenceCard.addView(label(item.fullSentence(), 18f, Colors.TEXT, true), vlp(4))
        box.addView(sentenceCard, vlp(10))

        if (item.tip.isNotEmpty()) {
            val tip = card(Colors.ORANGE_SOFT)
            tip.addView(label("💡 ${item.tip}", 15f, Colors.TEXT))
            box.addView(tip, vlp(10))
        }

        box.addView(label("Now say the correct sentence out loud 👇", 14f, Colors.SUB), vlp(14))
        val status = label("", 15f, Colors.SUB)
        val result = LinearLayout(this)
        result.orientation = LinearLayout.VERTICAL

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(button("🔊 Listen", Colors.PRIMARY_SOFT, Colors.PRIMARY) { speak(item.fullSentence()) }, weightLp())
        row.addView(button("🎤 Say it", Colors.PRIMARY_SOFT, Colors.PRIMARY) {
            listen(status) { results, secsSpoken ->
                val e = Grader.grade(item.fullSentence(), emptyList(), results, 0.75)
                showSayItResult(result, item.fullSentence(), e, secsSpoken)
            }
        }, weightLp(10))
        box.addView(row, vlp(8))
        box.addView(status, vlp(8))
        box.addView(result, vlp(4))

        box.addView(button("Next  →", Colors.PRIMARY, Colors.WHITE) { next() }, vlp(16))
        scrollDown()
    }

    private fun showSayItResult(box: LinearLayout, target: String, e: Eval, secs: Double) {
        box.removeAllViews()
        val c = card(if (e.pass) Colors.GREEN_SOFT else Colors.RED_SOFT)
        c.addView(
            label(
                if (e.pass) "✓ Well said!" else "Not the same yet — listen and try again.",
                16f, if (e.pass) Colors.GREEN else Colors.RED, true
            )
        )
        c.addView(label("You said: \"${e.said.ifEmpty { "…" }}\"", 15f, Colors.TEXT), vlp(4))
        if (!e.pass) c.addView(label("Target: \"$target\"", 15f, Colors.SUB), vlp(4))
        speedLine(e.said, secs)?.let { c.addView(it, vlp(6)) }
        box.addView(c)
        scrollDown()
    }

    // ------------------------------------------------------------------ speaking task

    private fun showSpeak(item: Item) {
        content.addView(label("Say this in English, out loud:", 14f, Colors.SUB), vlp(14))
        content.addView(label(item.prompt, 21f, Colors.TEXT, true), vlp(6))

        val hintText = item.keywords.joinToString("  •  ") { "\"" + it.split("/").first().trim() + "\"" }
        val hint = label("", 14f, Colors.ORANGE)
        if (hintText.isNotEmpty()) {
            val hintBtn = label("💡 Show hint", 14f, Colors.PRIMARY, true)
            hintBtn.setPadding(0, dp(10), 0, dp(4))
            hintBtn.setOnClickListener { hint.text = "Use: $hintText" }
            content.addView(hintBtn, vlp(4))
            content.addView(hint)
        }

        val status = label("", 15f, Colors.SUB)
        val result = LinearLayout(this)
        result.orientation = LinearLayout.VERTICAL
        val nextBox = LinearLayout(this)
        nextBox.orientation = LinearLayout.VERTICAL
        var first = true

        lateinit var mic: TextView
        mic = button("🎤  Tap and speak", Colors.PRIMARY, Colors.WHITE) {
            listen(status) { results, secs ->
                val minOverlap = if (item.keywords.isEmpty()) 0.7 else 0.35
                val e = Grader.grade(item.answer, item.keywords, results, minOverlap)
                if (first) {
                    first = false
                    record(item, e.pass)
                }
                showSpeakResult(result, item, e, secs)
                mic.text = "🎤  Try again"
                showNext(nextBox)
            }
        }
        content.addView(mic, vlp(18))
        content.addView(status, vlp(8))

        val reveal = label("Show the answer", 14f, Colors.PRIMARY, true)
        reveal.gravity = Gravity.CENTER
        reveal.setPadding(0, dp(10), 0, dp(10))
        reveal.setOnClickListener {
            if (first) {
                first = false
                record(item, false)
            }
            showModel(result, item)
            showNext(nextBox)
        }
        content.addView(reveal, vlp(4))
        content.addView(result, vlp(4))
        content.addView(nextBox)

        val skip = label("Can't speak right now? Skip →", 13f, Colors.SUB)
        skip.gravity = Gravity.CENTER
        skip.setPadding(0, dp(14), 0, dp(6))
        skip.setOnClickListener { next() }
        content.addView(skip, vlp(8))
    }

    private fun showNext(box: LinearLayout) {
        if (box.childCount > 0) return
        box.addView(button("Next  →", Colors.PRIMARY, Colors.WHITE) { next() }, vlp(14))
    }

    private fun showSpeakResult(box: LinearLayout, item: Item, e: Eval, secs: Double) {
        box.removeAllViews()
        val c = card(if (e.pass) Colors.GREEN_SOFT else Colors.RED_SOFT)
        val title = when {
            e.pass -> "✓ Correct! Good sentence."
            e.missing.isNotEmpty() -> "Almost. You need to use: " + e.missing.joinToString(", ") { "\"$it\"" }
            else -> "Close — but a few words are different."
        }
        c.addView(label(title, 16f, if (e.pass) Colors.GREEN else Colors.RED, true))
        c.addView(label("You said: \"${e.said.ifEmpty { "…" }}\"", 15f, Colors.TEXT), vlp(6))
        speedLine(e.said, secs)?.let { c.addView(it, vlp(6)) }
        box.addView(c)
        showModel(box, item)
    }

    private fun showModel(box: LinearLayout, item: Item) {
        // avoid adding the model twice
        for (i in 0 until box.childCount) if (box.getChildAt(i).tag == "model") return
        val m = card()
        m.tag = "model"
        m.addView(label("A natural way to say it", 12f, Colors.GREEN, true))
        m.addView(label(item.answer, 18f, Colors.TEXT, true), vlp(4))
        if (item.tip.isNotEmpty()) m.addView(label("💡 ${item.tip}", 14f, Colors.SUB), vlp(6))
        m.addView(button("🔊 Listen", Colors.PRIMARY_SOFT, Colors.PRIMARY) { speak(item.answer) }, vlp(10))
        box.addView(m, vlp(10))
        scrollDown()
    }

    private fun speedLine(said: String, secs: Double): TextView? {
        val words = Grader.words(said).size
        if (secs < 0.6 || words < 3) return null
        val wpm = (words / secs * 60).toInt()
        wpms.add(wpm)
        progress.addWpm(wpm)
        val (msg, color) = when {
            wpm < 80 -> "slow — say it again, a bit faster" to Colors.ORANGE
            wpm < 110 -> "good — push a little faster" to Colors.PRIMARY
            else -> "fluent speed! 🚀" to Colors.GREEN
        }
        return label("⏱ Speed: $wpm words/min — $msg", 14f, color, true)
    }

    // ------------------------------------------------------------------ summary

    private fun showSummary() {
        progress.finishSession()
        bar.progress = items.size
        counter.text = "Done"
        val c = card()
        c.gravity = Gravity.CENTER_HORIZONTAL
        val big = label("🎉", 52f)
        big.gravity = Gravity.CENTER
        c.addView(big)
        val t = label("Session complete!", 24f, Colors.TEXT, true)
        t.gravity = Gravity.CENTER
        c.addView(t, vlp(6))
        val score = if (answeredCount == 0) "–" else "$correctCount / $answeredCount correct"
        val s = label(score, 18f, Colors.PRIMARY, true)
        s.gravity = Gravity.CENTER
        c.addView(s, vlp(10))
        if (wpms.isNotEmpty()) {
            val w = label("Average speaking speed: ${wpms.sum() / wpms.size} words/min", 15f, Colors.TEXT)
            w.gravity = Gravity.CENTER
            c.addView(w, vlp(6))
        }
        val st = label("🔥 Streak: ${progress.streak} day(s)", 15f, Colors.TEXT)
        st.gravity = Gravity.CENTER
        c.addView(st, vlp(6))
        val left = progress.mistakes().size
        val note = label(
            if (left > 0) "$left mistake(s) saved. They will come back until you get each one right twice."
            else "No saved mistakes. Excellent!",
            14f, Colors.SUB
        )
        note.gravity = Gravity.CENTER
        c.addView(note, vlp(10))
        content.addView(c, vlp(16))

        content.addView(button("Practice more", Colors.PRIMARY, Colors.WHITE) {
            loadItems()
            if (items.isEmpty()) finish() else showItem()
        }, vlp(16))
        content.addView(button("Home", Colors.PRIMARY_SOFT, Colors.PRIMARY) { finish() }, vlp(10))
    }

    // ------------------------------------------------------------------ voice

    private fun speak(text: String) {
        if (!ttsReady) {
            Toast.makeText(this, "Voice is not ready. Check Text-to-speech in phone settings.", Toast.LENGTH_SHORT).show()
            return
        }
        stopListening()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "fluent")
    }

    private fun stopListening() {
        recognizer?.let {
            try {
                it.cancel()
                it.destroy()
            } catch (e: Exception) {
                // ignore
            }
        }
        recognizer = null
    }

    private fun listen(status: TextView, onDone: (List<String>, Double) -> Unit) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingListen = { listen(status, onDone) }
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), reqMic)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.setTextColor(Colors.RED)
            status.text = "Speech recognition is not available. Please install or update the Google app."
            return
        }
        tts?.stop()
        stopListening()

        val itemIndex = index
        val r = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer = r
        var begin = 0L
        var end = 0L
        status.setTextColor(Colors.PRIMARY)
        status.text = "Getting ready…"

        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                status.text = "🔴 Listening… speak now"
            }

            override fun onBeginningOfSpeech() {
                begin = SystemClock.elapsedRealtime()
            }

            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                end = SystemClock.elapsedRealtime()
                status.text = "Checking…"
            }

            override fun onError(error: Int) {
                if (index != itemIndex) return
                status.setTextColor(Colors.RED)
                status.text = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        "Didn't catch that. Tap the mic and speak clearly."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Network problem. Check your internet (or download offline English in Google voice settings)."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "Microphone permission is needed."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                        "Microphone is busy. Try again in a moment."
                    else -> "Something went wrong (code $error). Try again."
                }
            }

            override fun onResults(results: Bundle?) {
                if (index != itemIndex) return
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: arrayListOf<String>()
                if (end == 0L) end = SystemClock.elapsedRealtime()
                val secs = if (begin > 0L && end > begin) (end - begin) / 1000.0 else 0.0
                status.text = ""
                if (list.isEmpty()) {
                    status.setTextColor(Colors.RED)
                    status.text = "Didn't catch that. Try again."
                    return
                }
                onDone(list, secs)
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, progress.accent)
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        r.startListening(intent)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != reqMic) return
        val action = pendingListen
        pendingListen = null
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            action?.invoke()
        } else {
            Toast.makeText(this, "Microphone permission is needed for speaking practice.", Toast.LENGTH_LONG).show()
        }
    }

    private fun scrollDown() {
        scroll.post { scroll.smoothScrollTo(0, content.bottom) }
    }
}
