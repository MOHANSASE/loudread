package com.loudread.alarm

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.WindowManager
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class RingingActivity : AppCompatActivity() {

    private lateinit var tvAlarmLabel: TextView
    private lateinit var tvTargetPhrase: TextView
    private lateinit var tvLoudnessStatus: TextView
    private lateinit var tvMatchStatus: TextView
    private lateinit var tvTranscript: TextView
    private lateinit var pbLoudness: ProgressBar
    private lateinit var pbMatch: ProgressBar
    private lateinit var btnSpeak: Button

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false

    private var rawWords = listOf<String>()
    private var normalizedTargetWords = listOf<String>()
    private var matchedFlags = BooleanArray(0)

    private var requiredLoudness = 65
    private var requiredMatchPct = 85
    private var peakLoudness = 0
    private var currentMatchPct = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        turnScreenOnAndKeyguardOff()
        setContentView(R.layout.activity_ringing)

        tvAlarmLabel = findViewById(R.id.tvRingingLabel)
        tvTargetPhrase = findViewById(R.id.tvTargetPhrase)
        tvLoudnessStatus = findViewById(R.id.tvLoudnessStatus)
        tvMatchStatus = findViewById(R.id.tvMatchStatus)
        tvTranscript = findViewById(R.id.tvSpokenTranscript)
        pbLoudness = findViewById(R.id.pbLoudness)
        pbMatch = findViewById(R.id.pbMatch)
        btnSpeak = findViewById(R.id.btnSpeakToDismiss)

        val config = AlarmStorage.load(this)
        val phrase = intent.getStringExtra("phrase") ?: config.phrase
        val label = intent.getStringExtra("label") ?: config.label
        requiredLoudness = intent.getIntExtra("loudness", config.loudnessThreshold)
        requiredMatchPct = intent.getIntExtra("match", config.matchThreshold)

        tvAlarmLabel.text = "$label — READ ALOUD TO DISMISS"
        rawWords = phrase.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        normalizedTargetWords = rawWords.map { normalizeWord(it) }
        matchedFlags = BooleanArray(normalizedTargetWords.size)

        renderTargetPhraseHighlight()
        updateMeters()

        btnSpeak.setOnClickListener {
            if (isListening) {
                stopVoiceListening()
            } else {
                startVoiceListening()
            }
        }
    }

    private fun startVoiceListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition service unavailable on device", Toast.LENGTH_LONG).show()
            return
        }
        isListening = true
        sendServiceAction(AlarmRingingService.ACTION_MUTE_SIREN)
        btnSpeak.text = "Listening... Speak Loudly Now! (Tap to Pause)"

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    // Convert Android SpeechRecognizer RMS dB (-2..12 dB typical range) to 0..100 loudness scale
                    val scaled = ((rmsdB + 2f) * 8.5f).roundToInt().coerceIn(0, 100)
                    if (scaled > peakLoudness) {
                        peakLoudness = scaled
                    }
                    pbLoudness.progress = max(scaled, peakLoudness)
                    updateMeters()
                    checkDismissCondition()
                }

                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    if (isListening) {
                        stopVoiceListening()
                    }
                }

                override fun onResults(results: Bundle?) {
                    handleSpeechBundle(results)
                    if (isListening) {
                        stopVoiceListening()
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    handleSpeechBundle(partialResults)
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val recIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        speechRecognizer?.startListening(recIntent)
    }

    private fun stopVoiceListening() {
        isListening = false
        speechRecognizer?.stopListening()
        sendServiceAction(AlarmRingingService.ACTION_RESUME_SIREN)
        btnSpeak.text = "Tap to Speak Out Loud (Mutes Siren While Listening)"
    }

    private fun handleSpeechBundle(bundle: Bundle?) {
        val matches = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        if (matches.isNullOrEmpty()) return
        val transcript = matches.joinToString(" ")
        tvTranscript.text = "\"${transcript}\""

        val spokenCounts = mutableMapOf<String, Int>()
        transcript.split(Regex("\\s+")).forEach { token ->
            val w = normalizeWord(token)
            if (w.isNotEmpty()) {
                spokenCounts[w] = (spokenCounts[w] ?: 0) + 1
            }
        }

        for (i in normalizedTargetWords.indices) {
            val targetW = normalizedTargetWords[i]
            val available = spokenCounts[targetW] ?: 0
            if (available > 0) {
                matchedFlags[i] = true
                spokenCounts[targetW] = available - 1
            }
        }

        renderTargetPhraseHighlight()
        updateMeters()
        checkDismissCondition()
    }

    private fun renderTargetPhraseHighlight() {
        val sb = SpannableStringBuilder()
        var matchedCount = 0
        for (i in rawWords.indices) {
            val start = sb.length
            sb.append(rawWords[i])
            val end = sb.length
            val color = if (matchedFlags[i]) Color.parseColor("#34D399") else Color.parseColor("#E2E8F0")
            sb.setSpan(ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (i < rawWords.size - 1) sb.append(" ")
            if (matchedFlags[i]) matchedCount++
        }
        tvTargetPhrase.text = sb
        val total = max(1, normalizedTargetWords.size)
        currentMatchPct = ((matchedCount * 100.0) / total).roundToInt()
        pbMatch.progress = min(100, currentMatchPct)
    }

    private fun updateMeters() {
        tvLoudnessStatus.text = "Peak Loudness: $peakLoudness% (Required: $requiredLoudness%)"
        tvMatchStatus.text = "Word Match: $currentMatchPct% (Required: $requiredMatchPct%)"
    }

    private fun checkDismissCondition() {
        if (peakLoudness >= requiredLoudness && currentMatchPct >= requiredMatchPct) {
            isListening = false
            speechRecognizer?.destroy()
            sendServiceAction(AlarmRingingService.ACTION_DISMISS)
            Toast.makeText(this, "Alarm Dismissed! Have a great day!", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun sendServiceAction(action: String) {
        val intent = Intent(this, AlarmRingingService::class.java).apply {
            this.action = action
        }
        startService(intent)
    }

    private fun normalizeWord(word: String): String {
        return word.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
    }

    private fun turnScreenOnAndKeyguardOff() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        super.onDestroy()
    }
}
