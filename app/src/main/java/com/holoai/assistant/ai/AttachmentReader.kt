package com.holoai.assistant.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.MimeTypeMap
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.UUID

/**
 * Reads picked files (any type) from the system picker into a [ChatAttachment].
 * Text-like files are decoded as text; everything else is kept as base64 so it
 * can be sent natively to multimodal providers.
 */
object AttachmentReader {
    const val MAX_ATTACHMENT_BYTES: Long = 20L * 1024 * 1024
    const val MAX_TEXT_BYTES: Int = 256 * 1024
    const val MAX_ATTACHMENTS_PER_MESSAGE: Int = 10

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "markdown", "csv", "tsv", "json", "xml", "html", "htm", "css",
        "js", "ts", "jsx", "tsx", "kt", "kts", "java", "c", "h", "cpp", "hpp", "cs",
        "py", "rb", "php", "go", "rs", "swift", "sh", "bash", "yaml", "yml", "toml",
        "ini", "cfg", "log", "sql", "graphql", "vue", "dart", "lua", "pl", "r", "scala"
    )

    private val TEXT_MIME_PREFIXES = listOf(
        "application/json",
        "application/xml",
        "application/javascript",
        "application/x-javascript",
        "application/typescript",
        "application/yaml",
        "application/x-yaml",
        "application/graphql",
        "application/sql"
    )

    fun extensionOf(name: String): String =
        name.substringAfterLast('.', "").lowercase().trim()

    fun isTextLike(mimeType: String, name: String): Boolean {
        val mt = mimeType.lowercase()
        if (mt.startsWith("text/")) return true
        if (TEXT_MIME_PREFIXES.any { mt.startsWith(it) }) return true
        return extensionOf(name) in TEXT_EXTENSIONS
    }

    fun classify(mimeType: String, name: String): AttachmentKind {
        val mt = mimeType.lowercase()
        return when {
            mt.startsWith("image/") -> AttachmentKind.IMAGE
            mt.startsWith("video/") -> AttachmentKind.VIDEO
            mt.startsWith("audio/") -> AttachmentKind.AUDIO
            isTextLike(mt, name) -> AttachmentKind.TEXT
            mt == "application/pdf" || mt.startsWith("application/msword") ||
                mt.startsWith("application/vnd.") || mt.startsWith("application/vnd.openxmlformats") ||
                extensionOf(name) in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "epub", "zip") ->
                AttachmentKind.DOCUMENT
            else -> AttachmentKind.OTHER
        }
    }

    /** Blocking read — call from an IO dispatcher. Throws IllegalArgumentException if too large. */
    fun read(context: Context, uri: Uri): ChatAttachment {
        val resolver = context.contentResolver
        var name = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "attachment"
        var knownSize = -1L
        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) knownSize = cursor.getLong(sizeIdx)
                }
            }
        } catch (_: Exception) {
            // Fall through with defaults; the stream read below is authoritative.
        }

        var mime = resolver.getType(uri).orEmpty()
        if (mime.isBlank() || mime == "*/*") {
            mime = MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(extensionOf(name))
                ?: "application/octet-stream"
        }

        val kind = classify(mime, name)
        val stream: InputStream = resolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Could not open '$name'.")

        return stream.use {
            if (kind == AttachmentKind.TEXT) {
                val bytes = readUpTo(it, MAX_TEXT_BYTES)
                val truncated = knownSize > bytes.size
                var text = bytes.toString(Charsets.UTF_8)
                if (truncated) text += "\n\n[File truncated at ${MAX_TEXT_BYTES / 1024} KB for sending.]"
                ChatAttachment(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    mimeType = mime,
                    kind = kind,
                    sizeBytes = if (knownSize > 0) knownSize else bytes.size.toLong(),
                    textContent = text
                )
            } else {
                val bytes = readCapped(it, MAX_ATTACHMENT_BYTES, name)
                ChatAttachment(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    mimeType = mime,
                    kind = kind,
                    sizeBytes = if (knownSize > 0) knownSize else bytes.size.toLong(),
                    base64Data = Base64.encodeToString(bytes, Base64.NO_WRAP)
                )
            }
        }
    }

    fun readAll(context: Context, uris: List<Uri>): List<ChatAttachment> =
        uris.take(MAX_ATTACHMENTS_PER_MESSAGE).map { read(context, it) }

    private fun readUpTo(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var remaining = maxBytes
        while (remaining > 0) {
            val n = input.read(buf, 0, minOf(buf.size, remaining))
            if (n < 0) break
            out.write(buf, 0, n)
            remaining -= n
        }
        return out.toByteArray()
    }

    private fun readCapped(input: InputStream, maxBytes: Long, name: String): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) {
                throw IllegalArgumentException(
                    "'$name' is larger than ${maxBytes / (1024 * 1024)} MB. Please attach a smaller file."
                )
            }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
