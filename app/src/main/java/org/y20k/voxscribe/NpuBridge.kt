/*
 * NpuBridge.kt
 * Implements the NpuBridge object
 * An NpuBridge provides serialized access to the Qualcomm Hexagon NPU transcription engine
 * (ONNX Runtime QNN EP over precompiled QNN context binaries — see cpp/npu/htp_whisper.cpp)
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
import android.os.SystemClock
import android.system.Os
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.y20k.voxscribe.helpers.NpuModelHelper
import org.y20k.voxscribe.helpers.PreferencesHelper
import java.io.ByteArrayOutputStream
import java.io.File


/*
 * NpuBridge object
 */
object NpuBridge : SpeechEngine {

    /* Define log tag */
    private val TAG: String = NpuBridge::class.java.simpleName

    /* QNN sessions are not thread-safe — one task at a time serializes them, like the CPU engine */
    private val npuDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)

    /* Engine-lifetime scope for teardown that must outlive a single service (a service's serviceScope is cancelled in onDestroy) */
    private val engineScope: CoroutineScope = CoroutineScope(SupervisorJob() + npuDispatcher)

    /* False on architectures without the NPU library (the x86_64 APKs) — settings hide the engine then */
    val available: Boolean = try {
        System.loadLibrary("npu_jni")
        true
    } catch (exception: UnsatisfiedLinkError) {
        Log.w(TAG, "NPU library unavailable on this architecture, the NPU engine stays hidden.")
        false
    }

    /* Variant ids understood by the native side (cpp/npu/htp_whisper.cpp) */
    private const val VARIANT_SMALL: Int = 0
    private const val VARIANT_TURBO: Int = 1

    /* Prompt skeleton the fixed-shape decoder graph expects: <|startoftranscript|> first,
       then the language token, then the task and timestamp tokens — the language, transcribe
       and notimestamps ids differ between the v2 (small) and v3 (turbo) vocabs */
    private const val TOKEN_START_OF_TRANSCRIPT: Int = 50258
    private const val TOKEN_TRANSCRIBE_V2: Int = 50359
    private const val TOKEN_TRANSCRIBE_V3: Int = 50360
    private const val TOKEN_NO_TIMESTAMPS_V2: Int = 50363
    private const val TOKEN_NO_TIMESTAMPS_V3: Int = 50364

    /* No-speech probability above which a result is dropped instead of committed — on silence
       the model hallucinates boilerplate, the same guard the reference sample's gate provides */
    private const val NO_SPEECH_PROBABILITY_THRESHOLD: Float = 0.5f

    /* Handle to the native session pair — 0 while nothing is loaded; only touched on npuDispatcher */
    private var handle: Long = 0L

    /* "variant|dirSignature" of the resident model — decides reuse vs. reload; only touched on npuDispatcher */
    private var loadedSignature: String? = null

    /* Detokenizer and mel filterbank of the resident variant, plus its fp16 flag — null/unused while nothing is loaded */
    private var vocab: NpuVocab? = null
    private var melFilters: ByteArray? = null
    private var isTurbo: Boolean = false

    /* ISO 639-1 code -> whisper language token id, parsed once from assets/npu/lang_tokens.json */
    private var languageTokensCache: Map<String, Int>? = null


    /* Ensures the installed package backs a resident NPU session: reuses the resident one, reloads when the
       selected variant or the installed files changed, loads lazily on first use */
    override suspend fun ensureModelLoaded(context: Context): Boolean = withContext(npuDispatcher) {
        if (!available) {
            Log.e(TAG, "Unable to load the model: the NPU engine is not available on this device.")
            false
        } else {
            // populate the language-token map once, while a context is at hand
            loadLanguageTokens(context)
            val variant: String = PreferencesHelper.loadNpuModelVariant()
            val isTurboVariant: Boolean = variant == Keys.NPU_VARIANT_TURBO
            val dir: File? = NpuModelHelper.installedDir(context)
            if (dir == null) {
                // no complete package installed — drop any resident context and report failure
                releaseContext()
                Log.e(TAG, "Unable to load the model: no installed NPU model package.")
                false
            } else {
                val signature: String = "$variant|${NpuModelHelper.dirSignature(dir)}"
                if (handle != 0L && loadedSignature == signature) {
                    // the same package is still resident — reuse it and skip the (seconds-long) load
                    Log.i(TAG, "Reusing the loaded NPU model.")
                    true
                } else {
                    // no session yet, or the picked variant/package changed — drop the old one and load fresh
                    releaseContext()
                    val startTime: Long = SystemClock.elapsedRealtime()
                    // the HTP stub locates its skel library via ADSP_LIBRARY_PATH
                    Os.setenv("ADSP_LIBRARY_PATH", context.applicationInfo.nativeLibraryDir, true)
                    melFilters = context.assets.open(NpuModelHelper.melAsset(isTurboVariant)).use { it.readBytes() }
                    vocab = NpuVocab(context.assets.open(NpuModelHelper.vocabAsset(isTurboVariant)).use { it.readBytes() })
                    isTurbo = isTurboVariant
                    if (!nativeMelInit(melFilters!!, if (isTurboVariant) 128 else 80)) {
                        Log.e(TAG, "Unable to load the model: the mel filterbank is unusable.")
                        releaseContext()
                        false
                    } else {
                        handle = nativeInit(
                            context.applicationInfo.nativeLibraryDir,
                            File(dir, "encoder.onnx").absolutePath,
                            File(dir, "decoder.onnx").absolutePath,
                            if (isTurboVariant) VARIANT_TURBO else VARIANT_SMALL
                        )
                        if (handle == 0L) {
                            Log.e(TAG, "Unable to load the model: session init failed (see logcat, tag NpuBridge).")
                            releaseContext()
                            false
                        } else {
                            loadedSignature = signature
                            Log.i(TAG, "NPU model loaded in ${SystemClock.elapsedRealtime() - startTime} ms.")
                            true
                        }
                    }
                }
            }
        }
    }


    /* Transcribes the given 16 kHz mono samples — the NPU graph carries a fixed language prompt, so
       auto mode (null language) falls back to the first favourite language; dictionary prompts are
       CPU-engine-only for now (the fixed-shape decoder graph takes no initial prompt) */
    override suspend fun transcribe(samples: FloatArray, language: String?, words: List<String>): String? = withContext(npuDispatcher) {
        if (handle == 0L) {
            Log.e(TAG, "Unable to transcribe: no NPU model loaded.")
            null
        } else {
            val usedLanguage: String = language ?: PreferencesHelper.loadLanguageOne()
            val languageId: Int? = languageTokensCache?.get(usedLanguage)
            if (languageId == null) {
                Log.w(TAG, "Unknown language '$usedLanguage', falling back to English.")
            }
            val prompt: IntArray = intArrayOf(
                TOKEN_START_OF_TRANSCRIPT,
                languageId ?: languageTokensCache!!.getValue("en"),
                if (isTurbo) TOKEN_TRANSCRIBE_V3 else TOKEN_TRANSCRIBE_V2,
                if (isTurbo) TOKEN_NO_TIMESTAMPS_V3 else TOKEN_NO_TIMESTAMPS_V2
            )
            val startTime: Long = SystemClock.elapsedRealtime()
            val mel: ShortArray? = nativeMel(samples, isTurbo)
            if (mel == null) {
                Log.e(TAG, "Transcription failed: the mel spectrogram could not be computed.")
                null
            } else {
                val metrics: FloatArray = FloatArray(2)
                val tokens: IntArray? = nativeTranscribe(handle, mel, prompt, metrics)
                if (tokens == null) {
                    Log.e(TAG, "Transcription failed.")
                    null
                } else if (metrics[1] > NO_SPEECH_PROBABILITY_THRESHOLD) {
                    // silence or music — nothing worth committing
                    Log.i(TAG, "Dropped ${tokens.size} tokens: no-speech probability ${metrics[1]}.")
                    null
                } else {
                    val transcript: String = vocab!!.decode(tokens)
                        .trim()
                        // whisper wraps non-speech in square brackets or asterisks — strip the annotations
                        // exactly like the CPU engine does, then collapse the whitespace they leave behind
                        .replace(Regex("\\[[^\\]]*\\]"), "")
                        .replace(Regex("(?<![\\w*])\\*[^*\\d]+\\*(?![\\w*])"), "")
                        .replace(Regex("\\s+"), " ")
                        .trim()
                    Log.i(TAG, "Transcribed in ${SystemClock.elapsedRealtime() - startTime} ms (avg_p=${metrics[0]}, no_speech=${metrics[1]}, ${tokens.size} tokens).")
                    transcript
                }
            }
        }
    }


    /* Releases the native session (suspend — resumes on npuDispatcher) */
    override suspend fun release() = withContext(npuDispatcher) {
        if (handle != 0L) {
            releaseContext()
            Log.i(TAG, "NPU model released.")
        }
    }


    /* Releases the session from a service's onDestroy — queued on npuDispatcher after any in-flight work */
    override fun releaseAsync() {
        engineScope.launch { release() }
    }


    /* Frees the native session and forgets the resident model — only call while on npuDispatcher */
    private fun releaseContext() {
        if (handle != 0L) {
            nativeFree(handle)
            handle = 0L
            loadedSignature = null
        }
        vocab = null
        melFilters = null
        isTurbo = false
    }


    /* Parses assets/npu/lang_tokens.json once — ISO 639-1 code -> language token id */
    private fun loadLanguageTokens(context: Context): Map<String, Int> {
        languageTokensCache?.let { return it }
        val tokens: Map<String, Int> = context.assets.open("npu/lang_tokens.json").use { stream ->
            val object: JSONObject = JSONObject(String(stream.readBytes(), Charsets.UTF_8))
            val map: HashMap<String, Int> = HashMap(object.length())
            for (code in object.keys()) {
                map[code] = object.getInt(code)
            }
            map
        }
        languageTokensCache = tokens
        return tokens
    }


    /* Native functions implemented in cpp/npu/htp_whisper.cpp and cpp/npu/whisper_mel.cpp */
    private external fun nativeInit(nativeLibDir: String, encoderPath: String, decoderPath: String, variant: Int): Long
    private external fun nativeMelInit(filters: ByteArray, nMel: Int): Boolean
    private external fun nativeMel(pcm: FloatArray, fp16Out: Boolean): ShortArray?
    private external fun nativeTranscribe(handle: Long, mel: ShortArray, promptIds: IntArray, metrics: FloatArray?): IntArray?
    private external fun nativeFree(handle: Long)

    /* JSON-array detokenizer — token ids index base64-encoded UTF-8 bytes ("" for special tokens),
       ported from the reference sample's WhisperVocab */
    private class NpuVocab(bytes: ByteArray) {

        /* The decoded tokens, indexed by token id */
        private val tokens: Array<ByteArray>

        init {
            val array: org.json.JSONArray = org.json.JSONArray(String(bytes, Charsets.UTF_8))
            tokens = Array(array.length()) { Base64.decode(array.getString(it), Base64.DEFAULT) }
        }

        /* Joins the byte sequences of the given token ids into one UTF-8 string */
        fun decode(ids: IntArray): String {
            val bytes: ByteArrayOutputStream = ByteArrayOutputStream()
            for (id in ids) if (id in tokens.indices) bytes.write(tokens[id])
            return bytes.toString(Charsets.UTF_8.name())
        }
    }

}