/*
 * SpeechEngine.kt
 * Implements the SpeechEngine interface
 * A SpeechEngine abstracts the transcription backend so the input service can run on the
 * CPU engine (whisper.cpp) or, on Snapdragon devices with an installed NPU model package,
 * on the Qualcomm Hexagon engine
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


/*
 * SpeechEngine interface
 */
interface SpeechEngine {

    /* Ensures the engine's model is loaded and resident — false when it is not usable; call off the main thread */
    suspend fun ensureModelLoaded(context: Context): Boolean

    /* Transcribes the given 16 kHz mono samples — language is an ISO 639-1 code, null enables the engine's auto handling; words are dictionary prompt entries */
    suspend fun transcribe(samples: FloatArray, language: String?, words: List<String>): String?

    /* Releases the resident model (suspend — resumes on the engine's dispatcher) */
    suspend fun release()

    /* Queues release() on the engine's dispatcher so it never frees a context mid-transcription */
    fun releaseAsync()

}