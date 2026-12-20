/*
 * DictionaryHelper.kt
 * Implements the DictionaryHelper object
 * A DictionaryHelper reads the user dictionary file and is the single source of truth for whether it is usable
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
import android.net.Uri
import android.util.Log
import org.y20k.voxscribe.Keys
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException


/*
 * DictionaryHelper object
 */
object DictionaryHelper {

    /* Define log tag */
    private val TAG: String = DictionaryHelper::class.java.simpleName


    /* Possible states of the dictionary file */
    enum class DictionaryState {
        VALID,          // readable, has entries
        NOT_SELECTED,   // no dictionary URI stored
        UNREADABLE,     // cannot be opened (moved, deleted, grant revoked)
        NOT_TEXT,       // not a UTF-8 text file
        EMPTY,          // no entries, only blank lines or comments at most
        ENTRY_TOO_LONG, // one entry exceeds the limit, see lineNumber
        TOO_LARGE       // file size exceeds the limit
    }


    /* Result of reading a dictionary file — entries are the ones that fit the prompt, entryCount is all of them, lineNumber is set only for ENTRY_TOO_LONG */
    data class Dictionary(
        val state: DictionaryState,
        val entries: List<String> = emptyList(),
        val entryCount: Int = 0,
        val lineNumber: Int = 0
    )


    /* Reads and checks the currently stored dictionary file — blocking I/O, so call off the main thread */
    fun readDictionary(context: Context): Dictionary {
        val uriString: String = PreferencesHelper.loadDictionaryUri()
        return if (uriString.isEmpty()) {
            Dictionary(DictionaryState.NOT_SELECTED)
        } else {
            readDictionary(context, Uri.parse(uriString))
        }
    }


    /* Reads and checks a specific dictionary file (e.g. one just picked, before it is stored) — blocking I/O, so call off the main thread */
    fun readDictionary(context: Context, uri: Uri): Dictionary {
        val dictionary: Dictionary = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                checkBytes(readLimited(stream))
            } ?: Dictionary(DictionaryState.UNREADABLE)
        } catch (exception: Exception) {
            // moved/deleted file (FileNotFoundException), revoked grant (SecurityException), or other I/O error
            Dictionary(DictionaryState.UNREADABLE)
        }
        Log.v(TAG, "Dictionary check result: ${dictionary.state}, ${dictionary.entries.size} of ${dictionary.entryCount} entries used")
        return dictionary
    }


    /* Reads the file up to one byte past the size limit — enough to tell that it is too large */
    private fun readLimited(stream: InputStream): ByteArray {
        val buffer = ByteArray(Keys.MAX_DICTIONARY_FILE_BYTES + 1)
        var offset = 0
        while (offset < buffer.size) {
            val count: Int = stream.read(buffer, offset, buffer.size - offset)
            if (count < 0) break
            offset += count
        }
        return buffer.copyOf(offset)
    }


    /* Checks that the bytes are text of an acceptable size, then checks the entries */
    private fun checkBytes(bytes: ByteArray): Dictionary {
        return if (bytes.contains(0)) {
            // zero bytes are valid UTF-8, but only occur in binary files and UTF-16 text
            Dictionary(DictionaryState.NOT_TEXT)
        } else if (bytes.size > Keys.MAX_DICTIONARY_FILE_BYTES) {
            Dictionary(DictionaryState.TOO_LARGE)
        } else {
            val text: String? = decodeUtf8(bytes)
            if (text != null) checkEntries(text) else Dictionary(DictionaryState.NOT_TEXT)
        }
    }


    /* Decodes the bytes as UTF-8 without a byte order mark, null if they are not valid UTF-8 */
    private fun decodeUtf8(bytes: ByteArray): String? {
        return try {
            // a new decoder reports malformed input, String(bytes) would silently replace it
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
        } catch (exception: CharacterCodingException) {
            null
        }
    }


    /* Collects the entries, one per line, and keeps those from the top that fit the prompt */
    private fun checkEntries(text: String): Dictionary {
        val lines: List<String> = text.lines().map { it.trim() }
        val entries: List<String> = lines.filter { isEntry(it) }
        val tooLongIndex: Int = lines.indexOfFirst { isEntry(it) && it.length > Keys.MAX_DICTIONARY_ENTRY_LENGTH }
        return if (entries.isEmpty()) {
            Dictionary(DictionaryState.EMPTY)
        } else if (tooLongIndex >= 0) {
            Dictionary(DictionaryState.ENTRY_TOO_LONG, lineNumber = tooLongIndex + 1)
        } else {
            var promptBytes = 0
            val usedEntries: List<String> = entries.takeWhile { entry ->
                // every entry but the first follows a separator
                val separator: String = if (promptBytes == 0) "" else Keys.DICTIONARY_ENTRY_SEPARATOR
                promptBytes += (separator + entry).toByteArray().size
                promptBytes <= Keys.MAX_DICTIONARY_PROMPT_BYTES
            }
            Dictionary(DictionaryState.VALID, usedEntries, entries.size)
        }
    }


    /* Tells an entry from a blank line or a comment — expects a trimmed line */
    private fun isEntry(line: String): Boolean {
        return line.isNotEmpty() && !line.startsWith(Keys.DICTIONARY_COMMENT_PREFIX)
    }

}
