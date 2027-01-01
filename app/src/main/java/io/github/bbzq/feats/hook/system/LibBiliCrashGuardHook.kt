package io.github.bbzq.feats.hook.system

import io.github.bbzq.feats.BaseRoamingHook
import io.github.bbzq.feats.RoamingEnv
import io.github.bbzq.feats.findClassOrNull
import io.github.bbzq.feats.hookBefore
import java.lang.reflect.Modifier
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Prevents `libbili.so`'s security-defend thread started by `LibBili.d(long, Rt)` from launching.
 * That thread probes sockets with `select()`, and once Bilibili exceeds 1024 open fds,
 * `FD_SET` overflows its stack `fd_set` buffer and aborts the process.
 */
class LibBiliCrashGuardHook(env: RoamingEnv) : BaseRoamingHook(env) {
    private val blockedLogged = AtomicBoolean(false)

    override fun startHook() {
        if (isInstalled) return
        val libBiliClass = classLoader.findClassOrNull(LIB_BILI_CLASS) ?: return
        val rtClass = classLoader.findClassOrNull(RT_INTERFACE) ?: return
        val startDefendMethod = libBiliClass.declaredMethods.firstOrNull { method ->
            Modifier.isStatic(method.modifiers) &&
                method.name == START_DEFEND_METHOD &&
                method.returnType == Void.TYPE &&
                method.parameterTypes.contentEquals(arrayOf(java.lang.Long.TYPE, rtClass))
        } ?: run {
            log("LibBiliCrashGuard: $LIB_BILI_CLASS.$START_DEFEND_METHOD(long, Rt) not found, hook skipped")
            return
        }

        val installed = env.hookBefore(startDefendMethod) { param ->
            param.result = null
            if (blockedLogged.compareAndSet(false, true)) {
                log("LibBiliCrashGuard: blocked $LIB_BILI_CLASS.$START_DEFEND_METHOD startup")
            }
        }
        if (installed) {
            isInstalled = true
            log("LibBiliCrashGuard: installed on $LIB_BILI_CLASS.$START_DEFEND_METHOD")
        }
    }

    private companion object {
        const val LIB_BILI_CLASS = "com.bilibili.nativelibrary.LibBili"
        const val RT_INTERFACE = "com.bilibili.nativelibrary.Rt"
        const val START_DEFEND_METHOD = "d"
    }
}
