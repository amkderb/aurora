package com.ace.aurora

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

class PauseGate {
    @Volatile var paused: Boolean = false
    @Volatile var cancelled: Boolean = false
}

private fun waitIfPaused(gate: PauseGate?) {
    while (gate != null && gate.paused && !gate.cancelled) {
        try { Thread.sleep(120) } catch (_: InterruptedException) { break }
    }
}

object Downloads {
    private const val TAG = "AuroraGecko"

    data class Saved(val uriString: String, val path: String, val size: Long)

    /** Extension to mime. These four are the ones Android often mislabels from a server header. */
    private val EXT_MIME = mapOf(
        "apk" to "application/vnd.android.package-archive",
        "zip" to "application/zip",
        "pdf" to "application/pdf",
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "webm" to "video/webm",
        "mkv" to "video/x-matroska",
        "mov" to "video/quicktime",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "ogg" to "audio/ogg",
        "opus" to "audio/ogg",
        "wav" to "audio/wav",
        "epub" to "application/epub+zip",
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "gif" to "image/gif",
        "webp" to "image/webp",
        "txt" to "text/plain",
        "html" to "text/html",
        "htm" to "text/html",
        "json" to "application/json",
        "csv" to "text/csv",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "7z" to "application/x-7z-compressed",
        "rar" to "application/vnd.rar",
        "gz" to "application/gzip",
        "tar" to "application/x-tar"
    )

    private val MIME_EXT = mapOf(
        "application/vnd.android.package-archive" to "apk",
        "application/zip" to "zip",
        "application/pdf" to "pdf",
        "video/mp4" to "mp4",
        "video/webm" to "webm",
        "audio/mpeg" to "mp3",
        "audio/mp4" to "m4a",
        "image/png" to "png",
        "image/jpeg" to "jpg",
        "application/epub+zip" to "epub",
        "application/json" to "json"
    )

    fun extOf(name: String): String {
        val clean = name.substringBefore('?').substringAfterLast('/')
        val dot = clean.lastIndexOf('.')
        return if (dot > 0 && dot < clean.length - 1) clean.substring(dot + 1).lowercase() else ""
    }

    fun mimeForName(name: String): String? = EXT_MIME[extOf(name)]

    fun extForMime(mime: String): String? = MIME_EXT[mime.substringBefore(';').trim().lowercase()]

    /** The mime an app should open this file with: a known extension wins, then a real header, then the system map. */
    fun mimeFor(name: String, headerMime: String?): String {
        val header = headerMime?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        val byName = mimeForName(name)
        if (byName != null) return byName
        val generic = header.isBlank() || header == "application/octet-stream" || header == "binary/octet-stream" ||
            header == "application/force-download" || header == "application/download" || header == "application/x-download"
        if (!generic) return header
        val ext = extOf(name)
        if (ext.isNotEmpty()) {
            return try {
                android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
            } catch (_: Throwable) {
                "application/octet-stream"
            }
        }
        return "application/octet-stream"
    }

    private fun providerUri(ctx: Context, file: File): String {
        return try {
            FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file).toString()
        } catch (_: Throwable) {
            Uri.fromFile(file).toString()
        }
    }

    /** Bytes the file really holds, or -1 when it cannot be measured. */
    fun sizeOf(ctx: Context, uriString: String): Long {
        return try {
            val uri = Uri.parse(uriString)
            when (uri.scheme) {
                "content" -> {
                    var n = -1L
                    try {
                        ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { n = it.length }
                    } catch (_: Throwable) {
                    }
                    if (n < 0) {
                        try {
                            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                                if (c.moveToFirst()) {
                                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                                    if (idx >= 0 && !c.isNull(idx)) n = c.getLong(idx)
                                }
                            }
                        } catch (_: Throwable) {
                        }
                    }
                    n
                }
                "file" -> {
                    val f = File(uri.path ?: "")
                    if (f.exists()) f.length() else -1L
                }
                else -> -1L
            }
        } catch (_: Throwable) {
            -1L
        }
    }

    suspend fun saveStream(
        ctx: Context,
        name: String,
        mime: String,
        input: InputStream,
        gate: PauseGate? = null,
        onProgress: (Long, Long) -> Unit
    ): Saved {
        val safeName = sanitizeFileName(name)
        val fileMime = mimeFor(safeName, mime)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = ctx.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                put(MediaStore.MediaColumns.MIME_TYPE, fileMime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Aurora")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val uri = resolver.insert(collection, values) ?: throw IllegalStateException("Could not create the file")
            try {
                var total = 0L
                resolver.openOutputStream(uri)?.use { out ->
                    val buf = ByteArray(64 * 1024)
                    var last = 0L
                    while (true) {
                        waitIfPaused(gate)
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        total += n
                        val now = System.currentTimeMillis()
                        if (now - last > 250L) {
                            last = now
                            onProgress(total, -1L)
                        }
                    }
                    out.flush()
                } ?: throw IllegalStateException("Could not open the file")
                if (total <= 0L) throw IllegalStateException("The file was empty")
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                val check = sizeOf(ctx, uri.toString())
                if (check == 0L) throw IllegalStateException("The file did not save")
                val finalSize = if (check > 0) check else total
                Log.i(TAG, "download saved name=$safeName mime=$fileMime size=$finalSize uri=$uri")
                onProgress(finalSize, finalSize)
                return Saved(uri.toString(), "Downloads/Aurora/$safeName", finalSize)
            } catch (e: Throwable) {
                try { resolver.delete(uri, null, null) } catch (_: Throwable) {}
                throw e
            } finally {
                try { input.close() } catch (_: Throwable) {}
            }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Aurora")
            var target = File(dir, safeName)
            try {
                if (!dir.exists()) dir.mkdirs()
                val total = copyToFile(input, target, gate, onProgress)
                if (total <= 0L) {
                    try { target.delete() } catch (_: Throwable) {}
                    throw IllegalStateException("The file was empty")
                }
                val uri = providerUri(ctx, target)
                Log.i(TAG, "download saved name=$safeName mime=$fileMime size=$total uri=$uri")
                return Saved(uri, "Downloads/Aurora/" + target.name, total)
            } catch (e: Throwable) {
                val fbDir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Aurora")
                try {
                    if (!fbDir.exists()) fbDir.mkdirs()
                    target = File(fbDir, safeName)
                    val total = copyToFile(input, target, gate, onProgress)
                    if (total <= 0L) throw IllegalStateException("The file was empty")
                    val uri = providerUri(ctx, target)
                    Log.i(TAG, "download saved name=$safeName mime=$fileMime size=$total uri=$uri")
                    return Saved(uri, "Aurora/" + target.name, total)
                } catch (e2: Throwable) {
                    try { input.close() } catch (_: Throwable) {}
                    throw e2
                }
            }
        }
    }

    private fun copyToFile(input: InputStream, target: File, gate: PauseGate? = null, onProgress: (Long, Long) -> Unit): Long {
        var total = 0L
        FileOutputStream(target).use { out ->
            val buf = ByteArray(64 * 1024)
            var last = 0L
            while (true) {
                waitIfPaused(gate)
                val n = input.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
                total += n
                val now = System.currentTimeMillis()
                if (now - last > 250L) {
                    last = now
                    onProgress(total, -1L)
                }
            }
            out.flush()
        }
        try { input.close() } catch (_: Throwable) {}
        onProgress(total, total)
        return total
    }

    suspend fun saveBitmap(ctx: Context, name: String, bmp: Bitmap): Saved {
        val safeName = sanitizeFileName(name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = ctx.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Aurora")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create the screenshot")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    out.flush()
                } ?: throw IllegalStateException("Could not open the screenshot")
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                val size = sizeOf(ctx, uri.toString()).let { if (it > 0) it else 0L }
                Log.i(TAG, "download saved name=$safeName mime=image/png size=$size uri=$uri")
                return Saved(uri.toString(), "Downloads/Aurora/$safeName", size)
            } catch (e: Throwable) {
                try { resolver.delete(uri, null, null) } catch (_: Throwable) {}
                throw e
            }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Aurora")
            if (!dir.exists()) dir.mkdirs()
            val target = File(dir, safeName)
            FileOutputStream(target).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
            return Saved(providerUri(ctx, target), "Downloads/Aurora/" + target.name, target.length())
        }
    }

    private fun toContentUri(ctx: Context, uriString: String): Uri? {
        return try {
            val parsed = Uri.parse(uriString)
            when (parsed.scheme) {
                "content" -> parsed
                "file" -> {
                    val path = parsed.path ?: return null
                    FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", File(path))
                }
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun share(ctx: Context, uriString: String, mime: String, title: String): Boolean {
        return try {
            val uri = toContentUri(ctx, uriString) ?: return false
            val finalMime = mimeFor(title, mime)
            val i = Intent(Intent.ACTION_SEND).apply {
                type = finalMime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                clipData = ClipData.newUri(ctx.contentResolver, title.ifBlank { "file" }, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(Intent.createChooser(i, "Share file").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Throwable) {
            false
        }
    }

    /** Intent that opens a saved file with whatever app handles its real mime. */
    fun viewIntent(ctx: Context, uriString: String, mime: String, name: String): Intent? {
        val uri = toContentUri(ctx, uriString) ?: return null
        val finalMime = mimeFor(if (name.isNotBlank()) name else uri.lastPathSegment ?: "", mime)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, finalMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = ClipData.newUri(ctx.contentResolver, name.ifBlank { "file" }, uri)
        }
    }

    /** Opens a saved file. Returns null on success, or the message to show. */
    fun open(ctx: Context, uriString: String, mime: String, name: String): String? {
        val uri = toContentUri(ctx, uriString) ?: return "Couldn't open the file"
        val size = sizeOf(ctx, uri.toString())
        if (size == 0L) return "The file is empty, download it again"
        if (size < 0L && uri.scheme == "file") return "The file isn't on the phone any more"
        val finalMime = mimeFor(if (name.isNotBlank()) name else uri.lastPathSegment ?: "", mime)
        Log.i(TAG, "download open mime=$finalMime name=$name uri=$uri")
        val isApk = extOf(name) == "apk" || finalMime == "application/vnd.android.package-archive"
        if (isApk && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val can = try { ctx.packageManager.canRequestPackageInstalls() } catch (_: Throwable) { true }
            if (!can) {
                return try {
                    ctx.startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    Log.i(TAG, "download open install permission needed name=$name")
                    "Allow installs from Aurora, then tap the file again"
                } catch (_: Throwable) {
                    "Allow installs from Aurora in Settings, then tap the file again"
                }
            }
        }
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, finalMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = ClipData.newUri(ctx.contentResolver, name.ifBlank { "file" }, uri)
        }
        return try {
            ctx.startActivity(i)
            Log.i(TAG, "download open started name=$name mime=$finalMime")
            null
        } catch (e: ActivityNotFoundException) {
            Log.i(TAG, "download open failed name=$name err=no_app")
            "No app on the phone can open this file"
        } catch (e: Throwable) {
            Log.i(TAG, "download open failed name=$name err=${e.javaClass.simpleName}")
            "Couldn't open the file"
        }
    }
}

fun sanitizeFileName(raw: String): String {
    var n = raw.trim().replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1f]"), "_")
    n = n.trim('.', ' ')
    if (n.isEmpty()) n = "download"
    if (n.length > 120) {
        val dot = n.lastIndexOf('.')
        n = if (dot > 0 && n.length - dot <= 10) n.substring(0, 110) + n.substring(dot) else n.substring(0, 120)
    }
    return n
}
