package io.github.bbzq.feats

import android.content.Context
import io.github.bbzq.prefs.AccessKeyRepository
import java.lang.reflect.Modifier

internal object HostAccountResolver {
    sealed class Resolution {
        data class Ready(val snapshot: Snapshot) : Resolution()
        data class NotReady(val reason: String) : Resolution()
    }

    fun resolve(
        context: Context,
        classLoader: ClassLoader,
        log: ((String) -> Unit)? = null,
    ): Snapshot =
        (resolveDetailed(context, classLoader, log) as? Resolution.Ready)?.snapshot ?: Snapshot.LOGGED_OUT

    fun resolveDetailed(
        context: Context,
        classLoader: ClassLoader,
        log: ((String) -> Unit)? = null,
    ): Resolution {
        return runCatching {
            val accountClass = ACCOUNT_CLASS_NAMES.firstNotNullOfOrNull(classLoader::findClassOrNull)
                ?: run {
                    log?.invoke("HostAccountResolver: BiliAccounts class missing")
                    return@runCatching Resolution.NotReady("BiliAccounts class missing")
                }
            val getMethod = accountClass.allMethods().firstOrNull { method ->
                Modifier.isStatic(method.modifiers) &&
                    method.returnType == accountClass && method.parameterCount == 1 &&
                    Context::class.java.isAssignableFrom(method.parameterTypes[0])
            } ?: run {
                log?.invoke("HostAccountResolver: BiliAccounts.get(Context) missing")
                return@runCatching Resolution.NotReady("BiliAccounts.get missing")
            }
            val account = runCatching { getMethod.invoke(null, context) }.onFailure { err ->
                log?.invoke("HostAccountResolver: BiliAccounts.get threw ${err.javaClass.simpleName}: ${err.message}")
            }.getOrNull() ?: return@runCatching Resolution.NotReady("BiliAccounts.get returned null")
            // Check AccountRuntime before invoking isLogin() so an uninitialized host runtime does
            // not masquerade as logged-out during Application.attach().
            if (!isAccountRuntimeReady(classLoader)) {
                log?.invoke("HostAccountResolver: AccountRuntime not initialized")
                return@runCatching Resolution.NotReady("AccountRuntime not initialized")
            }
            val loginMethods = accountClass.allMethods().filter { method ->
                method.parameterCount == 0 && method.returnType == Boolean::class.javaPrimitiveType &&
                    (method.name == "isLogin" || Modifier.isStatic(method.modifiers))
            }.toList()
            var succeededCalls = 0
            var threwAny = false
            val isLoginResult = loginMethods.any { method ->
                val result = runCatching {
                    method.invoke(if (Modifier.isStatic(method.modifiers)) null else account) == true
                }
                if (result.isSuccess) {
                    succeededCalls++
                    result.getOrDefault(false)
                } else {
                    threwAny = true
                    val err = result.exceptionOrNull()
                    log?.invoke("HostAccountResolver: ${method.name}() threw ${err?.javaClass?.simpleName}: ${err?.message}")
                    false
                }
            }

            val profile = resolveProfile(classLoader)
            val uid = resolveMid(accountClass, account, profile)
            val loggedIn = isLoginResult || (uid != null && uid > 0L)
            if (!isLoginResult && loggedIn) {
                log?.invoke("HostAccountResolver: isLogin=false fallback triggered via mid=$uid")
            }
            if (!loggedIn) {
                if (succeededCalls == 0 || threwAny) {
                    log?.invoke("HostAccountResolver: isLogin unavailable (succeeded=$succeededCalls, threw=$threwAny)")
                    return@runCatching Resolution.NotReady("isLogin unavailable (succeeded=$succeededCalls,threw=$threwAny)")
                }
                log?.invoke("HostAccountResolver: loggedOut (isLogin=false, mid=${uid ?: 0L}, profile=${profile != null})")
                return@runCatching Resolution.Ready(Snapshot.LOGGED_OUT)
            }

            val accessKey = resolveAccessKey(accountClass, account)
            val level = resolveLevel(profile)
            Resolution.Ready(
                Snapshot(
                    loggedIn = true,
                    uid = uid?.toString().orEmpty(),
                    userName = profile?.callMethod("getUserName")?.toString().orEmpty(),
                    accessKey = accessKey,
                    level = level,
                ),
            )
        }.getOrElse { error ->
            log?.invoke("HostAccountResolver: unexpected error ${error.javaClass.simpleName}: ${error.message}")
            Resolution.NotReady("resolve error: ${error.javaClass.simpleName}")
        }
    }

    private fun resolveMid(accountClass: Class<*>, account: Any, profile: Any?): Long? =
        accountClass.allMethods().asSequence()
            .filter { method ->
                method.parameterCount == 0 && method.returnType == Long::class.javaPrimitiveType &&
                    (method.name == "mid" || method.name == "loadAccessTokenMid" || Modifier.isStatic(method.modifiers))
            }
            .mapNotNull { method ->
                runCatching {
                    method.invoke(if (Modifier.isStatic(method.modifiers)) null else account) as? Long
                }.getOrNull()
            }
            .firstOrNull { it > 0L }
            ?: (profile?.callMethod("getMid") as? Long)?.takeIf { it > 0L }

    private fun isAccountRuntimeReady(classLoader: ClassLoader): Boolean {
        val runtimeClass = ACCOUNT_RUNTIME_CLASS_NAMES.firstNotNullOfOrNull(classLoader::findClassOrNull)
            ?: return true
        val accountField = runtimeClass.declaredFields.firstOrNull { field ->
            Modifier.isStatic(field.modifiers) &&
                (field.type.simpleName == "IAccount" || field.name == "d")
        }?.takeIf { it.type.simpleName == "IAccount" } ?: return true
        accountField.isAccessible = true
        return runCatching { accountField.get(null) != null }.getOrDefault(false)
    }

    private fun resolveAccessKey(accountClass: Class<*>, account: Any): String {
        return runCatching {
            accountClass.allMethods().asSequence()
                .filter { method ->
                    method.parameterCount == 0 && method.returnType == String::class.java &&
                        (method.name == "getAccessKey" || method.name == "loadAccessTokenString" ||
                            method.name.contains("accessKey", ignoreCase = true))
                }
                .mapNotNull { method ->
                    runCatching {
                        method.invoke(if (Modifier.isStatic(method.modifiers)) null else account) as? String
                    }.getOrNull()
                }
                .firstOrNull { AccessKeyRepository.looksLikeAccessKey(it) }
                .orEmpty()
        }.getOrDefault("")
    }

    private fun resolveProfile(classLoader: ClassLoader): Any? = runCatching {
        val managerClass = ACCOUNT_INFO_CLASS_NAMES.firstNotNullOfOrNull(classLoader::findClassOrNull)
            ?: return@runCatching null
        val manager = managerClass.allMethods().firstOrNull { method ->
            Modifier.isStatic(method.modifiers) && method.name == "get" && method.parameterCount == 0
        }?.invoke(null) ?: return@runCatching null
        manager.callMethod("getAccountInfoFromCache")
    }.getOrNull()

    private fun resolveLevel(profile: Any?): Int {
        if (profile == null) return 0
        val _ = runCatching {
            val methodLevel = profile.callMethod("getLevel")
            if (methodLevel is Number) return methodLevel.toInt()
        }
        for (fieldName in arrayOf("level", "mLevel")) {
            val fieldLevel = runCatching { profile.getObjectField(fieldName) }.getOrNull()
            if (fieldLevel is Number) return fieldLevel.toInt()
        }
        return 0
    }

    data class Snapshot(
        val loggedIn: Boolean,
        val uid: String,
        val userName: String,
        val accessKey: String = "",
        val level: Int = 0,
    ) {
        companion object {
            val LOGGED_OUT = Snapshot(false, "", "", "")
        }
    }

    private val ACCOUNT_CLASS_NAMES = arrayOf(
        "com.bilibili.lib.accounts.BiliAccounts",
        "com.bilibili.app.accounts.BiliAccounts",
    )

    private val ACCOUNT_RUNTIME_CLASS_NAMES = arrayOf(
        "com.bilibili.lib.accounts.AccountRuntime",
        "com.bilibili.app.accounts.AccountRuntime",
    )

    private val ACCOUNT_INFO_CLASS_NAMES = arrayOf(
        "com.bilibili.lib.accountinfo.BiliAccountInfo",
        "com.bilibili.app.accountinfo.BiliAccountInfo",
    )
}
