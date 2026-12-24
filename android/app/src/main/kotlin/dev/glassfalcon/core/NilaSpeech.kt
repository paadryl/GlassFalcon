// SPDX-License-Identifier: GPL-3.0-or-later
package dev.glassfalcon.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech

/** Optional Polish voice: only an installed voice explicitly marked offline is allowed. */
internal class NilaSpeech(context: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private var ready = false
    private var closed = false
    private var engine: TextToSpeech? = null
    init {
        engine = TextToSpeech(context.applicationContext) { status ->
            handler.post {
                if (!closed && status == TextToSpeech.SUCCESS) {
                    val t = engine
                    val v = runCatching { t?.voices?.filter {
                        it.locale.language == "pl" && !it.isNetworkConnectionRequired &&
                            it.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
                    }?.maxByOrNull { it.quality } }.getOrNull()
                    ready = v != null && runCatching { t?.setVoice(v) == TextToSpeech.SUCCESS }.getOrDefault(false)
                }
            }
        }
    }
    fun speak(text: String): Boolean {
        val t = engine ?: return false
        if (!ready || closed || t.voice?.isNetworkConnectionRequired != false || t.voice?.locale?.language != "pl") return false
        return runCatching { t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nila-report") == TextToSpeech.SUCCESS }.getOrDefault(false)
    }
    fun isSpeaking() = engine?.isSpeaking == true
    fun stop() { engine?.stop() }
    fun close() { closed = true; ready = false; engine?.shutdown(); engine = null }
}
