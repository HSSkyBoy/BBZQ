package io.github.bbzq.feats.hook.live

import io.github.bbzq.ModuleSettings
import io.github.bbzq.feats.BaseRoamingHook
import io.github.bbzq.feats.RoamingEnv
import io.github.bbzq.feats.findClassOrNull
import io.github.bbzq.feats.hookBefore
import java.lang.reflect.Modifier

/**
 * 屏蔽直播間「用戶調研（QoE）」彈窗。
 *
 * LiveRoomUserResearchCardServiceImpl 唯一的無參 void 實例方法（9.21 為 nh、9.22 為 sh）
 * 會把房間資訊裡的 qoe 調研資料發送給卡片顯示；攔掉它即不再彈出。
 */
class LiveRoomQoePopupHook(env: RoamingEnv) : BaseRoamingHook(env) {
    override fun startHook() {
        if (env.processName != env.packageName) return
        val service = classLoader.findClassOrNull(USER_RESEARCH_CARD_SERVICE) ?: run {
            log("startHook: LiveRoomQoePopup, service class not found")
            return
        }
        val emit = service.declaredMethods.singleOrNull {
            !Modifier.isStatic(it.modifiers) && it.parameterCount == 0 && it.returnType == Void.TYPE
        } ?: run {
            log("startHook: LiveRoomQoePopup, emit method not unique")
            return
        }
        env.hookBefore(emit) { param ->
            if (ModuleSettings.isBlockLiveRoomQoePopupEnabled(prefs)) param.result = null
        }
        log("startHook: LiveRoomQoePopup, hooked ${service.simpleName}.${emit.name}")
    }

    private companion object {
        const val USER_RESEARCH_CARD_SERVICE =
            "com.bilibili.bililive.room.biz.userresearch.LiveRoomUserResearchCardServiceImpl"
    }
}
