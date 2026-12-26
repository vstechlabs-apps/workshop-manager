package com.vstechlabs.crewroof.data

import android.content.Context
import android.net.Uri
import com.vstechlabs.crewroof.app
import com.vstechlabs.crewroof.logic.Codec
import com.vstechlabs.crewroof.logic.Shop
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Everything in one zip file: the records and the photos. The user chooses where it goes. */
object Backup {
    private const val DATA = "records.txt"
    private const val PHOTOS = "photos/"
    private const val MAX_TEXT = 64_000_000
    private const val MAX_PHOTO = 30_000_000L

    fun staging(ctx: Context) = File(ctx.cacheDir, "restore")

    internal fun write(ctx: Context, out: OutputStream, shop: Shop, photos: Boolean) = ZipOutputStream(out.buffered()).use { z ->
        z.putNextEntry(ZipEntry(DATA)); z.write(Codec.encode(shop).toByteArray()); z.closeEntry()
        z.setLevel(0) // photos don't get smaller
        if (photos) for (name in shop.files) {
            val f = Pictures.file(ctx, name)
            if (!f.exists()) continue
            z.putNextEntry(ZipEntry(PHOTOS + name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
        }
    }

    /** How many of a backup's photos are really there: in the backup, or still in the app. */
    fun photosFound(ctx: Context, shop: Shop) = shop.photos.count { File(staging(ctx), it.file).exists() || Pictures.file(ctx, it.file).exists() }

    suspend fun save(ctx: Context, to: Uri): Boolean = withContext(Dispatchers.IO) {
        val shop = ctx.app.store.shop.value
        try {
            val out = ctx.contentResolver.openOutputStream(to, "wt") ?: return@withContext false
            out.use { write(ctx, it, shop, photos = true) }
            ctx.app.prefs.update { it.copy(backup = System.currentTimeMillis()) }
            true
        } catch (_: IOException) { false } catch (_: SecurityException) { false } catch (_: IllegalArgumentException) { false }
    }

    /** Unpacks a backup next to the app's own files and reads it, without changing anything yet. Null when it is no complete backup. */
    suspend fun open(ctx: Context, from: Uri): Shop? = withContext(Dispatchers.IO) {
        val dir = staging(ctx).apply { deleteRecursively(); mkdirs() }
        var shop: Shop? = null
        try {
            (ctx.contentResolver.openInputStream(from) ?: return@withContext null).use { raw ->
                val z = ZipInputStream(raw.buffered())
                while (true) {
                    val e = z.nextEntry ?: break
                    val photo = e.name.removePrefix(PHOTOS)
                    when {
                        e.name == DATA -> shop = Codec.decode(String(limited(z, MAX_TEXT.toLong())))
                        // Only our own kind of names, so a made-up zip can't write anywhere else.
                        e.name.startsWith(PHOTOS) && Codec.PHOTO_NAME.matches(photo) -> File(dir, photo).writeBytes(limited(z, MAX_PHOTO))
                    }
                }
            }
        } catch (_: IOException) { shop = null } catch (_: SecurityException) { shop = null } catch (_: RuntimeException) { shop = null } catch (_: OutOfMemoryError) { shop = null }
        if (shop == null) dir.deleteRecursively()
        shop
    }

    private fun limited(z: ZipInputStream, max: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val part = ByteArray(16_384)
        while (true) { val n = z.read(part); if (n < 0) break; out.write(part, 0, n); if (out.size() > max) throw IOException("Too large") }
        return out.toByteArray()
    }

    /** Puts an opened backup in place of everything. Photos come first and old ones go last, so stopping halfway loses nothing. */
    suspend fun apply(ctx: Context, shop: Shop): Boolean = withContext(Dispatchers.IO) {
        try {
            staging(ctx).listFiles().orEmpty().forEach { it.copyTo(Pictures.file(ctx, it.name), overwrite = true) }
        } catch (_: IOException) { return@withContext false }
        val store = ctx.app.store
        val old = store.shop.value.files
        fun there(name: String) = Pictures.file(ctx, name).exists()
        val here = shop.copy(photos = shop.photos.filter { there(it.file) }, spends = shop.spends.map { if (it.file.isEmpty() || there(it.file)) it else it.copy(file = "") })
        store.update { here }
        store.settle()
        if (store.failed.value) return@withContext false
        Pictures.delete(ctx, old - here.files.toSet())
        staging(ctx).deleteRecursively()
        true
    }
}
