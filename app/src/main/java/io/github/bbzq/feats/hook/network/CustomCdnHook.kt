package io.github.bbzq.feats.hook.network

import io.github.bbzq.feats.BaseRoamingHook
import io.github.bbzq.feats.RoamingEnv
import io.github.bbzq.feats.hookAfter
import io.github.bbzq.feats.hookBefore
import java.lang.reflect.Proxy

/**
 * Rewrites UPos URLs at the protobuf boundary, before they reach the player or downloader.
 */
class CustomCdnHook(env: RoamingEnv) : BaseRoamingHook(env) {
    override fun startHook() {
        val methods = env.symbols?.tryFreeQuality?.restore(classLoader)?.playViewMethods.orEmpty()
        var installed = 0
        methods.forEach { method ->
            runCatching {
                val continuationIndex = method.parameterTypes.indexOfLast { it.name == CONTINUATION }
                if (continuationIndex >= 0) {
                    // KMP Moss（9.20+ KPlayerMoss.playViewUnite）是 suspend 函式：回應經 Continuation 送回，
                    // 方法本身通常只回傳 COROUTINE_SUSPENDED，必須在 resumeWith 時改寫。
                    env.hookBefore(method) { param ->
                        val original = param.args.getOrNull(continuationIndex) ?: return@hookBefore
                        param.args[continuationIndex] = wrapContinuation(original)
                    }
                }
                env.hookAfter(method) { param ->
                    val result = param.result ?: return@hookAfter
                    if (result.javaClass.name == COROUTINE_SINGLETONS) return@hookAfter
                    rewrite(result)
                }
                installed++
            }.onFailure { log("CustomCdn: failed to hook ${method.declaringClass.name}.${method.name}", it) }
        }
        if (installed == 0) {
            log("CustomCdn: no compatible PlayView method found")
        } else {
            log("CustomCdn: hooked $installed response method(s)")
        }
    }

    private fun rewrite(response: Any?) {
        val isCellular = NetworkTypeDetector.isCellular(env.hostContext)
        CustomCdnProcessor.rewriteResponse(response, prefs, isCellular, ::log)
    }

    private fun wrapContinuation(original: Any): Any {
        val type = original.javaClass.interfaces.firstOrNull { it.name == CONTINUATION }
            ?: generateSequence(original.javaClass as Class<*>?) { it.superclass }
                .flatMap { it.interfaces.asSequence() }
                .firstOrNull { it.name == CONTINUATION }
            ?: return original
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
            when (method.name) {
                "resumeWith" -> {
                    val outcome = args?.getOrNull(0)
                    if (outcome != null && outcome.javaClass.name != RESULT_FAILURE) {
                        runCatching { rewrite(outcome) }.onFailure { log("CustomCdn: continuation rewrite failed", it) }
                    }
                    method.invoke(original, *(args ?: emptyArray()))
                }
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.getOrNull(0)
                "toString" -> "CustomCdnContinuation($original)"
                else -> method.invoke(original, *(args ?: emptyArray()))
            }
        }
    }

    private companion object {
        const val CONTINUATION = "kotlin.coroutines.Continuation"
        const val COROUTINE_SINGLETONS = "kotlin.coroutines.intrinsics.CoroutineSingletons"
        const val RESULT_FAILURE = "kotlin.Result\$Failure"
    }
}
