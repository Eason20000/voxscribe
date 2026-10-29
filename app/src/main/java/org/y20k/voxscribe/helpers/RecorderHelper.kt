/*
 * RecorderHelper.kt
 * Implements the RecorderHelper object
 * A RecorderHelper captures push-to-talk microphone audio as 16 kHz mono float samples for transcription
 *
 * This file is part of
 * VOXSCRIBE - Offline Voice-Input Keyboard for Android
 *
 * Copyright (c) 2026 - Y20K.org
 * Licensed under the MIT-License
 * http://opensource.org/licenses/MIT
 */


package org.y20k.voxscribe.helpers

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch


/*
 * RecorderHelper object
 */
object RecorderHelper {

    /* Define log tag */
    private val TAG: String = RecorderHelper::class.java.simpleName


    /* Capture format — whisper.cpp expects 16 kHz mono; PCM 16-bit is captured and converted to float on stop */
    private const val SAMPLE_RATE: Int = 16_000
    private const val CHANNEL_CONFIG: Int = AudioFormat.CHANNEL_IN_MONO
    private const val AUDIO_FORMAT: Int = AudioFormat.ENCODING_PCM_16BIT

    /* PCM 16-bit peak — normalizes captured shorts into whisper's expected [-1, 1] float range */
    private const val PCM_16_BIT_PEAK: Float = 32768.0f


    /* The blocking AudioRecord.read loop runs here, never on the main thread */
    private val recorderScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)


    /* One recording — its own stop flag, chunk list and read loop, so a stale loop can never feed a newer recording */
    private class Capture {
        /* Cleared by the main thread (stop/cancel) or by the read loop on error — @Volatile publishes the stop signal */
        @Volatile var active: Boolean = true
        /* Recorded PCM chunks, filled by the read loop and drained on stop after the loop has been joined */
        val chunks: MutableList<ShortArray> = mutableListOf()
        /* The running read loop; joined on stop */
        var job: Job? = null
    }

    /* The current recording — read and written on the main thread only */
    private var capture: Capture? = null


    /* Whether a recording is currently in progress */
    val isRecording: Boolean get() = capture?.active == true


    /* Starts capturing microphone audio — returns false if the recorder cannot be initialized */
    // callers must already hold RECORD_AUDIO (the mic button is gated on it); the recorder never requests the permission
    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        return if (isRecording) {
            true
        } else {
            val minBufferSize: Int = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
            if (minBufferSize <= 0) {
                Log.e(TAG, "Unable to start recording: invalid minimum buffer size ($minBufferSize).")
                false
            } else {
                // VOICE_RECOGNITION keeps the platform's call-tuned processing (AGC, noise suppression) off the signal — better for ASR
                val record = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    CHANNEL_CONFIG,
                    AUDIO_FORMAT,
                    minBufferSize * 2 // headroom against buffer overrun
                )
                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    Log.e(TAG, "Unable to start recording: AudioRecord failed to initialize.")
                    record.release()
                    false
                } else {
                    val newCapture = Capture()
                    capture = newCapture
                    record.startRecording()
                    // read on the IO dispatcher; the loop owns the recorder and releases it when it exits (stop, cancel, or error)
                    newCapture.job = recorderScope.launch { readLoop(record, minBufferSize / 2, newCapture) }
                    true
                }
            }
        }
    }


    /* Reads PCM 16-bit samples into memory until recording stops, then releases the recorder */
    private fun readLoop(record: AudioRecord, chunkSize: Int, capture: Capture) {
        val startTime: Long = SystemClock.elapsedRealtime()
        val buffer = ShortArray(chunkSize)
        try {
            while (capture.active) {
                val count: Int = record.read(buffer, 0, buffer.size)
                if (count > 0) {
                    capture.chunks.add(buffer.copyOf(count))
                } else if (count < 0) {
                    Log.e(TAG, "AudioRecord read error ($count) — stopping.")
                    capture.active = false
                }
            }
        } finally {
            record.stop()
            record.release()
            Log.v(TAG, "Recorder released after ${SystemClock.elapsedRealtime() - startTime} ms of capture.")
        }
    }


    /* Stops recording and returns the captured audio as 16 kHz mono float samples */
    suspend fun stop(): FloatArray {
        // detach first — a start() while this waits for the loop gets a fresh capture and leaves this one alone
        val stopping: Capture? = capture
        capture = null
        stopping?.active = false
        stopping?.job?.join()
        val samples: FloatArray = drainToFloatArray(stopping?.chunks ?: emptyList())
        Log.i(TAG, "Captured ${samples.size} samples.")
        return samples
    }


    /* Abandons an in-progress recording without returning samples (e.g. the input view is leaving) */
    fun cancel() {
        capture?.active = false
        capture = null
        // the read loop exits on the next iteration and releases the recorder; its chunks are dropped with the capture
    }


    /* Concatenates the recorded PCM chunks into a single normalized float array — called after the read loop has stopped */
    private fun drainToFloatArray(chunks: List<ShortArray>): FloatArray {
        val total: Int = chunks.sumOf { it.size }
        val samples = FloatArray(total)
        var index = 0
        for (chunk in chunks) {
            for (sample in chunk) {
                samples[index++] = sample / PCM_16_BIT_PEAK
            }
        }
        return samples
    }

}
