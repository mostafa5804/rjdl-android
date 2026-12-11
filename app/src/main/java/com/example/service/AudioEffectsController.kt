package com.example.service

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import com.example.data.model.EqPreset

class AudioEffectsController {

    private var currentSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    fun attachToSession(audioSessionId: Int, preset: EqPreset, bassStrength: Int) {
        if (audioSessionId <= 0) return
        if (audioSessionId != currentSessionId) {
            release()
            currentSessionId = audioSessionId
            try {
                equalizer = Equalizer(0, audioSessionId).apply { enabled = true }
            } catch (_: Throwable) {
                equalizer = null
            }
            try {
                bassBoost = BassBoost(0, audioSessionId).apply { enabled = true }
            } catch (_: Throwable) {
                bassBoost = null
            }
        }
        applyPreset(preset)
        applyBassBoost(bassStrength)
    }

    fun applyPreset(preset: EqPreset) {
        val eq = equalizer ?: return
        try {
            val bandCount = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val minLevel = range[0].toInt()
            val maxLevel = range[1].toInt()
            for (band in 0 until bandCount) {
                val desired = preset.bandLevels.getOrElse(band) { 0 }.toInt()
                val clamped = desired.coerceIn(minLevel, maxLevel).toShort()
                eq.setBandLevel(band.toShort(), clamped)
            }
            eq.enabled = preset != EqPreset.NORMAL
        } catch (_: Throwable) {
        }
    }

    fun applyBassBoost(strength: Int) {
        val bb = bassBoost ?: return
        try {
            val clamped = strength.coerceIn(0, 1000).toShort()
            if (bb.strengthSupported) {
                bb.setStrength(clamped)
            }
            bb.enabled = clamped > 0
        } catch (_: Throwable) {
        }
    }

    fun release() {
        try {
            equalizer?.release()
        } catch (_: Throwable) {
        }
        try {
            bassBoost?.release()
        } catch (_: Throwable) {
        }
        equalizer = null
        bassBoost = null
        currentSessionId = 0
    }
}
