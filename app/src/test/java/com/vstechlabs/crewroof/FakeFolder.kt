package com.vstechlabs.crewroof

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.File
import java.io.FileNotFoundException
import java.nio.file.Files
import org.robolectric.Robolectric

/**
 * A folder as the phone's Files app gives it, kept in a real one. Can be broken like a memory card that was taken out. Not Android's own
 * DocumentsProvider, as Robolectric asks that one in a way it no longer answers.
 */
class FakeFolder : ContentProvider() {
    private fun file(id: String) = File(dir, id.removePrefix("root").trimStart('/'))
    private fun check() { if (broken) throw FileNotFoundException("gone") }

    override fun onCreate() = true
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?) = MatrixCursor(projection!!).also { c ->
        if (broken) throw IllegalStateException("gone")
        val parent = DocumentsContract.getDocumentId(uri)
        file(parent).listFiles().orEmpty().forEach { f -> c.newRow().add(Document.COLUMN_DOCUMENT_ID, "$parent/${f.name}").add(Document.COLUMN_DISPLAY_NAME, f.name).add(Document.COLUMN_SIZE, f.length()) }
    }
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor { check(); return ParcelFileDescriptor.open(file(DocumentsContract.getDocumentId(uri)), ParcelFileDescriptor.parseMode(mode)) }

    @Suppress("DEPRECATION")
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val uri = extras!!.getParcelable<Uri>("uri")!!; val id = DocumentsContract.getDocumentId(uri)
        if (method == "android:deleteDocument") { file(id).delete(); return null }
        check(); assert(method == "android:createDocument")
        val name = extras.getString(Document.COLUMN_DISPLAY_NAME)!!; val f = File(file(id), name)
        if (extras.getString(Document.COLUMN_MIME_TYPE) == Document.MIME_TYPE_DIR) f.mkdirs() else f.createNewFile()
        return Bundle().apply { putParcelable("uri", DocumentsContract.buildDocumentUriUsingTree(uri, "$id/$name")) }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        lateinit var dir: File
        var broken = false

        fun make(): Uri {
            dir = Files.createTempDirectory("folder").toFile(); broken = false
            Robolectric.setupContentProvider(FakeFolder::class.java, "test.folder")
            return DocumentsContract.buildTreeDocumentUri("test.folder", "root")
        }
    }
}
