package com.meetpatel.jarvis.voice

import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Subtle, non-intrusive acoustic chime played when wake word triggers or conversation starts,
 * so the user gets immediate tactile/audio confirmation just like talking to a real assistant.
 */
object WakeChimePlayer {
    fun playWakeChime() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 35)
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 90)
            Thread {
                Thread.sleep(160)
                runCatching { tg.release() }
            }.start()
        }
    }

    fun playSleepChime() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 25)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
            Thread {
                Thread.sleep(140)
                runCatching { tg.release() }
            }.start()
        }
    }
}
