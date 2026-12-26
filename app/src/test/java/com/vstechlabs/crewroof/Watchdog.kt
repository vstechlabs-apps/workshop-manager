package com.vstechlabs.crewroof

import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.rules.ExternalResource

/** Ends the run with a note of where the test was standing when one takes far too long. Otherwise a hanging test shows nothing at all. */
class Watchdog(private val seconds: Long) : ExternalResource() {
    private val done = java.util.concurrent.CountDownLatch(1)

    override fun before() {
        val test = Thread.currentThread()
        thread(isDaemon = true) {
            if (done.await(seconds, TimeUnit.SECONDS)) return@thread
            val stack = test.stackTrace.joinToString("\n") { "    at $it" }
            java.io.File("build/hang.txt").writeText("Hung for $seconds s:\n$stack\n")
            Runtime.getRuntime().halt(3)
        }
    }

    override fun after() = done.countDown()
}
