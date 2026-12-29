/*
 * WhisperBridge.kt
 * Implements the WhisperBridge object
 * A WhisperBridge provides serialized access to the native whisper.cpp transcription engine
 *
 * This file is part of
 * VOXSCRIBE - Offline Voice-Input Keyboard for Android
 *
 * Copyright (c) 2026 - Y20K.org
 * Licensed under the MIT-License
 * http://opensource.org/licenses/MIT
 */


package org.y20k.voxscribe

import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.y20k.voxscribe.helpers.ModelHelper
import org.y20k.voxscribe.helpers.PreferencesHelper
import java.io.IOException


/*
 * WhisperBridge object
 */
object WhisperBridge : SpeechEngine {

    /* Define log tag */
    private val TAG: String = WhisperBridge::class.java.simpleName


    /* Asset name of the bundled Silero VAD (voice activity detection) model */
    private const val VAD_MODEL_ASSET: String = "ggml-silero-v6.2.0.bin"


    /* All native access runs here — whisper contexts are not thread-safe, one task at a time serializes them */
    private val whisperDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)


    /* Pointer to the native whisper context — 0 while no model is loaded; only touched on whisperDispatcher */
    private var contextPtr: Long = 0L


    /* Pointer to the native VAD context — loaded and released with the whisper context, 0 if its load failed; only touched on whisperDispatcher */
    private var vadContextPtr: Long = 0L


    /* The stored model URI the resident context was loaded from — decides reuse vs. reload; only touched on whisperDispatcher */
    private var loadedModelUri: String? = null


    /* Engine-lifetime scope for teardown that must outlive a single service (a service's serviceScope is cancelled in onDestroy) */
    private val engineScope: CoroutineScope = CoroutineScope(SupervisorJob() + whisperDispatcher)


    init {
        System.loadLibrary("whisper_jni")
    }


    /* Ensures a native context for the stored model: reuses the resident one, reloads when the picked model changed, loads lazily on first use */
    override suspend fun ensureModelLoaded(context: Context): Boolean = withContext(whisperDispatcher) {
        val storedUri: String = PreferencesHelper.loadModelUri()
        if (storedUri.isEmpty()) {
            // no model selected — drop any resident context and report failure
            releaseContext()
            false
        } else if (contextPtr != 0L && storedUri == loadedModelUri) {
            // the same model is still resident — reuse it and skip the (seconds-long) load
            Log.i(TAG, "Reusing the loaded model.")
            true
        } else {
            // no context yet, or the picked model changed — drop the old one and load fresh
            releaseContext()
            val startTime: Long = SystemClock.elapsedRealtime()
            val fileDescriptor: ParcelFileDescriptor? = ModelHelper.openModelFileDescriptor(context)
            if (fileDescriptor == null) {
                Log.e(TAG, "Unable to load the model: the stored model file cannot be opened.")
                false
            } else {
                // the native side reads the model straight from the file descriptor (loader
                // callbacks) — a path-based load via /proc/self/fd/<fd> is denied by the FUSE
                // layer on current Android; detachFd hands ownership to native, which closes it
                contextPtr = nativeInit(fileDescriptor.detachFd())
                if (contextPtr != 0L) {
                    loadedModelUri = storedUri
                    Log.i(TAG, "Model loaded in ${SystemClock.elapsedRealtime() - startTime} ms.")
                    loadVadContext(context)
                    true
                } else {
                    Log.e(TAG, "Unable to load the model: not a usable ggml model file.")
                    false
                }
            }
        }
    }


    /* Transcribes the given 16 kHz mono samples — language is an ISO 639-1 code, null or "auto" enables auto-detection; words go to whisper as a prompt, so that it prefers their spelling */
    override suspend fun transcribe(samples: FloatArray, language: String?, words: List<String>): String? = withContext(whisperDispatcher) {
        if (contextPtr == 0L) {
            Log.e(TAG, "Unable to transcribe: no model loaded.")
            null
        } else {
            // on a clip without speech a prompt makes whisper invent text
            val usedWords: List<String> = if (hasSpeech(samples)) fitWords(words) else emptyList()
            Log.i(TAG, "Transcribing with ${usedWords.size} of ${words.size} words in the prompt.")
            val startTime: Long = SystemClock.elapsedRealtime()
            val transcriptBytes: ByteArray? = nativeTranscribe(contextPtr, samples, if (language == "auto") null else language, buildPrompt(usedWords))
            if (transcriptBytes == null) {
                Log.e(TAG, "Transcription failed.")
                null
            } else {
                Log.i(TAG, "Transcribed ${samples.size} samples in ${SystemClock.elapsedRealtime() - startTime} ms.")
                // whisper prefixes segments with a space (tokenizer artifact); it also wraps non-speech (silence,
                // music, applause, …) in square brackets — "[BLANK_AUDIO]", "[Musik]", "[Applaus]" — or asterisks —
                // "* Musik *" — in whatever language it detected. Strip every annotation, collapse the whitespace it
                // leaves behind (runs left mid-sentence and segment newlines) to single spaces, then trim; a
                // pure-annotation clip becomes "". Asterisks inside a word ("f***") or around digits ("2 * 3 * 4") stay
                String(transcriptBytes, Charsets.UTF_8)
                    .replace(Regex("\\[[^\\]]*\\]"), "")
                    .replace(Regex("(?<![\\w*])\\*[^*\\d]+\\*(?![\\w*])"), "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
            }
        }
    }


    /* Releases the native whisper context (suspend — resumes on whisperDispatcher) */
    override suspend fun release() = withContext(whisperDispatcher) {
        if (contextPtr != 0L) {
            releaseContext()
            Log.i(TAG, "Model released.")
        }
    }


    /* Releases the native context from a service's onDestroy — queued on whisperDispatcher after any in-flight work, so it never frees a context mid-transcription */
    override fun releaseAsync() {
        engineScope.launch { release() }
    }


    /* Loads the bundled VAD model — a failure is only logged, transcription works without it; only call while on whisperDispatcher */
    private fun loadVadContext(context: Context) {
        val startTime: Long = SystemClock.elapsedRealtime()
        try {
            vadContextPtr = nativeInitVad(context.assets.open(VAD_MODEL_ASSET).use { it.readBytes() })
        } catch (e: IOException) {
            Log.e(TAG, "Unable to read the VAD model asset.", e)
        }
        if (vadContextPtr != 0L) {
            Log.i(TAG, "VAD model loaded in ${SystemClock.elapsedRealtime() - startTime} ms.")
        } else {
            Log.e(TAG, "Unable to load the VAD model.")
        }
    }


    /* Checks the given samples for speech — also false if the check fails or its model isn't loaded; only call while on whisperDispatcher */
    private fun hasSpeech(samples: FloatArray): Boolean {
        var segmentCount = 0
        if (vadContextPtr != 0L) {
            val startTime: Long = SystemClock.elapsedRealtime()
            segmentCount = nativeCountSpeechSegments(vadContextPtr, samples)
            if (segmentCount >= 0) {
                Log.i(TAG, "Speech check: $segmentCount segments in ${SystemClock.elapsedRealtime() - startTime} ms.")
            } else {
                Log.e(TAG, "Speech check failed.")
            }
        }
        return segmentCount > 0
    }


    /* Returns the words from the top that whisper can take — of a prompt that is too long it would drop the first ones; only call while on whisperDispatcher */
    private fun fitWords(words: List<String>): List<String> {
        var count: Int = words.size
        while (count > 0 && !nativeFitsPrompt(contextPtr, buildPrompt(words.take(count)))) count--
        return words.take(count)
    }


    /* Joins the words into whisper's prompt, as UTF-8 bytes */
    private fun buildPrompt(words: List<String>): ByteArray {
        return words.joinToString(Keys.DICTIONARY_ENTRY_SEPARATOR).toByteArray()
    }


    /* Frees the native contexts and forgets the loaded model — only call while on whisperDispatcher */
    private fun releaseContext() {
        if (contextPtr != 0L) {
            nativeRelease(contextPtr)
            contextPtr = 0L
            loadedModelUri = null
        }
        if (vadContextPtr != 0L) {
            nativeReleaseVad(vadContextPtr)
            vadContextPtr = 0L
            Log.i(TAG, "VAD model released.")
        }
    }


    /* Native functions implemented in whisper_jni.cpp */
    private external fun nativeInit(fd: Int): Long
    private external fun nativeFitsPrompt(contextPtr: Long, prompt: ByteArray): Boolean
    private external fun nativeTranscribe(contextPtr: Long, samples: FloatArray, language: String?, prompt: ByteArray): ByteArray?
    private external fun nativeRelease(contextPtr: Long)
    private external fun nativeInitVad(model: ByteArray): Long
    private external fun nativeCountSpeechSegments(vadContextPtr: Long, samples: FloatArray): Int
    private external fun nativeReleaseVad(vadContextPtr: Long)

}
