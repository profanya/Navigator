/*
 * Navigator - Android навигатор
 * Copyright (C) 2026 Profanya
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.example.navigator.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

class VoiceEngine(context: Context) {
    private val ctx: Context = context.applicationContext

    private var tts: TextToSpeech? = null
    private var ready = false
    private val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: AudioFocusRequest? = null

    @Volatile private var carConnectedState: Boolean = false

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                try {
                    tts?.language = Locale("ru", "RU")
                    tts?.setSpeechRate(1.05f)
                    tts?.setPitch(1.0f)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) { abandonFocus() }
                        @Deprecated("") override fun onError(utteranceId: String?) { abandonFocus() }
                    })
                    ready = true
                    Log.d(TAG, "TTS ready")
                } catch (e: Exception) { Log.e(TAG, "TTS init", e) }
            } else {
                Log.e(TAG, "TTS init failed: $status")
            }
        }
    }

    fun speak(text: String) {
        if (!ready || text.isBlank()) return
        if (ctx.getSharedPreferences("nav_controls", Context.MODE_PRIVATE).getBoolean("muted", false)) return
        try {
            // ─── Запрашиваем аудиофокус ───
            requestFocus()
            // ─── Для AA — специальные атрибуты, звук идёт в машину ───
            val bundle = Bundle()
            if (carConnectedState) {
                bundle.putInt(
                    TextToSpeech.Engine.KEY_PARAM_STREAM,
                    AudioManager.STREAM_MUSIC
                )
            }
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, bundle, "nav-${System.currentTimeMillis()}")
        } catch (e: Exception) { Log.e(TAG, "speak", e) }
    }

    private fun requestFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // Android 8+ — используем AudioFocusRequest с правильными атрибутами
                val attrs = AudioAttributes.Builder()
                    .setUsage(
                        if (carConnectedState) AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE
                        else AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE
                    )
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()

                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(false)
                    .setOnAudioFocusChangeListener { }
                    .build()
                focusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (e: Exception) { Log.e(TAG, "requestFocus", e) }
    }

    private fun abandonFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        } catch (_: Exception) {}
    }

    fun setCarConnected(on: Boolean) { carConnectedState = on }

    fun shutdown() {
        try { tts?.stop() } catch (_: Exception) {}
        try { tts?.shutdown() } catch (_: Exception) {}
        abandonFocus()
    }

    companion object { private const val TAG = "VoiceEngine" }
}

