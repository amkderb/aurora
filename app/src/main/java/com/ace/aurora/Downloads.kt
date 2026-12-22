package com.ace.aurora

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

object Downloads {
    data class Saved(val uriString: String, val path: String, val size: Long)

    suspend fun saveStream(
        ctx: Context,
        name: String,
        mime: String,
        input: InputStream,
        onProgress: (Long, Long) -> Unit
    ): Saved {
        val safeName = sanitizeFileName(name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = ctx.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime.ifBlank { "application/octet-stream" })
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
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                onProgress(total, total)
                return Saved(uri.toString(), "Downloads/Aurora/$safeName", total)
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
                val total = copyToFile(input, target, onProgress)
                return Saved(Uri.fromFile(target).toString(), "Downloads/Aurora/" + target.name, total)
            } catch (e: Throwable) {
                val fbDir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Aurora")
                try {
                    if (!fbDir.exists()) fbDir.mkdirs()
                    target = File(fbDir, safeName)
                    val total = copyToFile(input, target, onProgress)
                    return Saved(Uri.fromFile(target).toString(), "Aurora/" + target.name, total)
                } catch (e2: Throwable) {
                    try { input.close() } catch (_: Throwable) {}
                    throw e2
                }
            }
        }
    }

    private fun copyToFile(input: InputStream, target: File, onProgress: (Long, Long) -> Unit): Long {
        var total = 0L
        FileOutputStream(target).use { out ->
            val buf = ByteArray(64 * 1024)
            var last = 0L
            while (true) {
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
                return Saved(uri.toString(), "Downloads/Aurora/$safeName", 0L)
            } catch (e: Throwable) {
                try { resolver.delete(uri, null, null) } catch (_: Throwable) {}
                throw e
            }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Aurora")
            if (!dir.exists()) dir.mkdirs()
            val target = File(dir, safeName)
            FileOutputStream(target).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
            return Saved(Uri.fromFile(target).toString(), "Downloads/Aurora/" + target.name, target.length())
        }
    }

    fun share(ctx: Context, uriString: String, mime: String, title: String): Boolean {
        return try {
            val parsed = Uri.parse(uriString)
            val uri = if (parsed.scheme == "content") parsed else {
                val path = parsed.path ?: return false
                FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", File(path))
            }
            val i = Intent(Intent.ACTION_SEND).apply {
                type = mime.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(Intent.createChooser(i, "Share file").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun open(ctx: Context, uriString: String, mime: String): Boolean {
        return try {
            val parsed = Uri.parse(uriString)
            val uri = if (parsed.scheme == "content") parsed else {
                val path = parsed.path ?: return false
                FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", File(path))
            }
            val i = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(i)
            true
        } catch (_: Throwable) {
            false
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
