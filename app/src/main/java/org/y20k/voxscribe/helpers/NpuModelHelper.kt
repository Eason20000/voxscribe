/*
 * NpuModelHelper.kt
 * Implements the NpuModelHelper object
 * An NpuModelHelper is the single source of truth for whether an NPU model package is installed
 *
 * This file is part of
 * VOXSCRIBE - Offline Voice-Input Keyboard for Android
 *
 * Copyright (c) 2026 - Y20K.org
 * Licensed under the MIT-License
 * http://opensource.org/licenses/MIT
 */


package org.y20k.voxscribe.helpers

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File


/*
 * NpuModelHelper object
 */
object NpuModelHelper {

    /* Define log tag */
    private val TAG: String = NpuModelHelper::class.java.simpleName

    /* The four files a precompiled-QNN-ONNX package (flat layout, v0.60 era) ships —
       the onnx wrappers reference their context binaries by relative path, so all four
       must sit next to each other in the installed directory */
    private val REQUIRED_FILES: List<String> = listOf(
        "encoder.onnx",
        "encoder_qairt_context.bin",
        "decoder.onnx",
        "decoder_qairt_context.bin"
    )

    /* The app-owned subdirectory of the external files dir the package is installed into */
    private const val INSTALL_DIR_NAME: String = "npu-models"


    /* Possible states of the installed NPU model package */
    enum class InstallState {
        INSTALLED,      // all four files present and non-empty in the app directory
        NOT_INSTALLED   // nothing (or an incomplete copy) installed yet
    }


    /* Returns the installed package directory, or null when it is missing or incomplete */
    fun installedDir(context: Context): File? {
        val external: File = context.getExternalFilesDir(null) ?: return null
        val dir: File = File(external, INSTALL_DIR_NAME)
        return if (REQUIRED_FILES.all { File(dir, it).isFile && File(dir, it).length() > 0 }) dir else null
    }


    /* Checks whether a complete package is installed — performs blocking I/O, so call off the main thread */
    fun installState(context: Context): InstallState {
        val state: InstallState = if (installedDir(context) != null) InstallState.INSTALLED else InstallState.NOT_INSTALLED
        Log.v(TAG, "NPU model install state: $state")
        return state
    }


    /* Change detector for the resident-model check — the four file sizes */
    fun dirSignature(dir: File): String {
        return REQUIRED_FILES.joinToString("|") { File(dir, it).length().toString() }
    }


    /* Asset paths of the mel filterbank / detokenizer vocab for a variant — they ship inside the APK */
    fun melAsset(isTurbo: Boolean): String {
        return if (isTurbo) "npu/mel_filters_128.bin" else "npu/mel_filters.bin"
    }

    fun vocabAsset(isTurbo: Boolean): String {
        return if (isTurbo) "npu/whisper_vocab_v3.json" else "npu/whisper_vocab.json"
    }


    /* Copies the four package files out of a picked folder tree into the app directory —
       the ONNX wrappers need real filesystem paths (their context binaries are referenced
       relatively), which SAF content URIs cannot provide; blocking I/O, so call off the main thread.
       True when the folder turned out to be a complete package and the copy succeeded */
    suspend fun installFromTree(context: Context, treeUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val treeDocumentId: String = DocumentsContract.getTreeDocumentId(treeUri) ?: return@withContext false
            val childrenUri: Uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocumentId)
            val found: HashMap<String, Uri> = HashMap()
            context.contentResolver.query(
                childrenUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
                null, null, null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val name: String = cursor.getString(0) ?: continue
                    val mimeType: String = cursor.getString(1) ?: continue
                    // flat packages only — subdirectories are not supported
                    if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    if (name in REQUIRED_FILES) {
                        found[name] = DocumentsContract.buildDocumentUriUsingTree(treeUri, "$treeDocumentId/$name")
                    }
                }
            }
            val missing: List<String> = REQUIRED_FILES.filter { it !in found.keys }
            if (missing.isNotEmpty()) {
                Log.w(TAG, "NPU model package incomplete, missing: $missing")
                return@withContext false
            }
            val external: File = context.getExternalFilesDir(null) ?: return@withContext false
            val dir: File = File(external, INSTALL_DIR_NAME)
            dir.mkdirs()
            for (name in REQUIRED_FILES) {
                val target: File = File(dir, name)
                context.contentResolver.openInputStream(found.getValue(name))?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } ?: return@withContext false
                Log.i(TAG, "Installed $name (${target.length()} bytes).")
            }
            true
        } catch (exception: Exception) {
            // grant revoked, folder moved away mid-copy, or other I/O error
            Log.w(TAG, "NPU model install failed (${exception.javaClass.simpleName}).")
            false
        }
    }

}