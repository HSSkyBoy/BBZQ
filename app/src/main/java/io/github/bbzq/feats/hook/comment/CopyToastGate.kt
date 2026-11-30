package io.github.bbzq.feats.hook.comment

import android.os.SystemClock
import android.widget.Toast
import io.github.bbzq.feats.RoamingEnv
import io.github.bbzq.feats.hookBefore
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 临时屏蔽宿主在复制瞬间弹出的提示。
 *
 * 只影响复制后很短的时间窗，用户之后主动触发的 toast 不受影响。
 */
internal object CopyToastGate {
    @Volatile
    private var suppressUntil = 0L

    /** 每次 arm 只吞掉一個 toast（宿主的「複製成功」），避免時間窗內其他提示一併消失。 */
    private val pending = AtomicBoolean(false)

    /** 自由复制窗口里的“已复制”提示需要放行。 */
    private val allowOnce = ThreadLocal<Boolean>()

    private val installed = AtomicBoolean(false)

    fun arm(durationMs: Long = 1000L) {
        suppressUntil = SystemClock.elapsedRealtime() + durationMs
        pending.set(true)
    }

    fun allowNextToast() {
        allowOnce.set(true)
    }

    fun install(env: RoamingEnv) {
        if (!installed.compareAndSet(false, true)) return

        val show = runCatching { Toast::class.java.getMethod("show") }.getOrNull()
        if (show == null) {
            env.log("FreeCopy toast gate unavailable: Toast.show not found")
            return
        }

        env.hookBefore(show) { event ->
            if (allowOnce.get() == true) {
                allowOnce.remove()
                return@hookBefore
            }
            if (SystemClock.elapsedRealtime() < suppressUntil && pending.compareAndSet(true, false)) {
                event.result = null
            }
        }
    }
}
