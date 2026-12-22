package io.github.bbzq.feats

import android.content.Context
import java.util.concurrent.atomic.AtomicBoolean

internal object BbzqLevelGate {
    private const val MIN_LEVEL = 2
    private const val NOT_READY_RETRY_MS = 1_500L
    private const val LOGGED_OUT_RETRY_MS = 5_000L
    private const val UNKNOWN_RETRY_MS = 10_000L

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var hostClassLoader: ClassLoader? = null

    @Volatile
    private var enabled = false

    @Volatile
    private var decision: Boolean? = null

    @Volatile
    private var retryAtMs = 0L

    @Volatile
    private var logger: ((String) -> Unit)? = null

    @Volatile
    private var onAllowedCallback: (() -> Unit)? = null

    private val allowedNotified = AtomicBoolean(false)
    private val lock = Any()
    private val evaluating = ThreadLocal<Boolean>()

    fun init(
        context: Context,
        classLoader: ClassLoader,
        onAllowed: (() -> Unit)? = null,
        log: ((String) -> Unit)? = null,
    ) {
        logger = log
        appContext = context.applicationContext ?: context
        hostClassLoader = classLoader
        onAllowedCallback = onAllowed
        allowedNotified.set(false)
        enabled = true
        decision = null
        retryAtMs = 0L
    }

    fun isAllowed(): Boolean {
        if (!enabled) return true
        decision?.let { return it }
        if (evaluating.get() == true) return false
        if (System.currentTimeMillis() < retryAtMs) return false
        var notifyAllowed = false
        val result = synchronized(lock) {
            decision?.let { return it }
            if (System.currentTimeMillis() < retryAtMs) return false
            evaluate().also { allowed ->
                if (allowed && allowedNotified.compareAndSet(false, true)) {
                    notifyAllowed = true
                }
            }
        }
        if (notifyAllowed) {
            onAllowedCallback?.invoke()
        }
        return result
    }

    fun reevaluateNow(): Boolean {
        if (!enabled) return true
        if (decision == null) {
            retryAtMs = 0L
        }
        return isAllowed()
    }

    private fun evaluate(): Boolean {
        val ctx = appContext ?: return false
        val cl = hostClassLoader ?: return false
        evaluating.set(true)
        try {
            return when (val resolution = HostAccountResolver.resolveDetailed(ctx, cl, logger)) {
                is HostAccountResolver.Resolution.NotReady -> {
                    retryAtMs = System.currentTimeMillis() + NOT_READY_RETRY_MS
                    logger?.invoke("BbzqLevelGate: host account not ready (${resolution.reason}), retry later")
                    false
                }
                is HostAccountResolver.Resolution.Ready -> {
                    val snapshot = resolution.snapshot
                    when {
                        !snapshot.loggedIn -> {
                            retryAtMs = System.currentTimeMillis() + LOGGED_OUT_RETRY_MS
                            logger?.invoke("BbzqLevelGate: not logged in yet, retry later")
                            false
                        }
                        snapshot.level <= 0 -> {
                            retryAtMs = System.currentTimeMillis() + UNKNOWN_RETRY_MS
                            logger?.invoke("BbzqLevelGate: level not available yet, retry later")
                            false
                        }
                        snapshot.level >= MIN_LEVEL -> {
                            logger?.invoke("BbzqLevelGate: allowed=true loggedIn=true level=${snapshot.level}")
                            decision = true
                            true
                        }
                        else -> {
                            logger?.invoke("BbzqLevelGate: allowed=false loggedIn=true level=${snapshot.level}")
                            decision = false
                            false
                        }
                    }
                }
            }
        } finally {
            evaluating.remove()
        }
    }

}
