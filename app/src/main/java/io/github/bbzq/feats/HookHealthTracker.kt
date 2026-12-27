package io.github.bbzq.feats

import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

enum class HookHealthState(val sortOrder: Int) {
    FAILED(0),
    PARTIAL(1),
    PENDING(2),
    ACTIVE(3),
    IDLE(4);

    val isIssue: Boolean
        get() = this == FAILED || this == PARTIAL
}

data class HookHealthSnapshot(
    val tag: String,
    val state: HookHealthState,
    val attempted: Int,
    val installed: Int,
    val failed: Int,
    val hits: Long,
    val runtimeErrors: Int,
    val markedInstalled: Boolean,
    val errors: List<String>,
)

data class HookHealthSummary(
    val total: Int,
    val active: Int,
    val pending: Int,
    val partial: Int,
    val failed: Int,
    val idle: Int,
) {
    val issues: Int
        get() = partial + failed
}

object HookHealthTracker {
    const val EXTRA_HOOK_HEALTH_JSON = "io.github.bbzq.extra.HOOK_HEALTH_JSON"
    private const val MAX_ERRORS_PER_HOOK = 5
    private const val MAX_ERROR_LENGTH = 160

    class Stats internal constructor(
        val tag: String,
    ) {
        val attempted = AtomicInteger(0)
        val installed = AtomicInteger(0)
        val failed = AtomicInteger(0)
        val hits = AtomicLong(0L)
        val runtimeErrors = AtomicInteger(0)
        val markedInstalled = AtomicBoolean(false)
        private val errorQueue = ConcurrentLinkedQueue<String>()

        fun recordInstallSuccess() {
            attempted.incrementAndGet()
            installed.incrementAndGet()
        }

        fun recordInstallFailure(throwable: Throwable?) {
            attempted.incrementAndGet()
            failed.incrementAndGet()
            addError("install", throwable)
        }

        fun recordStartFailure(throwable: Throwable?) {
            failed.incrementAndGet()
            addError("start", throwable)
        }

        fun recordHit() {
            hits.incrementAndGet()
        }

        fun recordRuntimeError(throwable: Throwable?) {
            runtimeErrors.incrementAndGet()
            addError("runtime", throwable)
        }

        fun errors(): List<String> = errorQueue.toList()

        private fun addError(phase: String, throwable: Throwable?) {
            if (errorQueue.size >= MAX_ERRORS_PER_HOOK) return
            val detail = throwable?.let {
                "${it.javaClass.simpleName}: ${it.message.orEmpty()}".trim()
            } ?: "unknown"
            errorQueue.add("[$phase] $detail".take(MAX_ERROR_LENGTH))
        }

        internal fun toSnapshot(): HookHealthSnapshot {
            val attemptedCount = attempted.get()
            val installedCount = installed.get()
            val failedCount = failed.get()
            val hitCount = hits.get()
            val runtimeErrorCount = runtimeErrors.get()
            val isMarkedInstalled = markedInstalled.get()
            val state = classify(
                attempted = attemptedCount,
                installed = installedCount,
                failed = failedCount,
                hits = hitCount,
                runtimeErrors = runtimeErrorCount,
                markedInstalled = isMarkedInstalled,
            )
            return HookHealthSnapshot(
                tag = tag,
                state = state,
                attempted = attemptedCount,
                installed = installedCount,
                failed = failedCount,
                hits = hitCount,
                runtimeErrors = runtimeErrorCount,
                markedInstalled = isMarkedInstalled,
                errors = errors(),
            )
        }
    }

    private val statsMap = ConcurrentHashMap<String, Stats>()
    private val currentTagHolder = ThreadLocal<String?>()

    @Volatile
    private var importedSnapshots: List<HookHealthSnapshot> = emptyList()

    fun reset() {
        statsMap.clear()
        currentTagHolder.remove()
        importedSnapshots = emptyList()
    }

    fun importJson(raw: String?) {
        importedSnapshots = fromJson(raw)
    }

    fun statsOf(tag: String): Stats = statsMap.computeIfAbsent(tag) { Stats(it) }

    fun currentTag(): String? = currentTagHolder.get()

    fun currentStats(): Stats? = currentTagHolder.get()?.let(::statsOf)

    inline fun <T> withTag(tag: String, block: () -> T): T {
        val previous = pushTag(tag)
        return try {
            block()
        } finally {
            popTag(previous)
        }
    }

    @PublishedApi
    internal fun pushTag(tag: String): String? {
        val previous = currentTagHolder.get()
        statsOf(tag)
        currentTagHolder.set(tag)
        return previous
    }

    @PublishedApi
    internal fun popTag(previous: String?) {
        if (previous == null) {
            currentTagHolder.remove()
        } else {
            currentTagHolder.set(previous)
        }
    }

    fun recordInstalledFlag(tag: String, installed: Boolean) {
        if (installed) {
            statsOf(tag).markedInstalled.set(true)
        }
    }

    fun recordStartFailure(tag: String, throwable: Throwable?) {
        statsOf(tag).recordStartFailure(throwable)
    }

    fun snapshot(): List<HookHealthSnapshot> {
        if (statsMap.isEmpty()) return importedSnapshots
        return statsMap.values
            .map(Stats::toSnapshot)
            .sortedWith(compareBy({ it.state.sortOrder }, { it.tag }))
    }

    fun toJson(snapshots: List<HookHealthSnapshot> = snapshot()): String {
        val array = JSONArray()
        snapshots.forEach { item ->
            val errors = JSONArray()
            item.errors.forEach(errors::put)
            array.put(
                JSONObject()
                    .put("tag", item.tag)
                    .put("attempted", item.attempted)
                    .put("installed", item.installed)
                    .put("failed", item.failed)
                    .put("hits", item.hits)
                    .put("runtimeErrors", item.runtimeErrors)
                    .put("markedInstalled", item.markedInstalled)
                    .put("errors", errors),
            )
        }
        return array.toString()
    }

    fun fromJson(raw: String?): List<HookHealthSnapshot> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = ArrayList<HookHealthSnapshot>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val tag = obj.optString("tag").takeIf { it.isNotBlank() } ?: continue
                val attempted = obj.optInt("attempted", 0)
                val installed = obj.optInt("installed", 0)
                val failed = obj.optInt("failed", 0)
                val hits = obj.optLong("hits", 0L)
                val runtimeErrors = obj.optInt("runtimeErrors", 0)
                val markedInstalled = obj.optBoolean("markedInstalled", false)
                val errArray = obj.optJSONArray("errors")
                val errors = buildList {
                    if (errArray != null) {
                        for (j in 0 until errArray.length()) {
                            val msg = errArray.optString(j)
                            if (msg.isNotBlank()) add(msg)
                        }
                    }
                }
                result += HookHealthSnapshot(
                    tag = tag,
                    state = classify(attempted, installed, failed, hits, runtimeErrors, markedInstalled),
                    attempted = attempted,
                    installed = installed,
                    failed = failed,
                    hits = hits,
                    runtimeErrors = runtimeErrors,
                    markedInstalled = markedInstalled,
                    errors = errors,
                )
            }
            result.sortedWith(compareBy({ it.state.sortOrder }, { it.tag }))
        }.getOrDefault(emptyList())
    }

    fun summarize(snapshots: List<HookHealthSnapshot>): HookHealthSummary {
        var active = 0
        var pending = 0
        var partial = 0
        var failed = 0
        var idle = 0
        snapshots.forEach { item ->
            when (item.state) {
                HookHealthState.ACTIVE -> active++
                HookHealthState.PENDING -> pending++
                HookHealthState.PARTIAL -> partial++
                HookHealthState.FAILED -> failed++
                HookHealthState.IDLE -> idle++
            }
        }
        return HookHealthSummary(
            total = snapshots.size,
            active = active,
            pending = pending,
            partial = partial,
            failed = failed,
            idle = idle,
        )
    }

    fun classify(
        attempted: Int,
        installed: Int,
        failed: Int,
        hits: Long,
        runtimeErrors: Int,
        markedInstalled: Boolean,
    ): HookHealthState = when {
        failed > 0 && installed == 0 -> HookHealthState.FAILED
        attempted > 0 && installed == 0 -> HookHealthState.FAILED
        installed > 0 && (failed > 0 || runtimeErrors > 0) -> HookHealthState.PARTIAL
        installed > 0 && hits > 0L -> HookHealthState.ACTIVE
        installed > 0 || markedInstalled -> HookHealthState.PENDING
        else -> HookHealthState.IDLE
    }

    fun formatReport(
        snapshots: List<HookHealthSnapshot>,
        issuesOnly: Boolean = false,
        header: String? = null,
        symbolReport: String? = null,
    ): String {
        val visible = if (issuesOnly) snapshots.filter { it.state.isIssue } else snapshots
        val summary = summarize(snapshots)
        return buildString {
            if (!header.isNullOrBlank()) {
                append(header.trim()).append("\n\n")
            }
            append(
                "Total=${summary.total}, Active=${summary.active}, Pending=${summary.pending}, " +
                    "Partial=${summary.partial}, Failed=${summary.failed}, Idle=${summary.idle}",
            ).append("\n\n")
            if (visible.isEmpty()) {
                append(if (issuesOnly) "No hook issues recorded." else "No runtime hook stats in this process.")
            } else {
                visible.forEach { item ->
                    val icon = when (item.state) {
                        HookHealthState.ACTIVE -> "✓"
                        HookHealthState.PENDING -> "○"
                        HookHealthState.PARTIAL -> "◐"
                        HookHealthState.FAILED -> "✗"
                        HookHealthState.IDLE -> "−"
                    }
                    append(icon).append(' ').append(item.tag)
                        .append(" [").append(item.state.name).append("]")
                        .append(" install=").append(item.installed).append('/').append(item.attempted)
                        .append(" hits=").append(item.hits)
                    if (item.failed > 0) append(" fail=").append(item.failed)
                    if (item.runtimeErrors > 0) append(" err=").append(item.runtimeErrors)
                    append('\n')
                    item.errors.forEach { err ->
                        append("  ! ").append(err).append('\n')
                    }
                }
            }
            if (!symbolReport.isNullOrBlank()) {
                append("\n--- Symbol Scan ---\n")
                append(symbolReport.trim()).append('\n')
            }
        }.trimEnd()
    }
}
