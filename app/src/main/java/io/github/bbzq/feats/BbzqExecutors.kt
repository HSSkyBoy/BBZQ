package io.github.bbzq.feats

import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

internal object BbzqExecutors {
    fun newBoundedDaemonPool(
        namePrefix: String,
        maxThreads: Int,
        keepAliveSec: Long = 60L,
    ): ExecutorService = ThreadPoolExecutor(
        maxThreads.coerceAtLeast(1),
        maxThreads.coerceAtLeast(1),
        keepAliveSec,
        TimeUnit.SECONDS,
        LinkedBlockingQueue(),
        daemonFactory(namePrefix),
    ).apply {
        allowCoreThreadTimeOut(true)
    }

    fun newSingleDaemonExecutor(name: String): ExecutorService =
        Executors.newSingleThreadExecutor(daemonFactory(name))

    fun newFixedDaemonPool(namePrefix: String, threads: Int): ExecutorService =
        Executors.newFixedThreadPool(threads.coerceAtLeast(1), daemonFactory(namePrefix))

    fun daemonFactory(namePrefix: String): ThreadFactory {
        val counter = AtomicInteger(1)
        return ThreadFactory { runnable ->
            Thread(runnable, "$namePrefix-${counter.getAndIncrement()}").apply {
                isDaemon = true
            }
        }
    }
}
