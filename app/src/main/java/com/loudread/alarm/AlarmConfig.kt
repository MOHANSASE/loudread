package com.loudread.alarm

import android.content.Context

data class AlarmConfig(
    val hour: Int,
    val minute: Int,
    val label: String,
    val phrase: String,
    val loudnessThreshold: Int,
    val matchThreshold: Int,
    val enabled: Boolean
)

object AlarmStorage {
    private const val PREFS = "loudread_prefs"

    fun save(context: Context, config: AlarmConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            putInt("hour", config.hour)
            putInt("minute", config.minute)
            putString("label", config.label)
            putString("phrase", config.phrase)
            putInt("loudness", config.loudnessThreshold)
            putInt("match", config.matchThreshold)
            putBoolean("enabled", config.enabled)
            apply()
        }
    }

    fun load(context: Context): AlarmConfig {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return AlarmConfig(
            hour = sp.getInt("hour", 7),
            minute = sp.getInt("minute", 0),
            label = sp.getString("label", "Morning Rise & Grind") ?: "Morning Rise & Grind",
            phrase = sp.getString(
                "phrase",
                "I am wide awake now and ready to tackle every goal today with full energy"
            ) ?: "I am wide awake now and ready to tackle every goal today with full energy",
            loudnessThreshold = sp.getInt("loudness", 65),
            matchThreshold = sp.getInt("match", 85),
            enabled = sp.getBoolean("enabled", false)
        )
    }
}
