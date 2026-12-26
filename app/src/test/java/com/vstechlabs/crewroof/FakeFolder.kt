package com.vstechlabs.crewroof

import android.content.pm.ProviderInfo
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import java.io.File
import java.io.FileNotFoundException
import java.nio.file.Files
import org.robolectric.Robolectric

/** A folder as the phone's Files app gives it, kept in a real one. Can be broken like a memory card that was taken out. */
class FakeFolder : DocumentsProvider() {
    private fun file(id: String) = File(dir, id.removePrefix("root").trimStart('/'))
    private fun row(c: MatrixCursor, f: File, id: String) = c.newRow().add(Document.COLUMN_DOCUMENT_ID, id).add(Document.COLUMN_DISPLAY_NAME, f.name).add(Document.COLUMN_SIZE, f.length()).add(Document.COLUMN_MIME_TYPE, if (f.isDirectory) Document.MIME_TYPE_DIR else "x/y")
    private fun check() { if (broken) throw FileNotFoundException("gone") }

    override fun onCreate() = true
    override fun queryRoots(projection: Array<out String>?) = MatrixCursor(emptyArray())
    override fun queryDocument(documentId: String, projection: Array<out String>?) = MatrixCursor(COLUMNS).also { row(it, file(documentId), documentId) }
    override fun queryChildDocuments(parent: String, projection: Array<out String>?, sort: String?) = MatrixCursor(projection ?: COLUMNS).also { c -> check(); file(parent).listFiles().orEmpty().forEach { f -> row(c, f, "$parent/${f.name}") } }
    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor { check(); return ParcelFileDescriptor.open(file(documentId), ParcelFileDescriptor.parseMode(mode)) }
    override fun isChildDocument(parent: String, documentId: String) = documentId.startsWith(parent)
    override fun createDocument(parent: String, mime: String, name: String): String { check(); val f = File(file(parent), name); if (mime == Document.MIME_TYPE_DIR) f.mkdirs() else f.createNewFile(); return "$parent/$name" }
    override fun deleteDocument(documentId: String) { file(documentId).delete() }

    companion object {
        private val COLUMNS = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE, Document.COLUMN_MIME_TYPE)
        lateinit var dir: File
        var broken = false

        fun make(): Uri {
            dir = Files.createTempDirectory("folder").toFile(); broken = false
            Robolectric.buildContentProvider(FakeFolder::class.java).create(ProviderInfo().apply { authority = "test.folder"; exported = true; grantUriPermissions = true; readPermission = "android.permission.MANAGE_DOCUMENTS"; writePermission = readPermission })
            return DocumentsContract.buildTreeDocumentUri("test.folder", "root")
        }
    }
}
