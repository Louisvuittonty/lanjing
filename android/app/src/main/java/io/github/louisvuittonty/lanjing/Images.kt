package io.github.louisvuittonty.lanjing

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.URI
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val IMAGE_LIMIT = 50L * 1024 * 1024
private const val CACHE_LIMIT = 512L * 1024 * 1024
private val originalsLock = Mutex()
private val originalPath = Regex("/full/[a-z0-9]{2}/wallhaven-([a-z0-9]{1,32})[.](?:png|jpe?g)")

private fun Context.originals() = File(cacheDir, "originals").apply {
    if (!isDirectory && !mkdirs() && !isDirectory) throw IOException("Cache unavailable")
}

private fun File.entries() = listFiles()?.filter { it.isFile }
    ?: throw IOException("Cannot list originals")

private fun File.removeEntry() {
    if (!delete() && exists()) throw IOException("Cannot remove cached image")
}

suspend fun cacheSize(context: Context): Long = withContext(Dispatchers.IO) {
    originalsLock.withLock { context.originals().entries().sumOf { it.length() } }
}

suspend fun clearCache(context: Context): Unit = withContext(Dispatchers.IO) {
    originalsLock.withLock { context.originals().entries().forEach { it.removeEntry() } }
}

// Check the container and end marker, then probe dimensions without allocating the bitmap.
private fun File.imageExtension(): String? {
    val size = length()
    if (size !in 12L..IMAGE_LIMIT) return null
    val ext = RandomAccessFile(this, "r").use { input ->
        when (input.readUnsignedShort()) {
            0x8950 -> {
                if (input.readUnsignedShort() != 0x4E47 || input.readInt() != 0x0D0A1A0A) return null
                input.seek(size - 12)
                if (input.readInt() != 0 || input.readLong() != 0x49454E44AE426082L) return null
                "png"
            }
            0xFFD8 -> {
                if (input.read() != 0xFF) return null
                input.seek(size - 2)
                if (input.readUnsignedShort() != 0xFFD9) return null
                "jpg"
            }
            else -> return null
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(absolutePath, bounds)
    return ext.takeIf { bounds.outWidth > 0 && bounds.outHeight > 0 }
}

private suspend fun InputStream.copyImage(out: OutputStream, expected: Long) {
    if (expected > IMAGE_LIMIT) throw IOException("Image exceeds 50 MiB")
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        currentCoroutineContext().ensureActive()
        val count = read(buffer)
        if (count < 0) break
        total += count
        if (total > IMAGE_LIMIT) throw IOException("Image exceeds 50 MiB")
        out.write(buffer, 0, count)
    }
    if (expected >= 0 && expected != total) throw IOException("Incomplete image")
}

suspend fun original(context: Context, w: Wall): File = withContext(Dispatchers.IO) {
    val uri = URI(w.path)
    require(uri.scheme.equals("https", true) && uri.host.equals("w.wallhaven.cc", true) &&
        uri.port in listOf(-1, 443) && uri.rawUserInfo == null && uri.rawQuery == null &&
        uri.rawFragment == null && originalPath.matchEntire(uri.rawPath)?.groupValues?.get(1) == w.id
    ) { "Invalid original URL" }

    originalsLock.withLock {
        val dir = context.originals()
        val files = dir.entries().sortedBy { it.lastModified() }
        files.filter { it.extension == "part" }.forEach { it.removeEntry() }
        val recent = maxOf(System.currentTimeMillis(), (files.lastOrNull()?.lastModified() ?: 0L) + 1)
        for (ext in listOf("jpg", "png")) {
            val hit = File(dir, "${w.id}.$ext")
            if (!hit.isFile) continue
            if (hit.imageExtension() == ext) {
                hit.setLastModified(recent)
                return@withLock hit
            }
            hit.removeEntry()
        }

        val temp = File.createTempFile("original-", ".part", dir)
        try {
            val connection = uri.toURL().openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                connection.setRequestProperty("Accept-Encoding", "identity")
                val status = connection.responseCode
                if (status != 200) throw IOException("HTTP $status")
                val expected = connection.contentLengthLong
                connection.inputStream.use { src ->
                    temp.outputStream().use { src.copyImage(it, expected) }
                }
            } finally {
                connection.disconnect()
            }
            val ext = temp.imageExtension() ?: throw IOException("Invalid PNG or JPEG")
            currentCoroutineContext().ensureActive()
            var bytes = files.sumOf { it.length() } + temp.length()
            for (old in files) {
                if (bytes <= CACHE_LIMIT) break
                bytes -= old.length()
                old.removeEntry()
            }
            val result = File(dir, "${w.id}.$ext")
            temp.setLastModified(recent)
            if (!temp.renameTo(result)) throw IOException("Cannot commit original")
            result
        } finally {
            temp.delete()
        }
    }
}

/** API 26–28: app-specific external Pictures, not a gallery or shareable URI. */
suspend fun saveImage(context: Context, file: File): Uri = withContext(Dispatchers.IO) {
    originalsLock.withLock {
        val ext = file.imageExtension() ?: throw IOException("Invalid or oversized image")
        val name = "Lanjing-${UUID.randomUUID()}.$ext"
        val size = file.length()
        if (Build.VERSION.SDK_INT < 29) {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                ?: throw IOException("Pictures unavailable")
            val target = File(dir, name)
            try {
                file.inputStream().use { src -> target.outputStream().use { src.copyImage(it, size) } }
                currentCoroutineContext().ensureActive()
                Uri.fromFile(target)
            } catch (t: Throwable) {
                target.delete()
                throw t
            }
        } else {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, if (ext == "png") "image/png" else "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Lanjing")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Cannot create picture")
            try {
                file.inputStream().use { src ->
                    val out = resolver.openOutputStream(uri) ?: throw IOException("Cannot open picture")
                    out.use { src.copyImage(it, size) }
                }
                currentCoroutineContext().ensureActive()
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                if (resolver.update(uri, values, null, null) != 1) throw IOException("Cannot publish picture")
                uri
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        }
    }
}
