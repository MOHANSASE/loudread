package com.loudread.alarm

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import android.widget.TimePicker
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var timePicker: TimePicker
    private lateinit var etLabel: EditText
    private lateinit var etPhrase: EditText
    private lateinit var sbLoudness: SeekBar
    private lateinit var sbMatch: SeekBar
    private lateinit var tvLoudnessVal: TextView
    private lateinit var tvMatchVal: TextView
    private lateinit var tvStatusBanner: TextView

    private val presets = listOf(
        "I am wide awake now and ready to tackle every goal today with full energy",
        "My feet are on the floor and I will not go back to sleep this morning",
        "Discipline beats motivation every single morning so let us get moving right now",
        "Red leather yellow leather fresh French fried fish awake and alert"
    )
    private var presetIdx = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        requestNeededPermissions()

        timePicker = findViewById(R.id.timePicker)
        etLabel = findViewById(R.id.etAlarmLabel)
        etPhrase = findViewById(R.id.etWakePhrase)
        sbLoudness = findViewById(R.id.sbLoudness)
        sbMatch = findViewById(R.id.sbMatch)
        tvLoudnessVal = findViewById(R.id.tvLoudnessVal)
        tvMatchVal = findViewById(R.id.tvMatchVal)
        tvStatusBanner = findViewById(R.id.tvAlarmStatus)

        val saved = AlarmStorage.load(this)
        timePicker.hour = saved.hour
        timePicker.minute = saved.minute
        etLabel.setText(saved.label)
        etPhrase.setText(saved.phrase)
        sbLoudness.progress = saved.loudnessThreshold
        sbMatch.progress = saved.matchThreshold
        tvLoudnessVal.text = "Required Voice Loudness: ${saved.loudnessThreshold}%"
        tvMatchVal.text = "Required Word Match: ${saved.matchThreshold}%"
        updateStatusText(saved)

        sbLoudness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val p = progress.coerceAtLeast(30)
                tvLoudnessVal.text = "Required Voice Loudness: $p%"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        sbMatch.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val p = progress.coerceAtLeast(60)
                tvMatchVal.text = "Required Word Match: $p%"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        findViewById<Button>(R.id.btnShufflePreset).setOnClickListener {
            presetIdx = (presetIdx + 1) % presets.size
            etPhrase.setText(presets[presetIdx])
        }

        findViewById<Button>(R.id.btnSaveAlarm).setOnClickListener {
            val cfg = collectConfig(enabled = true)
            AlarmStorage.save(this, cfg)
            AlarmScheduler.schedule(this, cfg)
            updateStatusText(cfg)
            Toast.makeText(this, "Voice-Lock Alarm Armed!", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnCancelAlarm).setOnClickListener {
            val cfg = collectConfig(enabled = false)
            AlarmStorage.save(this, cfg)
            AlarmScheduler.cancel(this)
            updateStatusText(cfg)
            Toast.makeText(this, "Alarm Disarmed", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnTestAlarmNow).setOnClickListener {
            val cfg = collectConfig(enabled = true)
            AlarmStorage.save(this, cfg)
            val svc = Intent(this, AlarmRingingService::class.java).apply {
                putExtra("phrase", cfg.phrase)
                putExtra("label", cfg.label)
                putExtra("loudness", cfg.loudnessThreshold)
                putExtra("match", cfg.matchThreshold)
            }
            ContextCompat.startForegroundService(this, svc)
        }
    }

    private fun collectConfig(enabled: Boolean): AlarmConfig {
        val phrase = etPhrase.text.toString().trim().ifEmpty { presets[0] }
        val label = etLabel.text.toString().trim().ifEmpty { "Voice Alarm" }
        return AlarmConfig(
            hour = timePicker.hour,
            minute = timePicker.minute,
            label = label,
            phrase = phrase,
            loudnessThreshold = sbLoudness.progress.coerceAtLeast(30),
            matchThreshold = sbMatch.progress.coerceAtLeast(60),
            enabled = enabled
        )
    }

    private fun updateStatusText(cfg: AlarmConfig) {
        val hh = String.format("%02d", cfg.hour)
        val mm = String.format("%02d", cfg.minute)
        tvStatusBanner.text = if (cfg.enabled) {
            "ACTIVE: Rings at $hh:$mm (${cfg.loudnessThreshold}% Loudness, ${cfg.matchThreshold}% Match)"
        } else {
            "OFF: Tap 'Save & Arm Alarm' to schedule"
        }
    }

    private fun requestNeededPermissions() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 200)
        }
    }
}
