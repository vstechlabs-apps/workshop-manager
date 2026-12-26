package com.vstechlabs.crewroof.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.vstechlabs.crewroof.App
import com.vstechlabs.crewroof.app
import com.vstechlabs.crewroof.logic.AutoNames
import com.vstechlabs.crewroof.logic.Shop
import android.util.Log
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Keeps copies in a folder the user picked once: the records of the last three days as small files, and each photo a single time. It runs
 * after every change while the app is alive, without any permission.
 */
object AutoBackup {
    private const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    private const val PHOTOS = "crewroof-photos"
    private val one = Mutex()

    private class Entry(val uri: Uri, val size: Long)

    /** Waits a moment after a change, so a few quick taps become one file. The first round, at the start, makes up for a missed one. */
    fun watch(app: App, scope: CoroutineScope) = scope.launch { withContext(Dispatchers.IO) { app.store }.shop.collectLatest { delay(2500); run(app) } }

    /** Starts using [folder] and saves the first copy at once. */
    suspend fun start(app: App, folder: Uri): Boolean {
        try { app.contentResolver.takePersistableUriPermission(folder, ACCESS) } catch (_: SecurityException) { return false }
        val before = app.prefs.settings.value.autoFolder
        if (before.isNotEmpty() && before != folder.toString()) release(app, before)
        app.prefs.update { it.copy(autoFolder = folder.toString(), autoLast = 0, autoFailed = false) }
        run(app)
        return !app.prefs.settings.value.autoFailed
    }

    /** The copies already saved stay in the folder. */
    fun stop(app: App) {
        release(app, app.prefs.settings.value.autoFolder)
        app.prefs.update { it.copy(autoFolder = "", autoLast = 0, autoFailed = false) }
    }

    private fun release(app: App, folder: String) {
        try { app.contentResolver.releasePersistableUriPermission(Uri.parse(folder), ACCESS) } catch (_: SecurityException) { /* was already gone */ }
    }

    private suspend fun run(app: App) = one.withLock {
        val folder = app.prefs.settings.value.autoFolder
        if (folder.isEmpty()) return@withLock
        val shop = app.store.shop.value
        // Empty records never replace a good copy: it may be a fresh start before a restore.
        if (shop.workers.isEmpty() && shop.sites.isEmpty() && shop.papers.isEmpty() && shop.files.isEmpty()) return@withLock
        val ok = withContext(Dispatchers.IO) { safely { save(app, Uri.parse(folder), shop) } ?: false }
        // The folder may have been changed or switched off meanwhile.
        app.prefs.update { if (it.autoFolder != folder) it else it.copy(autoLast = if (ok) System.currentTimeMillis() else it.autoLast, autoFailed = !ok) }
    }

    /** A folder app (a memory card, for example) can fail in many ways, none of which may close CrewRoof. */
    private inline fun <T> safely(work: () -> T): T? = try { work() } catch (e: IOException) { note(e) } catch (e: RuntimeException) { note(e) }
    private fun note(e: Exception): Nothing? { Log.w("CrewRoof", "Automatic backup", e); return null }

    private fun list(ctx: Context, dir: Uri): Map<String, Entry> {
        val out = HashMap<String, Entry>()
        ctx.contentResolver.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(dir, DocumentsContract.getDocumentId(dir)), arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE), null, null, null,
        )?.use { c -> while (c.moveToNext()) out[c.getString(1).orEmpty()] = Entry(DocumentsContract.buildDocumentUriUsingTree(dir, c.getString(0)), if (c.isNull(2)) -1 else c.getLong(2)) }
        return out
    }

    private fun root(tree: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    private fun put(ctx: Context, dir: Uri, there: Entry?, type: String, name: String, write: (OutputStream) -> Unit) {
        val to = there?.uri ?: DocumentsContract.createDocument(ctx.contentResolver, dir, type, name) ?: throw IOException(name)
        (ctx.contentResolver.openOutputStream(to, "wt") ?: throw IOException(name)).use(write)
    }

    private fun save(ctx: Context, tree: Uri, shop: Shop): Boolean {
        val top = root(tree); val files = list(ctx, top)
        val name = AutoNames.name(LocalDate.now())
        put(ctx, top, files[name], "application/zip", name) { Backup.write(ctx, it, shop, photos = false) }
        // Only after the new copy is safe.
        AutoNames.old(files.keys + name).forEach { old -> files[old]?.let { DocumentsContract.deleteDocument(ctx.contentResolver, it.uri) } }
        if (shop.files.isEmpty()) return true
        val dir = files[PHOTOS]?.uri ?: DocumentsContract.createDocument(ctx.contentResolver, top, Document.MIME_TYPE_DIR, PHOTOS) ?: return false
        val photos = list(ctx, dir)
        for (n in shop.files) {
            val f = Pictures.file(ctx, n); val there = photos[n]
            // Another size means that the copy was cut short, for example by a full card.
            if (f.exists() && (there == null || (there.size >= 0 && there.size != f.length()))) put(ctx, dir, there, "image/jpeg", n) { out -> f.inputStream().use { it.copyTo(out) } }
        }
        return true
    }

    /** Reads the newest good copy in a folder, photos too, without changing anything yet. */
    suspend fun open(ctx: Context, tree: Uri): Shop? = withContext(Dispatchers.IO) {
        safely {
            val files = list(ctx, root(tree))
            val shop = AutoNames.newest(files.keys).firstNotNullOfOrNull { Backup.open(ctx, files.getValue(it).uri) } ?: return@safely null
            val photos = files[PHOTOS]?.let { list(ctx, it.uri) }.orEmpty()
            for (n in shop.files) photos[n]?.let { e -> ctx.contentResolver.openInputStream(e.uri)?.use { from -> File(Backup.staging(ctx), n).outputStream().use { from.copyTo(it) } } }
            shop
        }
    }
}
