package org.qosp.notes.ui.utils

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.qosp.notes.data.model.Note
import java.io.IOException

private const val MARKDOWN_EXTENSION = ".md"

// Most file systems limit a file name to 255 bytes. Leave room for the extension.
private const val MAX_FILE_NAME_BYTES = 255 - MARKDOWN_EXTENSION.length

private val ILLEGAL_FILE_NAME_CHARS = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
private val WHITESPACE = Regex("""\s+""")

/**
 * Converts a note into a standalone Markdown document: the title becomes a "# " heading and the body is kept as it
 * is. Task lists are written as "- [ ]" / "- [x]" items.
 */
fun Note.toMarkdownDocument(): String {
    val heading = title.replace(WHITESPACE, " ").trim()
    val body = toStorableContent()

    return buildString {
        if (heading.isNotEmpty()) {
            append("# ").append(heading).append("\n")
            if (body.isNotBlank()) append("\n")
        }
        if (body.isNotBlank()) append(body.trimEnd()).append("\n")
    }
}

/**
 * Builds a file name for [toMarkdownDocument] from the note's title, with characters that are not allowed in file
 * names replaced by "_".
 */
fun Note.markdownFileName(fallbackTitle: String): String {
    val sanitized = title
        .replace(WHITESPACE, " ")
        .replace(ILLEGAL_FILE_NAME_CHARS, "_")
        .trim()
        .trimStart('.')
        .trim()
        .truncateToUtf8Bytes(MAX_FILE_NAME_BYTES)
        .trimEnd()

    return sanitized.ifEmpty { fallbackTitle } + MARKDOWN_EXTENSION
}

private fun String.truncateToUtf8Bytes(maxBytes: Int): String {
    if (toByteArray(Charsets.UTF_8).size <= maxBytes) return this

    var bytes = 0
    val end = StringBuilder()
    var index = 0
    while (index < length) {
        val codePoint = codePointAt(index)
        val chars = Character.toChars(codePoint)
        val size = String(chars).toByteArray(Charsets.UTF_8).size
        if (bytes + size > maxBytes) break
        bytes += size
        end.append(chars)
        index += chars.size
    }
    return end.toString()
}

/**
 * Writes the note as Markdown to a document picked with the Storage Access Framework.
 */
suspend fun writeNoteAsMarkdown(context: Context, note: Note, uri: Uri) = withContext(Dispatchers.IO) {
    val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open $uri")
    stream.bufferedWriter(Charsets.UTF_8).use { it.write(note.toMarkdownDocument()) }
}
