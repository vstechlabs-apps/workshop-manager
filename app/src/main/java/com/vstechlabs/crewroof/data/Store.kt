package com.vstechlabs.crewroof.data

import android.content.Context
import android.util.AtomicFile
import com.vstechlabs.crewroof.logic.Codec
import com.vstechlabs.crewroof.logic.Shop
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The shop's records: one text file, kept in memory while the app is open. It is written completely after every change, and the old
 * file is replaced only once the new one is safely on the phone.
 */
class Store(context: Context) {
    private val dir = context.filesDir
    private val file = AtomicFile(File(dir, "shop.txt"))
    private val writer = Executors.newSingleThreadExecutor()

    /** The file was there but couldn't be read. It is kept under another name, and the user is told. */
    var damaged = false
        private set

    private val flow = MutableStateFlow(load())
    val shop: StateFlow<Shop> = flow

    private val trouble = MutableStateFlow(false)
    /** The last change isn't on the phone yet, most likely because the phone is full. */
    val failed: StateFlow<Boolean> = trouble

    private fun load(): Shop {
        if (!file.baseFile.exists() && !File(dir, "shop.txt.bak").exists()) return Shop()
        val text = try { String(file.readFully()) } catch (_: IOException) { "" }
        Codec.decode(text)?.let { return it }
        damaged = true
        runCatching { file.baseFile.copyTo(File(dir, "shop-damaged-${System.currentTimeMillis()}.txt")) }
        return Shop()
    }

    @Synchronized
    fun update(change: (Shop) -> Shop) {
        val next = change(flow.value)
        if (next == flow.value) return
        flow.value = next
        writer.execute { if (flow.value === next) trouble.value = !write(next) } // a newer change is already waiting
    }

    private fun write(s: Shop): Boolean {
        val out = try { file.startWrite() } catch (_: IOException) { return false }
        return try { out.write(Codec.encode(s).toByteArray()); file.finishWrite(out); true } catch (_: IOException) { file.failWrite(out); false }
    }

    /** Tries again after "phone is full". */
    fun retry() = writer.execute { trouble.value = !write(flow.value) }

    /** Waits until everything is on the phone. */
    fun settle() { writer.submit { }.get(20, TimeUnit.SECONDS) }
}
