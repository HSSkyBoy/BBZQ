package io.github.bbzq.feats.hook.system

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import io.github.bbzq.ModuleSettings
import io.github.bbzq.feats.BaseRoamingHook
import io.github.bbzq.feats.RoamingEnv
import io.github.bbzq.feats.hookAfter
import io.github.bbzq.feats.hookBefore

class FullNumberFormatHook(env: RoamingEnv) : BaseRoamingHook(env) {
    override fun startHook() {
        if (env.processName != env.packageName) return
        if (!ModuleSettings.isFullNumberFormatEnabled(prefs)) return

        val methods = env.symbols?.fullNumberFormat?.restore(classLoader)?.formatterMethods.orEmpty()
        methods.forEach { method ->
            val exactFormatter = method.declaringClass.name.let {
                it.contains("NumberFormat") || it.startsWith("kntr.base.localization")
            }
            if (exactFormatter) env.hookBefore(method) { param ->
                if (!ModuleSettings.isFullNumberFormatEnabled(prefs)) return@hookBefore

                val rawNumber = when (val value = param.args.firstOrNull()) {
                    is Long -> value
                    is Int -> value.toLong()
                    else -> return@hookBefore
                }

                if (rawNumber >= 0) {
                    param.result = rawNumber.toString()
                }
            }
            env.hookAfter(method) { param ->
                if (!ModuleSettings.isFullNumberFormatEnabled(prefs)) return@hookAfter
                val result = param.result as? String ?: return@hookAfter
                val rawNumber = (param.args.firstOrNull() as? Number)?.toLong() ?: return@hookAfter
                val expanded = expandCompact(result, rawNumber)
                if (expanded != result) param.result = expanded
            }
        }

        hookMineCounts()
        hookSpaceCounts()
        log("startHook: FullNumberFormat, formatterMethods=${methods.size}")
    }

    /**
     * Newer clients write the compact values directly when the Mine page binds its account data,
     * bypassing the legacy NumberFormat utility.  Restore the raw values after the page resumes.
     */
    private fun hookMineCounts() {
        val onResume = env.symbols?.mineProfile?.restore(classLoader)?.onResume ?: return
        env.hookAfter(onResume) { param ->
            if (!ModuleSettings.isFullNumberFormatEnabled(prefs)) return@hookAfter
            val fragment = param.thisObject ?: return@hookAfter
            val root = fragment.rootView() ?: return@hookAfter
            root.post { applyMineCounts(fragment, root) }
        }
    }

    /** The author-space header still receives BiliMemberCard directly on current clients. */
    private fun hookSpaceCounts() {
        val matchedClasses = SPACE_HEADER_FRAGMENT_CLASSES.asSequence()
            .mapNotNull(::loadClassOrNull)
            .toList()
        if (matchedClasses.isEmpty()) {
            log("FullNumberFormatHook: no legacy SpaceHeaderFragment class found on host (space counts skipped)")
            return
        }
        matchedClasses.asSequence()
            .flatMap { type -> type.declaredMethods.asSequence() }
            .filter { method ->
                method.returnType == Void.TYPE &&
                    method.parameterTypes.any { it.name.endsWith(".BiliMemberCard") }
            }
            .distinctBy { it.toGenericString() }
            .forEach { method ->
                method.isAccessible = true
                env.hookAfter(method) { param ->
                    if (!ModuleSettings.isFullNumberFormatEnabled(prefs)) return@hookAfter
                    val card = param.args.firstOrNull { it?.javaClass?.name?.endsWith(".BiliMemberCard") == true }
                        ?: return@hookAfter
                    val fragment = param.thisObject ?: return@hookAfter
                    val root = fragment.rootView() ?: return@hookAfter
                    root.post { applySpaceCounts(root, card) }
                }
            }
    }

    private fun applyMineCounts(fragment: Any, root: View) {
        if (!ModuleSettings.isFullNumberFormatEnabled(prefs)) return
        val account = fragment.javaClass.methods.firstOrNull { method ->
            method.parameterCount == 0 && method.returnType.name.endsWith(".AccountMine")
        }?.runCatching { invoke(fragment) }?.getOrNull() ?: return
        root.setCountText("following_count", account.readLong("dynamic"))
        root.setCountText("attention_count", account.readLong("following"))
        root.setCountText("fans_count", account.readLong("follower"))
    }

    private fun applySpaceCounts(root: View, card: Any) {
        if (!ModuleSettings.isFullNumberFormatEnabled(prefs)) return
        root.setCountText("fans", card.readLong("mFollowers", "followers"))
        root.setCountText("attentions", card.readLong("mFollowings", "followings"))
        val likes = card.readField("likes")?.readLong("likeNum", "mLikeNum")
        root.setCountText("likes", likes)
    }

    // Only rewrites a "1.2万"-style token when it equals the compact form of the argument.
    private fun expandCompact(text: String, rawNumber: Long): String {
        if (rawNumber < COMPACT_MIN) return text
        return COMPACT_TOKEN.replace(text) { match ->
            val value = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: return@replace match.value
            val unit = if (match.groupValues[2] in YI_UNITS) 100_000_000.0 else 10_000.0
            val approx = value * unit
            if (approx >= rawNumber * 0.9 && approx <= rawNumber * 1.1) rawNumber.toString() else match.value
        }
    }

    private fun Any.rootView(): View? = javaClass.methods.firstOrNull {
        it.name == "getView" && it.parameterCount == 0 && View::class.java.isAssignableFrom(it.returnType)
    }?.runCatching { invoke(this@rootView) as? View }?.getOrNull()

    private fun View.setCountText(entryName: String, value: Long?) {
        value ?: return
        findTextView(entryName)?.text = value.toString()
    }

    private fun View.findTextView(entryName: String): TextView? {
        val id = resources.getIdentifier(entryName, "id", context.packageName)
        if (id != 0) findViewById<TextView>(id)?.let { return it }
        return findTextViewByEntryName(this, entryName)
    }

    private fun findTextViewByEntryName(view: View, entryName: String): TextView? {
        if (view is TextView && runCatching { view.resources.getResourceEntryName(view.id) }.getOrNull() == entryName) {
            return view
        }
        if (view !is ViewGroup) return null
        for (index in 0 until view.childCount) {
            findTextViewByEntryName(view.getChildAt(index), entryName)?.let { return it }
        }
        return null
    }

    private fun Any.readLong(vararg names: String): Long? = readField(*names)?.let { value ->
        (value as? Number)?.toLong() ?: value.toString().toLongOrNull()
    }

    private fun Any.readField(vararg names: String): Any? {
        var type: Class<*>? = javaClass
        while (type != null) {
            type.declaredFields.firstOrNull { it.name in names }?.let { field ->
                return runCatching {
                    field.isAccessible = true
                    field.get(this@readField)
                }.getOrNull()
            }
            type = type.superclass
        }
        return null
    }

    private fun loadClassOrNull(name: String): Class<*>? = runCatching {
        Class.forName(name, false, classLoader)
    }.getOrNull()

    private companion object {
        const val COMPACT_MIN = 10_000L
        val COMPACT_TOKEN = Regex("""(\d+(?:[.,]\d+)*)\s*([万亿萬億WwＷ])""")
        val YI_UNITS = setOf("亿", "億")
        val SPACE_HEADER_FRAGMENT_CLASSES = arrayOf(
            "com.bilibili.app.authorspace.ui.SpaceHeaderFragment2",
        )
    }
}
