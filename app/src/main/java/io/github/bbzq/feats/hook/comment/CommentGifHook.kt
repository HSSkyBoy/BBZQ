package io.github.bbzq.feats.hook.comment

import io.github.bbzq.ModuleSettings
import io.github.bbzq.feats.BaseRoamingHook
import io.github.bbzq.feats.RoamingEnv
import io.github.bbzq.feats.findClassOrNull
import io.github.bbzq.feats.hookBefore

/**
 * 評論區 GIF 解鎖：讓評論圖片的 GIF 縮圖直接播放，並移除圖片右上角的大會員專屬角標。
 *
 * 評論 UI 模型由宿主從 protobuf `Picture` 轉換而來，所有讀取都經過下列兩個 getter，
 * 直接改寫回傳值即可涵蓋列表、置頂、詳情與發送後回顯。
 */
class CommentGifHook(env: RoamingEnv) : BaseRoamingHook(env) {
    override fun startHook() {
        if (env.processName != env.packageName) return
        val picture = classLoader.findClassOrNull(REPLY_PICTURE) ?: run {
            log("startHook: CommentGif, Picture class not found")
            return
        }
        var installed = 0
        picture.declaredMethods.firstOrNull { it.name == "getPlayGifThumbnail" && it.parameterCount == 0 }?.let {
            env.hookBefore(it) { param ->
                if (ModuleSettings.isUnlockCommentGifEnabled(prefs)) param.result = true
            }
            installed++
        }
        picture.declaredMethods.firstOrNull { it.name == "getTopRightIcon" && it.parameterCount == 0 }?.let {
            env.hookBefore(it) { param ->
                if (ModuleSettings.isUnlockCommentGifEnabled(prefs)) param.result = ""
            }
            installed++
        }
        log("startHook: CommentGif, hooks=$installed")
    }

    private companion object {
        const val REPLY_PICTURE = "com.bapis.bilibili.main.community.reply.v1.Picture"
    }
}
