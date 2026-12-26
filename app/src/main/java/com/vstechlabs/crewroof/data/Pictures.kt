package com.vstechlabs.crewroof.data

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.text.TextPaint
import android.text.TextUtils
import android.util.LruCache
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The gallery's files. Photos are copied in, smaller and without the place where they were taken; the originals are never touched. */
object Pictures {
    const val LONGEST = 2048
    private const val SMALL = 480

    fun dir(ctx: Context) = File(ctx.filesDir, "gallery").apply { mkdirs() }
    fun file(ctx: Context, name: String) = File(dir(ctx), name)

    /** Upright, in the usual colours, on white, and no larger than [longest]. Null when it can't be read. */
    private fun decode(longest: Int, source: () -> ImageDecoder.Source): Bitmap? = try {
        val b = ImageDecoder.decodeBitmap(source()) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            d.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            val side = max(info.size.width, info.size.height)
            if (side > longest) d.setTargetSize(max(1, (info.size.width.toLong() * longest / side).toInt()), max(1, (info.size.height.toLong() * longest / side).toInt()))
        }
        if (!b.hasAlpha()) b else Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { drawColor(Color.WHITE); drawBitmap(b, 0f, 0f, null) }; it.setHasAlpha(false) }
    } catch (_: IOException) { null } catch (_: RuntimeException) { null } catch (_: OutOfMemoryError) { null }

    /** One of our own files. The tests can only open pictures from memory; these are small, so it makes no difference on a phone. */
    private fun mine(ctx: Context, name: String, longest: Int) = decode(longest) { ImageDecoder.createSource(ByteBuffer.wrap(file(ctx, name).readBytes())) }

    /** Copies a picked photo into the gallery and gives its new file name, or null when it can't be read or the phone is full. */
    suspend fun add(ctx: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        val b = decode(LONGEST) { ImageDecoder.createSource(ctx.contentResolver, uri) } ?: return@withContext null
        val name = "${UUID.randomUUID()}.jpg"
        try {
            file(ctx, name).outputStream().use { if (!b.compress(Bitmap.CompressFormat.JPEG, 86, it)) throw IOException() }
            name
        } catch (_: IOException) { file(ctx, name).delete(); null } finally { b.recycle() }
    }

    fun delete(ctx: Context, names: Collection<String>) = names.forEach { small.remove(it); file(ctx, it).delete() }

    private val small = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }

    fun cached(name: String): Bitmap? = small.get(name)
    suspend fun thumb(ctx: Context, name: String): Bitmap? = cached(name) ?: withContext(Dispatchers.IO) { mine(ctx, name, SMALL)?.also { small.put(name, it) } }
    suspend fun large(ctx: Context, name: String): Bitmap? = withContext(Dispatchers.IO) { mine(ctx, name, 1600) }

    private fun uri(ctx: Context, f: File): Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".share", f)

    /** Copies for sharing under plain names, so nothing about the client or the date goes along. */
    suspend fun share(ctx: Context, names: List<String>, stamp: List<String>): Boolean {
        val uris = withContext(Dispatchers.IO) {
            val folder = File(ctx.cacheDir, "share").apply { mkdirs() }
            names.mapIndexedNotNull { i, n ->
                val out = File(folder, "work-${i + 1}.jpg")
                try {
                    if (stamp.isEmpty()) file(ctx, n).copyTo(out, overwrite = true)
                    else {
                        val b = mine(ctx, n, LONGEST) ?: return@mapIndexedNotNull null
                        val done = stamped(b, stamp); out.outputStream().use { done.compress(Bitmap.CompressFormat.JPEG, 88, it) }; done.recycle()
                    }
                    uri(ctx, out)
                } catch (_: IOException) { null } catch (_: OutOfMemoryError) { null }
            }
        }
        return uris.isNotEmpty() && send(ctx, uris, "image/jpeg")
    }

    /** The shop's name and number on a dark strip under the photo, so it hides none of the work. */
    fun stamped(b: Bitmap, lines: List<String>): Bitmap {
        val size = max(b.width, b.height) / 34f
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD; textSize = size }
        val strip = (size * 2.2f).toInt()
        val out = Bitmap.createBitmap(b.width, b.height + strip, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(0xFF16202E.toInt()); drawBitmap(b, 0f, 0f, null)
            val text = lines.joinToString("  ·  "); val room = b.width - 2 * size
            p.measureText(text).let { if (it > room) p.textSize = max(size / 2, size * room / it) }
            drawText(TextUtils.ellipsize(text, p, room, TextUtils.TruncateAt.END).toString(), size, b.height + strip / 2f - (p.ascent() + p.descent()) / 2, p)
        }
        b.recycle(); return out
    }

    /** An empty place where the camera app may put one photo. It goes away with the other shared files. */
    fun shot(ctx: Context): Uri = uri(ctx, File(ctx.cacheDir, "share/shot-${UUID.randomUUID()}.jpg").apply { parentFile?.mkdirs() })

    /** Writes one file for sharing and opens the share sheet. */
    suspend fun shareFile(ctx: Context, name: String, type: String, write: (java.io.OutputStream) -> Unit): Boolean {
        val u = withContext(Dispatchers.IO) {
            try { uri(ctx, File(ctx.cacheDir, "share/$name").apply { parentFile?.mkdirs(); outputStream().use(write) }) } catch (_: IOException) { null } catch (_: RuntimeException) { null } // the PDF maker reports trouble this way
        }
        return u != null && send(ctx, listOf(u), type)
    }

    private fun send(ctx: Context, uris: List<Uri>, type: String): Boolean {
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        i.setType(type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Shows the pictures in the share sheet, and lets the chosen app read each of them.
        i.clipData = ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        return try { ctx.startActivity(Intent.createChooser(i, null)); true } catch (_: ActivityNotFoundException) { false }
    }
}
