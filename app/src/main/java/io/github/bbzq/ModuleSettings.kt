package io.github.bbzq

import android.content.Context
import android.content.SharedPreferences
import io.github.bbzq.feats.ResolverRegion
import io.github.bbzq.feats.ResolverServers

object ModuleSettings {
    const val PREFS_NAME = "bbzq_settings"
    const val KEY_MINI_PROGRAM_ENABLED = "mini_program"
    const val KEY_PURIFY_SHARE_ENABLED = "purify_share"
    const val KEY_SKIP_REWARD_AD_ENABLED = "skip_reward_ad"
    const val KEY_BLOCK_TEENAGERS_MODE_DIALOG_ENABLED = "block_teenagers_mode_dialog"
    const val KEY_BLOCK_UPDATE_ENABLED = "block_update_enabled"
    const val KEY_RISK_CONTROL_SPOOF_ENABLED = "risk_control_spoof_enabled"
    const val KEY_BLOCK_P2P_ENABLED = "block_p2p_enabled"
    const val KEY_SKIP_SPLASH_AD_ENABLED = "skip_splash_ad_enabled"
    const val KEY_SPLASH_AUTO_NIGHT_ENABLED = "splash_auto_night_enabled"
    const val KEY_SKIP_VIDEO_AD_ENABLED = "skip_video_ad_enabled"
    const val KEY_SKIP_VIDEO_AD_AUTO_LIKE_ENABLED = "skip_video_ad_auto_like_enabled"
    const val KEY_SPONSOR_BLOCK_REPORT_VIEWS = "sponsor_block_report_views"
    /** 空降助手私人 ID：只存在模組設定，刻意不納入設定匯出。 */
    const val KEY_SPONSOR_BLOCK_PRIVATE_USER_ID = "sponsor_block_private_user_id"
    const val KEY_SPONSOR_BLOCK_SERVER_SOURCE_URL = "sponsor_block_server_source_url"
    const val KEY_SPONSOR_BLOCK_PRIMARY_SERVER = "sponsor_block_primary_server"
    /** 從 nkbe.top 或使用者匯入快取的伺服器目錄 JSON，不納入設定匯出。 */
    const val KEY_SPONSOR_BLOCK_SERVER_CATALOG = "sponsor_block_server_catalog"
    const val KEY_SPONSOR_BLOCK_SERVER_CATALOG_UPDATED_AT = "sponsor_block_server_catalog_updated_at"
    const val KEY_SKIP_VIDEO_AD_CATEGORIES = "skip_video_ad_categories"
    const val KEY_SKIP_VIDEO_AD_MODE_PREFIX = "skip_video_ad_mode_"
    const val KEY_SKIP_VIDEO_AD_SETTINGS_VISIBLE = "skip_video_ad_settings_visible"
    const val KEY_ACCESS_KEY_SETTINGS_VISIBLE = "access_key_settings_visible"
    const val KEY_TRY_FREE_QUALITY_SETTINGS_VISIBLE = "try_free_quality_settings_visible"
    const val KEY_BLOCK_VIDEO_DETAIL_BANNER_AD_ENABLED = "block_video_detail_banner_ad_enabled"
    const val KEY_PURIFY_VIDEO_MENTION_ENABLED = "purify_video_mention_enabled"
    const val KEY_BLOCK_CHRONOS_PROMOTION_ENABLED = "block_chronos_promotion_enabled"
    const val KEY_BLOCK_PGC_ACTIVITY_POPUP_ENABLED = "block_pgc_activity_popup_enabled"
    const val KEY_BLOCK_AI_DECLARED_VIDEO_ENABLED = "block_ai_declared_video_enabled"
    const val KEY_UNLOCK_VIDEO_FEATURES_ENABLED = "unlock_video_features_enabled"
    const val KEY_UNLOCK_VIDEO_FEATURES_UI_ENABLED = "unlock_video_features_ui_enabled"
    const val KEY_UNLOCK_HIGHEST_BITRATE_ENABLED = "unlock_highest_bitrate_enabled"
    const val KEY_AVOID_HDR_DOLBY_ENABLED = "avoid_hdr_dolby_enabled"
    const val KEY_HALF_SCREEN_QUALITY = "half_screen_quality"
    const val KEY_FULL_SCREEN_QUALITY = "full_screen_quality"
    const val KEY_VIDEO_DOWNLOAD_ENABLED = "video_download_enabled"
    const val KEY_AI_VIDEO_SUMMARY_ENABLED = "ai_video_summary_enabled"
    const val KEY_AUTO_LIKE_VIDEO_DETAIL_ENABLED = "auto_like_video_detail_enabled"
    const val KEY_SHARE_REDIRECT_TO_OVERFLOW_ENABLED = "playback_share_redirect_to_overflow_enabled"
    const val KEY_PLAYER_TRANSPARENT_STATUS_BAR_ENABLED = "player_transparent_status_bar_enabled"
    const val KEY_HIDE_PLAYER_PORTRAIT_CONTROL_ENABLED = "hide_player_portrait_control_enabled"
    const val KEY_PLAYER_TRIPLE_SPEED_ENABLED = "player_triple_speed_enabled"
    const val KEY_DISABLE_BACKGROUND_PLAY_ENABLED = "disable_background_play_enabled"
    const val KEY_ALLOW_MINI_PLAY_ENABLED = "allow_mini_play_enabled"
    const val KEY_PLAY_ARC_CONF_ENABLED = "play_arc_conf_enabled"
    const val KEY_SPLIT_SCREEN_FULLSCREEN_ENABLED = "split_screen_fullscreen_enabled"
    const val KEY_PLAYER_LONG_PRESS_SPEED_LOCK_ENABLED = "player_long_press_speed_lock_enabled"
    const val KEY_PLAYER_CUSTOM_LONG_PRESS_SPEED_ENABLED = "player_custom_long_press_speed_enabled"
    const val KEY_PLAYER_CUSTOM_LONG_PRESS_SPEED_VALUE = "player_custom_long_press_speed_value"
    const val KEY_PLAYER_DEFAULT_SPEED_ENABLED = "player_default_speed_enabled"
    const val KEY_PLAYER_DEFAULT_SPEED_VALUE = "player_default_speed_value"
    const val KEY_FAKE_WIFI_ENABLED = "fake_wifi_enabled"
    const val KEY_DISABLE_HALF_END_PAGE = "disable_half_end_page"
    const val KEY_DISABLE_ALL_END_PAGE = "disable_all_end_page"
    const val KEY_FIX_MEDIA_SESSION_CARD = "fix_media_session_card"
    const val KEY_CUSTOM_CDN_ENABLED = "custom_cdn_enabled"
    const val KEY_CUSTOM_CDN_HOST = "custom_cdn_host"
    const val KEY_CDN_WIFI_ENABLED = "cdn_wifi_enabled"
    const val KEY_CDN_WIFI_PRIORITY = "cdn_wifi_priority"
    const val KEY_CDN_CELLULAR_ENABLED = "cdn_cellular_enabled"
    const val KEY_CDN_CELLULAR_PRIORITY = "cdn_cellular_priority"
    const val KEY_CDN_AUDIO_INDEPENDENT = "cdn_audio_independent"
    const val KEY_CDN_SPEED_TEST_SIZE_MB = "cdn_speed_test_size_mb"
    const val KEY_CDN_SPEED_TEST_WARMUP_MB = "cdn_speed_test_warmup_mb"
    const val KEY_CDN_SPEED_TEST_COOLDOWN_SEC = "cdn_speed_test_cooldown_sec"
    const val KEY_CDN_SPEED_TEST_PARALLEL = "cdn_speed_test_parallel"
    const val MAX_CDN_PRIORITY_NODES = 5
    const val KEY_PURIFY_HOME_RECOMMEND_AD_ENABLED = "purify_home_recommend_ad_enabled"
    const val KEY_PURIFY_HOME_RECOMMEND_PICTURE_ENABLED = "purify_home_recommend_picture_enabled"
    const val KEY_PURIFY_HOME_RECOMMEND_GAME_PROMO_ENABLED = "purify_home_recommend_game_promo_enabled"
    const val KEY_HOME_RECOMMEND_TITLE_KEYWORDS = "home_recommend_title_keywords"
    const val KEY_HOME_RECOMMEND_PRELOAD_ENABLED = "home_recommend_preload_enabled"
    const val KEY_DYNAMIC_PREFERRED_VIDEO_TAB_ENABLED = "dynamic_preferred_video_tab_enabled"
    const val KEY_DYNAMIC_REMOVE_CITY_TAB_ENABLED = "dynamic_remove_city_tab_enabled"
    const val KEY_DYNAMIC_REMOVE_SCHOOL_TAB_ENABLED = "dynamic_remove_school_tab_enabled"
    const val KEY_DYNAMIC_FORCE_OLD_TAB_ENABLED = "dynamic_force_old_tab_enabled"
    const val KEY_DYNAMIC_KEYWORD_FILTER_ENABLED = "dynamic_keyword_filter_enabled"
    const val KEY_DYNAMIC_KEYWORDS = "dynamic_keywords"
    const val MAX_DYNAMIC_KEYWORDS = 64
    const val KEY_CUSTOM_HOME_RECOMMEND_FILTER_ENABLED = "custom_home_recommend_filter_enabled"
    const val KEY_HIDDEN_HOME_RECOMMEND_ITEMS = "hidden_home_recommend_items"
    const val KEY_CUSTOM_HOME_RECOMMEND_TAB_FILTER_ENABLED = "custom_home_recommend_tab_filter_enabled"
    const val KEY_HIDDEN_HOME_RECOMMEND_TABS = "hidden_home_recommend_tabs"
    const val KEY_KNOWN_HOME_RECOMMEND_TABS = "known_home_recommend_tabs"
    const val KEY_CUSTOM_VIDEO_DETAIL_RELATE_FILTER_ENABLED = "custom_video_detail_relate_filter_enabled"
    const val KEY_HIDDEN_VIDEO_DETAIL_RELATE_TYPES = "hidden_video_detail_relate_types"
    const val KEY_KNOWN_VIDEO_DETAIL_RELATE_TYPES = "known_video_detail_relate_types"
    const val KEY_VIDEO_DETAIL_RELATE_TITLE_KEYWORDS = "video_detail_relate_title_keywords"
    const val KEY_BLOCK_ALL_COMPONENT_POOLS_ENABLED = "block_all_component_pools_enabled"
    const val KEY_CUSTOM_COMPONENT_POOL_BLOCK_ENABLED = "custom_component_pool_block_enabled"
    const val KEY_BLOCKED_COMPONENT_POOLS = "blocked_component_pools"
    const val KEY_KNOWN_COMPONENT_POOLS = "known_component_pools"
    const val KEY_HIDE_ALL_HOME_COMPONENTS_ENABLED = "hide_all_home_components_enabled"
    const val KEY_CUSTOM_HOME_COMPONENT_HIDE_ENABLED = "custom_home_component_hide_enabled"
    const val KEY_HIDDEN_HOME_COMPONENTS = "hidden_home_components"
    const val KEY_KNOWN_HOME_COMPONENTS = "known_home_components"
    const val KEY_PURIFY_STORY_VIDEO_AD_ENABLED = "purify_story_video_ad_enabled"
    const val KEY_STORY_VIDEO_DEFAULT_LAUNCH_ENABLED = "story_video_default_launch_enabled"
    const val KEY_STORY_VIDEO_AS_DETAIL_ENABLED = "story_video_as_detail_enabled"
    const val KEY_STORY_VIDEO_IMMERSIVE_FULLSCREEN_ENABLED = "story_video_immersive_fullscreen_enabled"
    const val KEY_STORY_VIDEO_KEEP_DANMAKU_ON_COMMENT_ENABLED = "story_video_keep_danmaku_on_comment_enabled"
    const val KEY_STORY_VIDEO_COMPONENT_ALPHA = "story_video_component_alpha"
    const val KEY_PURIFY_STORY_VIDEO_AD_TAGS = "purify_story_video_ad_tags"
    const val KEY_PURIFY_STORY_VIDEO_AD_BLOCKED_COUNT = "purify_story_video_ad_blocked_count"
    const val KEY_CUSTOM_DOWNLOAD_THREAD_ENABLED = "custom_download_thread_enabled"
    const val KEY_CUSTOM_DOWNLOAD_CONCURRENCY = "custom_download_concurrency"
    const val KEY_SKIP_MINI_GAME_REWARD_AD_ENABLED = "skip_mini_game_reward_ad_enabled"
    const val KEY_BLOCK_LIVE_RESERVATION_ENABLED = "block_live_reservation_enabled"
    const val KEY_BLOCK_LIVE_ROOM_QOE_POPUP_ENABLED = "block_live_room_qoe_popup_enabled"
    const val KEY_REMOVE_LIVE_ROOM_BLUR_MASK_ENABLED = "remove_live_room_blur_mask_enabled"
    const val KEY_DISABLE_LIVE_ROOM_VERTICAL_SWIPE_ENABLED = "disable_live_room_vertical_swipe_enabled"
    const val KEY_DISABLE_LONG_PRESS_COPY_ENABLED = "disable_long_press_copy_enabled"
    const val KEY_ENHANCE_LONG_PRESS_COPY_ENABLED = "enhance_long_press_copy_enabled"
    const val KEY_CUSTOM_BOTTOM_BAR_ENABLED = "custom_bottom_bar_enabled"
    const val KEY_APP_LANGUAGE = "app_language"
    const val LANGUAGE_AUTO = "auto"
    const val LANGUAGE_ZH_CN = "zh-CN"
    const val LANGUAGE_ZH_TW = "zh-TW"
    const val LANGUAGE_EN = "en"
    const val KEY_CUSTOM_THEME_ENABLED = "custom_theme_enabled"
    const val KEY_CUSTOM_THEME_COLOR = "custom_theme_color"
    const val KEY_CUSTOM_THEME_MONET = "custom_theme_monet"
    const val KEY_CUSTOM_SKIN_ENABLED = "custom_skin_enabled"
    const val KEY_CUSTOM_SKIN_JSON = "custom_skin_json"
    const val KEY_CUSTOM_FONT_SCALE_ENABLED = "custom_font_scale_enabled"
    const val KEY_CUSTOM_FONT_SCALE_PERCENT = "custom_font_scale_percent"
    const val KEY_DIALOG_BLUR_BACKGROUND_ENABLED = "dialog_blur_background_enabled"
    const val DEFAULT_CUSTOM_FONT_SCALE_PERCENT = 100
    const val MIN_CUSTOM_FONT_SCALE_PERCENT = 70
    const val MAX_CUSTOM_FONT_SCALE_PERCENT = 150
    const val KEY_BLOCK_ACTIVITY_META_STICKER_ENABLED = "block_activity_meta_sticker_enabled"
    const val DEFAULT_CUSTOM_THEME_COLOR = 0xFFFB7299.toInt()
    const val KEY_HIDDEN_BOTTOM_BAR_ITEMS = "hidden_bottom_bar_items"
    const val KEY_KNOWN_BOTTOM_BAR_ITEMS = "known_bottom_bar_items"
    const val KEY_HIDE_HOME_TOP_BAR_PROMOTION_ENABLED = "hide_home_top_bar_promotion_enabled"
    const val KEY_HIDE_HOME_SEARCH_DEFAULT_WORD_ENABLED = "hide_home_search_default_word_enabled"
    const val KEY_SEARCH_HOT_CLEAN_ENABLED = "search_hot_clean_enabled"
    const val KEY_SEARCH_SUGGEST_CLEAN_ENABLED = "search_suggest_clean_enabled"
    const val KEY_SEARCH_RESULT_AD_BLOCK_ENABLED = "search_result_ad_block_enabled"
    const val KEY_SEA_BANGUMI_UNLOCK_ENABLED = "sea_bangumi_unlock_enabled"
    const val KEY_SEA_UNLOCK_SEARCH_ENABLED = "sea_unlock_search_enabled"
    const val KEY_SEA_UNLOCK_PLAY_ENABLED = "sea_unlock_play_enabled"
    const val KEY_SEA_UNLOCK_DETAIL_ENABLED = "sea_unlock_detail_enabled"
    const val KEY_SEA_UNLOCK_SUBTITLE_ENABLED = "sea_unlock_subtitle_enabled"
    const val KEY_SEA_RESOLVER_MODE = "sea_resolver_mode"
    const val KEY_SEA_RESOLVER_SEND_ACCESS_KEY = "sea_resolver_send_access_key"
    const val KEY_SEA_RESOLVER_SERVER = "sea_resolver_server"
    const val KEY_RESOLVER_SERVER_HK = "resolver_server_hk"
    const val KEY_RESOLVER_SERVER_TW = "resolver_server_tw"
    const val KEY_RESOLVER_SERVER_CN = "resolver_server_cn"
    const val KEY_RESOLVER_DEFAULT_REGION = "resolver_default_region"
    const val KEY_RESOLVER_CDN_HK = "resolver_cdn_hk"
    const val KEY_RESOLVER_CDN_TW = "resolver_cdn_tw"
    const val KEY_RESOLVER_CDN_SEA = "resolver_cdn_sea"
    const val KEY_RESOLVER_CDN_CN = "resolver_cdn_cn"
    const val KEY_SEA_UNLOCK_RELAX_PLAY_LIMITS = "sea_unlock_relax_play_limits"
    const val KEY_RESOLVER_CDN_AUTO = "resolver_cdn_auto"
    const val KEY_FULL_NUMBER_FORMAT_ENABLED = "full_number_format_enabled"
    const val KEY_SPACE_FIX_ENABLED = "space_fix_enabled"
    const val KEY_LAST_ACCESS_KEY = "last_access_key"
    const val KEY_HOST_ACCOUNT_UID = "host_account_uid"
    const val KEY_HOST_ACCOUNT_NAME = "host_account_name"
    const val KEY_HIDE_DESKTOP_ICON = "hide_desktop_icon"
    const val KEY_ACCEPT_PRERELEASE_UPDATE = "accept_prerelease_update"
    const val KEY_COMMENT_DISABLE = "vid_comment_disable"
    const val KEY_COMMENT_NO_QUICK_REPLY = "vid_comment_no_quick_reply"
    const val KEY_COMMENT_NO_VOTE = "vid_comment_no_vote"
    const val KEY_COMMENT_NO_FOLLOW = "vid_comment_no_follow"
    const val KEY_COMMENT_NO_SEARCH = "vid_comment_no_search"
    const val KEY_COMMENT_NO_EMPTY_PAGE = "vid_comment_no_empty_page"
    const val KEY_COMMENT_NO_QOE = "vid_comment_no_qoe"
    const val KEY_COMMENT_NO_OPERATION = "vid_comment_no_operation"
    const val KEY_UNLOCK_COMMENT_GIF_ENABLED = "unlock_comment_gif_enabled"
    const val KEY_COMMENT_NO_HOTSPOT = "vid_comment_no_hotspot"
    const val KEY_COMMENT_KEYWORD_FILTER_ENABLED = "vid_comment_keyword_filter_enabled"
    const val KEY_COMMENT_KEYWORDS = "vid_comment_keywords"
    const val KEY_COMMENT_AUTHOR_FILTER_ENABLED = "vid_comment_author_filter_enabled"
    const val KEY_COMMENT_AUTHOR_RULES = "vid_comment_author_rules"
    const val KEY_COMMENT_BOT_ENABLED = "vid_comment_bot_enabled"
    const val KEY_COMMENT_CALL_BOT_ENABLED = "vid_comment_call_bot_enabled"
    const val KEY_COMMENT_AI_NOTICE_ENABLED = "vid_comment_ai_notice_enabled"
    const val KEY_COMMENT_MIN_LEVEL_ENABLED = "vid_comment_min_level_enabled"
    const val KEY_COMMENT_MIN_LEVEL = "vid_comment_min_level"
    const val MAX_COMMENT_KEYWORDS = 64
    const val DEFAULT_COMMENT_MIN_LEVEL = 3
    const val KEY_MINE_REMOVE_VIP = "mine_remove_vip"
    const val KEY_MINE_KEEP_VIP_SPACE = "mine_keep_vip_space"
    const val KEY_AUTO_CLAIM_VIP_EXP_ENABLED = "auto_claim_vip_exp_enabled"
    const val KEY_CUSTOM_MINE_COMPONENT_HIDE_ENABLED = "custom_mine_component_hide_enabled"
    const val KEY_HIDDEN_MINE_COMPONENTS = "hidden_mine_components"
    const val KEY_KNOWN_MINE_COMPONENTS = "known_mine_components"
    const val KEY_MINE_COMPONENT_WHITELIST_MODE = "mine_component_whitelist_mode"
    const val KEY_ALLOWED_MINE_COMPONENTS = "allowed_mine_components"
    const val MAX_HOME_RECOMMEND_TITLE_KEYWORDS = 64

    const val HOME_RECOMMEND_FILTER_AD = "ad"
    const val HOME_RECOMMEND_FILTER_PICTURE = "picture"
    const val HOME_RECOMMEND_FILTER_GAME_PROMO = "game_promo"
    const val HOME_RECOMMEND_FILTER_LIVE = "live"
    const val HOME_RECOMMEND_FILTER_KETANG = "ketang"
    const val HOME_RECOMMEND_FILTER_BANGUMI = "bangumi"
    const val HOME_RECOMMEND_FILTER_VERTICAL_AV = "vertical_av"
    const val HOME_RECOMMEND_FILTER_LARGE_COVER = "large_cover"

    val homeRecommendFilterKeys = listOf(
        HOME_RECOMMEND_FILTER_AD,
        HOME_RECOMMEND_FILTER_PICTURE,
        HOME_RECOMMEND_FILTER_GAME_PROMO,
        HOME_RECOMMEND_FILTER_LIVE,
        HOME_RECOMMEND_FILTER_KETANG,
        HOME_RECOMMEND_FILTER_BANGUMI,
        HOME_RECOMMEND_FILTER_VERTICAL_AV,
        HOME_RECOMMEND_FILTER_LARGE_COVER,
    )

    const val KEY_RUNTIME_HOST_PACKAGE = "runtime_host_package"
    const val KEY_RUNTIME_HOST_VERSION_NAME = "runtime_host_version_name"
    const val KEY_RUNTIME_HOST_VERSION_CODE = "runtime_host_version_code"
    const val KEY_RUNTIME_HOST_SOURCE_KIND = "runtime_host_source_kind"
    const val KEY_RUNTIME_XPOSED_API_VERSION = "runtime_xposed_api_version"
    const val KEY_RUNTIME_XPOSED_FRAMEWORK_NAME = "runtime_xposed_framework_name"
    const val KEY_RUNTIME_XPOSED_FRAMEWORK_VERSION = "runtime_xposed_framework_version"
    const val KEY_RUNTIME_XPOSED_FRAMEWORK_VERSION_CODE = "runtime_xposed_framework_version_code"
    const val KEY_RUNTIME_XPOSED_FRAMEWORK_PROPERTIES = "runtime_xposed_framework_properties"
    const val KEY_RUNTIME_KIND = "runtime_kind"
    const val KEY_RUNTIME_PATCH_MODE = "runtime_patch_mode"
    const val KEY_RUNTIME_PROCESS_NAME = "runtime_process_name"
    const val KEY_RUNTIME_LAST_UPDATE_TIME = "runtime_last_update_time"
    const val KEY_ROOT_GATE_VERIFIED = "root_gate_verified"
    const val KEY_SYMBOL_SCAN_STATUS_SUMMARY = "symbol_scan_status_summary"
    const val KEY_SYMBOL_SCAN_STATUS_REPORT = "symbol_scan_status_report"
    const val KEY_SYMBOL_SCAN_STATUS_UPDATED_AT = "symbol_scan_status_updated_at"
    const val KEY_SYMBOL_SCAN_REFRESH_REQUEST_ID = "symbol_scan_refresh_request_id"
    const val KEY_SYMBOL_SCAN_REFRESH_HANDLED_ID = "symbol_scan_refresh_handled_id"

    val defaultStoryVideoAdTags = setOf("ad")
    val defaultSkipVideoAdModes = mapOf(
        "sponsor" to SkipVideoAdMode.AUTO_SKIP,
        "selfpromo" to SkipVideoAdMode.MANUAL_SKIP,
        "interaction" to SkipVideoAdMode.MANUAL_SKIP,
        "intro" to SkipVideoAdMode.MANUAL_SKIP,
        "outro" to SkipVideoAdMode.MANUAL_SKIP,
        "preview" to SkipVideoAdMode.MANUAL_SKIP,
        "music_offtopic" to SkipVideoAdMode.SHOW_IN_BAR,
        "poi_highlight" to SkipVideoAdMode.MANUAL_SKIP,
        "filler" to SkipVideoAdMode.SHOW_IN_BAR,
        "exclusive_access" to SkipVideoAdMode.SHOW_IN_BAR,
        "aigc" to SkipVideoAdMode.SHOW_IN_BAR,
    )

    val storyVideoAdTags = listOf(
        StoryVideoAdTag("ad", "广告"),
        StoryVideoAdTag("live", "直播"),
    )
    private val storyVideoAdTagKeys = storyVideoAdTags.mapTo(linkedSetOf()) { it.key }

    val skipVideoAdCategories = listOf(
        SponsorBlockCategory("sponsor", "赞助 / 恰饭", "付费推广、推荐和直接广告。", 0xFF00D400.toInt(), 0xFF007800.toInt(), actions = listOf("skip", "mute", "full"), minimumSkipDurationSec = 1.0),
        SponsorBlockCategory("selfpromo", "无偿 / 自我推广", "UP 主引流、关注提醒、推广其他内容。", 0xFFFFFF00.toInt(), 0xFFBFBF35.toInt(), actions = listOf("skip", "mute", "full")),
        SponsorBlockCategory("interaction", "三连 / 互动提醒", "点赞、投币、评论等互动号召。", 0xFFCC00FF.toInt(), 0xFF6C0087.toInt(), actions = listOf("skip", "mute")),
        SponsorBlockCategory("intro", "片头", "与正文关系不大的固定开场。", 0xFF00FFFF.toInt(), 0xFF008080.toInt(), actions = listOf("skip", "mute")),
        SponsorBlockCategory("outro", "片尾", "结束卡、鸣谢和结尾引导。", 0xFF0202ED.toInt(), 0xFF000070.toInt(), actions = listOf("skip", "mute")),
        SponsorBlockCategory("preview", "预览 / 回顾", "下集预告、前情提要和重复回顾。", 0xFF008FD6.toInt(), 0xFF005799.toInt(), actions = listOf("skip", "mute")),
        SponsorBlockCategory("music_offtopic", "离题音乐", "与内容无关的纯音乐或演奏片段。", 0xFFFF9900.toInt(), 0xFFA6634A.toInt(), actions = listOf("skip")),
        SponsorBlockCategory("poi_highlight", "精彩片段 / 高光", "值得直接空降或重点标记的内容。", 0xFFFF1684.toInt(), 0xFF9B044C.toInt(), actions = listOf("poi")),
        SponsorBlockCategory("filler", "填充内容", "与主线关系较弱的灌水片段。", 0xFF7300FF.toInt(), 0xFF2E0066.toInt(), actions = listOf("skip", "mute")),
        SponsorBlockCategory("padding", "填充 / 前黑后黑", "视频开头或结尾的黑屏、静止画面等无内容部分。", 0xFF7F7F7F.toInt(), 0xFF4D4D4D.toInt(), actions = listOf("skip")),
        SponsorBlockCategory("jumpscare", "惊吓片段", "突然的巨响、跳吓画面等容易引起不适的片段。服务端标记为静音，BBZQ 直接跳过。", 0xFFD32F2F.toInt(), 0xFF7F1D1D.toInt(), actions = listOf("mute")),
        SponsorBlockCategory("exclusive_access", "独家访问 / 抢先体验", "用于整段视频标签，例如仅限会员或抢先看的内容。", 0xFF008A5C.toInt(), 0xFF00543A.toInt(), actions = listOf("full")),
        SponsorBlockCategory("aigc", "AIGC / AI 生成内容", "用于整段视频标签，标记 AI 配音、AI 文案、AI 画面或全 AI 生成内容。", 0xFF00A8E8.toInt(), 0xFF006D99.toInt(), actions = listOf("full")),
    )

    @Volatile
    private var skipVideoAdCache: SkipVideoAdCache? = null
    @Volatile
    private var knownBottomBarItemsCache: Set<String>? = null
    @Volatile
    private var knownHomeRecommendTabsCache: Set<String>? = null
    @Volatile
    private var knownHomeComponentsCache: Set<String>? = null
    @Volatile
    private var knownMineComponentsCache: Set<String>? = null
    @Volatile
    private var knownVideoDetailRelateTypesCache: Set<String>? = null
    @Volatile
    private var knownComponentPoolsCache: Set<String>? = null

    enum class ExportableValueType {
        BOOLEAN,
        INT,
        STRING,
        STRING_SET,
    }

    data class ExportableConfigSpec(
        val key: String,
        val type: ExportableValueType,
        val read: (SharedPreferences) -> Any?,
    )

    val exportableSwitchSpecs = listOf(
        ExportableConfigSpec(KEY_MINI_PROGRAM_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_MINI_PROGRAM_ENABLED, false) },
        ExportableConfigSpec(KEY_PURIFY_SHARE_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_PURIFY_SHARE_ENABLED, false) },
        ExportableConfigSpec(KEY_SKIP_REWARD_AD_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SKIP_REWARD_AD_ENABLED, false) },
        ExportableConfigSpec(KEY_BLOCK_TEENAGERS_MODE_DIALOG_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_BLOCK_TEENAGERS_MODE_DIALOG_ENABLED, false) },
        ExportableConfigSpec(KEY_BLOCK_UPDATE_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_BLOCK_UPDATE_ENABLED, false) },
        ExportableConfigSpec(KEY_RISK_CONTROL_SPOOF_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_RISK_CONTROL_SPOOF_ENABLED, false) },
        ExportableConfigSpec(KEY_BLOCK_P2P_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_BLOCK_P2P_ENABLED, false) },
        ExportableConfigSpec(KEY_SKIP_SPLASH_AD_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SKIP_SPLASH_AD_ENABLED, true) },
        ExportableConfigSpec(KEY_SPLASH_AUTO_NIGHT_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SPLASH_AUTO_NIGHT_ENABLED, false) },
        ExportableConfigSpec(KEY_SKIP_VIDEO_AD_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SKIP_VIDEO_AD_ENABLED, false) },
        ExportableConfigSpec(KEY_SKIP_VIDEO_AD_AUTO_LIKE_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SKIP_VIDEO_AD_AUTO_LIKE_ENABLED, false) },
        ExportableConfigSpec(KEY_SPONSOR_BLOCK_REPORT_VIEWS, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SPONSOR_BLOCK_REPORT_VIEWS, true) },
        ExportableConfigSpec(KEY_SKIP_VIDEO_AD_SETTINGS_VISIBLE, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SKIP_VIDEO_AD_SETTINGS_VISIBLE, false) },
        ExportableConfigSpec(KEY_ACCESS_KEY_SETTINGS_VISIBLE, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_ACCESS_KEY_SETTINGS_VISIBLE, false) },
        ExportableConfigSpec(KEY_TRY_FREE_QUALITY_SETTINGS_VISIBLE, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_TRY_FREE_QUALITY_SETTINGS_VISIBLE, false) },
        ExportableConfigSpec(KEY_BLOCK_VIDEO_DETAIL_BANNER_AD_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_BLOCK_VIDEO_DETAIL_BANNER_AD_ENABLED, false) },
        ExportableConfigSpec(KEY_PURIFY_VIDEO_MENTION_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_PURIFY_VIDEO_MENTION_ENABLED, false) },
        ExportableConfigSpec(KEY_BLOCK_CHRONOS_PROMOTION_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_BLOCK_CHRONOS_PROMOTION_ENABLED, false) },
        ExportableConfigSpec(KEY_BLOCK_PGC_ACTIVITY_POPUP_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_BLOCK_PGC_ACTIVITY_POPUP_ENABLED, false) },
        ExportableConfigSpec(KEY_BLOCK_AI_DECLARED_VIDEO_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_BLOCK_AI_DECLARED_VIDEO_ENABLED, false) },
        ExportableConfigSpec(KEY_UNLOCK_VIDEO_FEATURES_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_UNLOCK_VIDEO_FEATURES_ENABLED, false) },
        ExportableConfigSpec(KEY_UNLOCK_VIDEO_FEATURES_UI_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_UNLOCK_VIDEO_FEATURES_UI_ENABLED, true)
        },
        ExportableConfigSpec(KEY_UNLOCK_HIGHEST_BITRATE_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_UNLOCK_HIGHEST_BITRATE_ENABLED, false)
        },
        ExportableConfigSpec(KEY_AUTO_LIKE_VIDEO_DETAIL_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_AUTO_LIKE_VIDEO_DETAIL_ENABLED, false) },
        ExportableConfigSpec(KEY_SHARE_REDIRECT_TO_OVERFLOW_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SHARE_REDIRECT_TO_OVERFLOW_ENABLED, false) },
        ExportableConfigSpec(KEY_PLAYER_TRANSPARENT_STATUS_BAR_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_PLAYER_TRANSPARENT_STATUS_BAR_ENABLED, false)
        },
        ExportableConfigSpec(KEY_HIDE_PLAYER_PORTRAIT_CONTROL_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_HIDE_PLAYER_PORTRAIT_CONTROL_ENABLED, false)
        },
        ExportableConfigSpec(KEY_AVOID_HDR_DOLBY_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_AVOID_HDR_DOLBY_ENABLED, false)
        },
        ExportableConfigSpec(KEY_FAKE_WIFI_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_FAKE_WIFI_ENABLED, true)
        },
        ExportableConfigSpec(KEY_HALF_SCREEN_QUALITY, ExportableValueType.INT) {
            getHalfScreenQuality(it)
        },
        ExportableConfigSpec(KEY_FULL_SCREEN_QUALITY, ExportableValueType.INT) {
            getFullScreenQuality(it)
        },
        ExportableConfigSpec(KEY_VIDEO_DOWNLOAD_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_VIDEO_DOWNLOAD_ENABLED, false)
        },
        ExportableConfigSpec(KEY_AI_VIDEO_SUMMARY_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_AI_VIDEO_SUMMARY_ENABLED, false)
        },
        ExportableConfigSpec(KEY_SPLIT_SCREEN_FULLSCREEN_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_SPLIT_SCREEN_FULLSCREEN_ENABLED, false)
        },
        ExportableConfigSpec(KEY_DISABLE_BACKGROUND_PLAY_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_DISABLE_BACKGROUND_PLAY_ENABLED, false)
        },
        ExportableConfigSpec(KEY_ALLOW_MINI_PLAY_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_ALLOW_MINI_PLAY_ENABLED, false)
        },
        ExportableConfigSpec(KEY_PLAY_ARC_CONF_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_PLAY_ARC_CONF_ENABLED, false)
        },
        ExportableConfigSpec(KEY_PLAYER_TRIPLE_SPEED_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_PLAYER_TRIPLE_SPEED_ENABLED, false)
        },
        ExportableConfigSpec(KEY_PLAYER_CUSTOM_LONG_PRESS_SPEED_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_PLAYER_CUSTOM_LONG_PRESS_SPEED_ENABLED, false)
        },
        ExportableConfigSpec(KEY_PLAYER_DEFAULT_SPEED_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_PLAYER_DEFAULT_SPEED_ENABLED, false)
        },
        ExportableConfigSpec(KEY_CUSTOM_CDN_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CUSTOM_CDN_ENABLED, false) },
        ExportableConfigSpec(KEY_CDN_WIFI_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CDN_WIFI_ENABLED, false) },
        ExportableConfigSpec(KEY_CDN_CELLULAR_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CDN_CELLULAR_ENABLED, false) },
        ExportableConfigSpec(KEY_CDN_AUDIO_INDEPENDENT, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CDN_AUDIO_INDEPENDENT, false) },
        ExportableConfigSpec(KEY_CDN_SPEED_TEST_PARALLEL, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CDN_SPEED_TEST_PARALLEL, true) },
        ExportableConfigSpec(KEY_PURIFY_HOME_RECOMMEND_AD_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_PURIFY_HOME_RECOMMEND_AD_ENABLED, false) },
        ExportableConfigSpec(KEY_PURIFY_HOME_RECOMMEND_PICTURE_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_PURIFY_HOME_RECOMMEND_PICTURE_ENABLED, false) },
        ExportableConfigSpec(KEY_PURIFY_HOME_RECOMMEND_GAME_PROMO_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_PURIFY_HOME_RECOMMEND_GAME_PROMO_ENABLED, false) },
        ExportableConfigSpec(KEY_HOME_RECOMMEND_PRELOAD_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_HOME_RECOMMEND_PRELOAD_ENABLED, false) },
        ExportableConfigSpec(KEY_DYNAMIC_PREFERRED_VIDEO_TAB_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_DYNAMIC_PREFERRED_VIDEO_TAB_ENABLED, false)
        },
        ExportableConfigSpec(KEY_DYNAMIC_REMOVE_CITY_TAB_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_DYNAMIC_REMOVE_CITY_TAB_ENABLED, false)
        },
        ExportableConfigSpec(KEY_DYNAMIC_REMOVE_SCHOOL_TAB_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_DYNAMIC_REMOVE_SCHOOL_TAB_ENABLED, false)
        },
        ExportableConfigSpec(KEY_DYNAMIC_FORCE_OLD_TAB_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_DYNAMIC_FORCE_OLD_TAB_ENABLED, false)
        },
        ExportableConfigSpec(KEY_DYNAMIC_KEYWORD_FILTER_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_DYNAMIC_KEYWORD_FILTER_ENABLED, false)
        },
        ExportableConfigSpec(KEY_CUSTOM_HOME_RECOMMEND_FILTER_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CUSTOM_HOME_RECOMMEND_FILTER_ENABLED, false) },
        ExportableConfigSpec(KEY_CUSTOM_HOME_RECOMMEND_TAB_FILTER_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CUSTOM_HOME_RECOMMEND_TAB_FILTER_ENABLED, false) },
        ExportableConfigSpec(KEY_CUSTOM_VIDEO_DETAIL_RELATE_FILTER_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CUSTOM_VIDEO_DETAIL_RELATE_FILTER_ENABLED, false) },
        ExportableConfigSpec(KEY_BLOCK_ALL_COMPONENT_POOLS_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_BLOCK_ALL_COMPONENT_POOLS_ENABLED, false) },
        ExportableConfigSpec(KEY_CUSTOM_COMPONENT_POOL_BLOCK_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CUSTOM_COMPONENT_POOL_BLOCK_ENABLED, false) },
        ExportableConfigSpec(KEY_HIDE_ALL_HOME_COMPONENTS_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_HIDE_ALL_HOME_COMPONENTS_ENABLED, false) },
        ExportableConfigSpec(KEY_CUSTOM_HOME_COMPONENT_HIDE_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CUSTOM_HOME_COMPONENT_HIDE_ENABLED, false) },
        ExportableConfigSpec(KEY_PURIFY_STORY_VIDEO_AD_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_PURIFY_STORY_VIDEO_AD_ENABLED, false) },
        ExportableConfigSpec(KEY_STORY_VIDEO_DEFAULT_LAUNCH_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_STORY_VIDEO_DEFAULT_LAUNCH_ENABLED, false)
        },
        ExportableConfigSpec(KEY_STORY_VIDEO_AS_DETAIL_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_STORY_VIDEO_AS_DETAIL_ENABLED, false)
        },
        ExportableConfigSpec(KEY_STORY_VIDEO_IMMERSIVE_FULLSCREEN_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_STORY_VIDEO_IMMERSIVE_FULLSCREEN_ENABLED, false)
        },
        ExportableConfigSpec(KEY_STORY_VIDEO_KEEP_DANMAKU_ON_COMMENT_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_STORY_VIDEO_KEEP_DANMAKU_ON_COMMENT_ENABLED, false)
        },
        ExportableConfigSpec(KEY_CUSTOM_DOWNLOAD_THREAD_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CUSTOM_DOWNLOAD_THREAD_ENABLED, false) },
        ExportableConfigSpec(KEY_SKIP_MINI_GAME_REWARD_AD_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SKIP_MINI_GAME_REWARD_AD_ENABLED, false) },
        ExportableConfigSpec(KEY_BLOCK_LIVE_RESERVATION_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_BLOCK_LIVE_RESERVATION_ENABLED, false) },
        ExportableConfigSpec(KEY_BLOCK_LIVE_ROOM_QOE_POPUP_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_BLOCK_LIVE_ROOM_QOE_POPUP_ENABLED, false) },
        ExportableConfigSpec(KEY_REMOVE_LIVE_ROOM_BLUR_MASK_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_REMOVE_LIVE_ROOM_BLUR_MASK_ENABLED, false) },
        ExportableConfigSpec(KEY_DISABLE_LIVE_ROOM_VERTICAL_SWIPE_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_DISABLE_LIVE_ROOM_VERTICAL_SWIPE_ENABLED, false) },
        ExportableConfigSpec(KEY_DISABLE_LONG_PRESS_COPY_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_DISABLE_LONG_PRESS_COPY_ENABLED, false) },
        ExportableConfigSpec(KEY_ENHANCE_LONG_PRESS_COPY_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_ENHANCE_LONG_PRESS_COPY_ENABLED, false) },
        ExportableConfigSpec(KEY_CUSTOM_BOTTOM_BAR_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CUSTOM_BOTTOM_BAR_ENABLED, false) },
        ExportableConfigSpec(KEY_CUSTOM_THEME_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CUSTOM_THEME_ENABLED, false) },
        ExportableConfigSpec(KEY_CUSTOM_THEME_MONET, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CUSTOM_THEME_MONET, false) },
        ExportableConfigSpec(KEY_CUSTOM_SKIN_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CUSTOM_SKIN_ENABLED, false) },
        ExportableConfigSpec(KEY_CUSTOM_FONT_SCALE_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_CUSTOM_FONT_SCALE_ENABLED, false) },
        ExportableConfigSpec(KEY_DIALOG_BLUR_BACKGROUND_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_DIALOG_BLUR_BACKGROUND_ENABLED, false) },
        ExportableConfigSpec(KEY_BLOCK_ACTIVITY_META_STICKER_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_BLOCK_ACTIVITY_META_STICKER_ENABLED, false) },
        ExportableConfigSpec(KEY_HIDE_HOME_TOP_BAR_PROMOTION_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_HIDE_HOME_TOP_BAR_PROMOTION_ENABLED, false) },
        ExportableConfigSpec(KEY_HIDE_HOME_SEARCH_DEFAULT_WORD_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_HIDE_HOME_SEARCH_DEFAULT_WORD_ENABLED, false) },
        ExportableConfigSpec(KEY_SEARCH_HOT_CLEAN_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SEARCH_HOT_CLEAN_ENABLED, false) },
        ExportableConfigSpec(KEY_SEARCH_SUGGEST_CLEAN_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SEARCH_SUGGEST_CLEAN_ENABLED, false) },
        ExportableConfigSpec(KEY_SEARCH_RESULT_AD_BLOCK_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SEARCH_RESULT_AD_BLOCK_ENABLED, false) },
        ExportableConfigSpec(KEY_SEA_BANGUMI_UNLOCK_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SEA_BANGUMI_UNLOCK_ENABLED, false) },
        ExportableConfigSpec(KEY_SEA_UNLOCK_SEARCH_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SEA_UNLOCK_SEARCH_ENABLED, true) },
        ExportableConfigSpec(KEY_SEA_UNLOCK_PLAY_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SEA_UNLOCK_PLAY_ENABLED, true) },
        ExportableConfigSpec(KEY_SEA_UNLOCK_DETAIL_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SEA_UNLOCK_DETAIL_ENABLED, true) },
        ExportableConfigSpec(KEY_SEA_UNLOCK_SUBTITLE_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SEA_UNLOCK_SUBTITLE_ENABLED, true) },
        ExportableConfigSpec(KEY_SEA_UNLOCK_RELAX_PLAY_LIMITS, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SEA_UNLOCK_RELAX_PLAY_LIMITS, true) },
        ExportableConfigSpec(KEY_RESOLVER_CDN_AUTO, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_RESOLVER_CDN_AUTO, false) },
        ExportableConfigSpec(KEY_SEA_RESOLVER_SEND_ACCESS_KEY, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SEA_RESOLVER_SEND_ACCESS_KEY, false) },
        ExportableConfigSpec(KEY_FULL_NUMBER_FORMAT_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_FULL_NUMBER_FORMAT_ENABLED, false) },
        ExportableConfigSpec(KEY_SPACE_FIX_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_SPACE_FIX_ENABLED, true) },
        ExportableConfigSpec(KEY_HIDE_DESKTOP_ICON, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_HIDE_DESKTOP_ICON, false) },
        ExportableConfigSpec(KEY_ACCEPT_PRERELEASE_UPDATE, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_ACCEPT_PRERELEASE_UPDATE, false) },
        ExportableConfigSpec(KEY_COMMENT_DISABLE, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_COMMENT_DISABLE, false) },
        ExportableConfigSpec(KEY_COMMENT_NO_QUICK_REPLY, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_COMMENT_NO_QUICK_REPLY, false) },
        ExportableConfigSpec(KEY_COMMENT_NO_VOTE, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_COMMENT_NO_VOTE, false) },
        ExportableConfigSpec(KEY_COMMENT_NO_FOLLOW, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_COMMENT_NO_FOLLOW, false) },
        ExportableConfigSpec(KEY_COMMENT_NO_SEARCH, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_COMMENT_NO_SEARCH, false) },
        ExportableConfigSpec(KEY_COMMENT_NO_EMPTY_PAGE, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_COMMENT_NO_EMPTY_PAGE, false) },
        ExportableConfigSpec(KEY_COMMENT_NO_QOE, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_COMMENT_NO_QOE, false) },
        ExportableConfigSpec(KEY_COMMENT_NO_OPERATION, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_COMMENT_NO_OPERATION, false) },
        ExportableConfigSpec(KEY_UNLOCK_COMMENT_GIF_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_UNLOCK_COMMENT_GIF_ENABLED, false) },
        ExportableConfigSpec(KEY_COMMENT_NO_HOTSPOT, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_COMMENT_NO_HOTSPOT, false) },
        ExportableConfigSpec(KEY_COMMENT_KEYWORD_FILTER_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_COMMENT_KEYWORD_FILTER_ENABLED, false) },
        ExportableConfigSpec(KEY_COMMENT_AUTHOR_FILTER_ENABLED, ExportableValueType.BOOLEAN) { isCommentAuthorFilterEnabled(it) },
        ExportableConfigSpec(KEY_COMMENT_BOT_ENABLED, ExportableValueType.BOOLEAN) { isCommentBotEnabled(it) },
        ExportableConfigSpec(KEY_COMMENT_CALL_BOT_ENABLED, ExportableValueType.BOOLEAN) { isCommentCallBotEnabled(it) },
        ExportableConfigSpec(KEY_COMMENT_AI_NOTICE_ENABLED, ExportableValueType.BOOLEAN) { isCommentAiNoticeEnabled(it) },
        ExportableConfigSpec(KEY_COMMENT_MIN_LEVEL_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_COMMENT_MIN_LEVEL_ENABLED, false) },
        ExportableConfigSpec(KEY_MINE_REMOVE_VIP, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_MINE_REMOVE_VIP, false) },
        ExportableConfigSpec(KEY_MINE_KEEP_VIP_SPACE, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_MINE_KEEP_VIP_SPACE, false) },
        ExportableConfigSpec(KEY_AUTO_CLAIM_VIP_EXP_ENABLED, ExportableValueType.BOOLEAN) { it.getBoolean(KEY_AUTO_CLAIM_VIP_EXP_ENABLED, false) },
        ExportableConfigSpec(KEY_CUSTOM_MINE_COMPONENT_HIDE_ENABLED, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_CUSTOM_MINE_COMPONENT_HIDE_ENABLED, false)
        },
        ExportableConfigSpec(KEY_MINE_COMPONENT_WHITELIST_MODE, ExportableValueType.BOOLEAN) {
            it.getBoolean(KEY_MINE_COMPONENT_WHITELIST_MODE, false)
        },
    )

    val exportableManualSpecs = buildList<ExportableConfigSpec> {
        add(ExportableConfigSpec(KEY_HOME_RECOMMEND_TITLE_KEYWORDS, ExportableValueType.STRING) { it.getString(KEY_HOME_RECOMMEND_TITLE_KEYWORDS, "").orEmpty() })
        add(ExportableConfigSpec(KEY_DYNAMIC_KEYWORDS, ExportableValueType.STRING) { it.getString(KEY_DYNAMIC_KEYWORDS, "").orEmpty() })
        add(ExportableConfigSpec(KEY_COMMENT_KEYWORDS, ExportableValueType.STRING) { it.getString(KEY_COMMENT_KEYWORDS, "").orEmpty() })
        add(ExportableConfigSpec(KEY_COMMENT_AUTHOR_RULES, ExportableValueType.STRING) { getCommentAuthorRulesText(it) })
        add(ExportableConfigSpec(KEY_COMMENT_MIN_LEVEL, ExportableValueType.INT) { getCommentMinLevel(it) })
        add(ExportableConfigSpec(KEY_CUSTOM_DOWNLOAD_CONCURRENCY, ExportableValueType.INT) { prefs ->
            prefs.getInt(KEY_CUSTOM_DOWNLOAD_CONCURRENCY, 1).coerceIn(1, 12)
        })
        add(ExportableConfigSpec(KEY_PLAYER_CUSTOM_LONG_PRESS_SPEED_VALUE, ExportableValueType.INT) { prefs ->
            getPlayerCustomLongPressSpeedTenths(prefs)
        })
        add(ExportableConfigSpec(KEY_PLAYER_DEFAULT_SPEED_VALUE, ExportableValueType.INT) { prefs ->
            getPlayerDefaultSpeedTenths(prefs)
        })
        add(ExportableConfigSpec(KEY_PURIFY_STORY_VIDEO_AD_TAGS, ExportableValueType.STRING_SET) {
            it.getStringSet(KEY_PURIFY_STORY_VIDEO_AD_TAGS, defaultStoryVideoAdTags)?.toSet() ?: defaultStoryVideoAdTags
        })
        add(ExportableConfigSpec(KEY_STORY_VIDEO_COMPONENT_ALPHA, ExportableValueType.INT) { prefs ->
            getStoryVideoComponentAlphaPercent(prefs)
        })
        add(ExportableConfigSpec(KEY_CUSTOM_THEME_COLOR, ExportableValueType.INT) { prefs ->
            getCustomThemeColor(prefs)
        })
        add(ExportableConfigSpec(KEY_CUSTOM_FONT_SCALE_PERCENT, ExportableValueType.INT) { prefs ->
            getCustomFontScalePercent(prefs)
        })
        add(ExportableConfigSpec(KEY_CUSTOM_SKIN_JSON, ExportableValueType.STRING) { prefs ->
            getCustomSkinJson(prefs)
        })
        add(ExportableConfigSpec(KEY_APP_LANGUAGE, ExportableValueType.STRING) { prefs ->
            getAppLanguage(prefs)
        })
        add(ExportableConfigSpec(KEY_CUSTOM_CDN_HOST, ExportableValueType.STRING) { prefs ->
            getCustomCdnHost(prefs)
        })
        ResolverRegion.values().forEach { region ->
            add(ExportableConfigSpec(region.prefKey, ExportableValueType.STRING) { prefs ->
                normalizeResolverBaseUrl(prefs.getString(region.prefKey, null))
            })
            add(ExportableConfigSpec(region.cdnKey, ExportableValueType.STRING) { prefs ->
                getResolverCdnHost(prefs, region)
            })
        }
        add(ExportableConfigSpec(KEY_RESOLVER_DEFAULT_REGION, ExportableValueType.STRING) { prefs ->
            getResolverDefaultRegion(prefs)?.name
        })
        add(ExportableConfigSpec(KEY_SEA_RESOLVER_MODE, ExportableValueType.STRING) { prefs ->
            getSeaResolverMode(prefs)
        })
        add(ExportableConfigSpec(KEY_CDN_WIFI_PRIORITY, ExportableValueType.STRING) { prefs ->
            prefs.getString(KEY_CDN_WIFI_PRIORITY, null)
        })
        add(ExportableConfigSpec(KEY_CDN_CELLULAR_PRIORITY, ExportableValueType.STRING) { prefs ->
            prefs.getString(KEY_CDN_CELLULAR_PRIORITY, null)
        })
        add(ExportableConfigSpec(KEY_HIDDEN_HOME_RECOMMEND_ITEMS, ExportableValueType.STRING_SET) {
            it.getStringSet(KEY_HIDDEN_HOME_RECOMMEND_ITEMS, emptySet<String>())?.toSet() ?: emptySet<String>()
        })
        add(ExportableConfigSpec(KEY_HIDDEN_HOME_RECOMMEND_TABS, ExportableValueType.STRING_SET) {
            it.getStringSet(KEY_HIDDEN_HOME_RECOMMEND_TABS, emptySet<String>())?.toSet() ?: emptySet<String>()
        })
        add(ExportableConfigSpec(KEY_BLOCKED_COMPONENT_POOLS, ExportableValueType.STRING_SET) {
            it.getStringSet(KEY_BLOCKED_COMPONENT_POOLS, emptySet<String>())?.toSet() ?: emptySet<String>()
        })
        add(ExportableConfigSpec(KEY_HIDDEN_HOME_COMPONENTS, ExportableValueType.STRING_SET) {
            it.getStringSet(KEY_HIDDEN_HOME_COMPONENTS, emptySet<String>())?.toSet() ?: emptySet<String>()
        })
        add(ExportableConfigSpec(KEY_HIDDEN_MINE_COMPONENTS, ExportableValueType.STRING_SET) {
            it.getStringSet(KEY_HIDDEN_MINE_COMPONENTS, emptySet<String>())?.toSet() ?: emptySet<String>()
        })
        add(ExportableConfigSpec(KEY_ALLOWED_MINE_COMPONENTS, ExportableValueType.STRING_SET) {
            it.getStringSet(KEY_ALLOWED_MINE_COMPONENTS, emptySet<String>())?.toSet() ?: emptySet<String>()
        })
        add(ExportableConfigSpec(KEY_HIDDEN_BOTTOM_BAR_ITEMS, ExportableValueType.STRING_SET) {
            it.getStringSet(KEY_HIDDEN_BOTTOM_BAR_ITEMS, emptySet<String>())?.toSet() ?: emptySet<String>()
        })
        add(ExportableConfigSpec(KEY_HIDDEN_VIDEO_DETAIL_RELATE_TYPES, ExportableValueType.STRING_SET) {
            it.getStringSet(KEY_HIDDEN_VIDEO_DETAIL_RELATE_TYPES, emptySet<String>())?.toSet() ?: emptySet<String>()
        })
        add(ExportableConfigSpec(KEY_VIDEO_DETAIL_RELATE_TITLE_KEYWORDS, ExportableValueType.STRING) { prefs ->
            getVideoDetailRelateTitleKeywordsText(prefs)
        })
        add(ExportableConfigSpec(KEY_SPONSOR_BLOCK_SERVER_SOURCE_URL, ExportableValueType.STRING) { prefs ->
            getSponsorBlockServerSourceUrl(prefs)
        })
        add(ExportableConfigSpec(KEY_SPONSOR_BLOCK_PRIMARY_SERVER, ExportableValueType.STRING) { prefs ->
            getSponsorBlockPrimaryServer(prefs)
        })
        skipVideoAdCategories.forEach { category ->
            add(ExportableConfigSpec("$KEY_SKIP_VIDEO_AD_MODE_PREFIX${category.key}", ExportableValueType.INT) { prefs ->
                prefs.getInt(
                    "$KEY_SKIP_VIDEO_AD_MODE_PREFIX${category.key}",
                    defaultSkipVideoAdModes[category.key]?.value ?: SkipVideoAdMode.IGNORE.value,
                )
            })
        }
    }

    fun isSkipSplashAdEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SKIP_SPLASH_AD_ENABLED, true)

    fun isSplashAutoNightEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SPLASH_AUTO_NIGHT_ENABLED, false)

    fun isBlockTeenagersModeDialogEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_BLOCK_TEENAGERS_MODE_DIALOG_ENABLED, false)

    fun isBlockP2pEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_BLOCK_P2P_ENABLED, false)

    fun isBlockUpdateEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_BLOCK_UPDATE_ENABLED, false)

    fun isRiskControlSpoofEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_RISK_CONTROL_SPOOF_ENABLED, false)

    fun isUnlockVideoFeaturesEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_UNLOCK_VIDEO_FEATURES_ENABLED, false)

    fun isUnlockVideoFeaturesUiEnabled(prefs: SharedPreferences): Boolean =
        isUnlockVideoFeaturesEnabled(prefs) &&
            prefs.getBoolean(KEY_UNLOCK_VIDEO_FEATURES_UI_ENABLED, true)

    fun isUnlockHighestBitrateEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_UNLOCK_HIGHEST_BITRATE_ENABLED, false)

    fun isAvoidHdrDolbyEnabled(prefs: SharedPreferences): Boolean =
        isUnlockHighestBitrateEnabled(prefs) &&
            prefs.getBoolean(KEY_AVOID_HDR_DOLBY_ENABLED, false)

    fun isFakeWifiEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_FAKE_WIFI_ENABLED, true)

    data class QualityOption(val qn: Int, val label: String)

    val halfScreenQualityOptions = listOf(
        QualityOption(0, "默认"),
        QualityOption(1, "跟随全屏清晰度"),
        QualityOption(16, "360P 流畅"),
        QualityOption(32, "480P 清晰"),
        QualityOption(64, "720P 高清"),
        QualityOption(74, "720P60 高帧率"),
        QualityOption(80, "1080P 高清"),
        QualityOption(112, "1080P 高码率"),
        QualityOption(116, "1080P60 高帧率"),
        QualityOption(120, "4K 超清"),
        QualityOption(127, "8K 超高清"),
    )

    val fullScreenQualityOptions = listOf(
        QualityOption(0, "默认"),
        QualityOption(16, "360P 流畅"),
        QualityOption(32, "480P 清晰"),
        QualityOption(64, "720P 高清"),
        QualityOption(74, "720P60 高帧率"),
        QualityOption(80, "1080P 高清"),
        QualityOption(112, "1080P 高码率"),
        QualityOption(116, "1080P60 高帧率"),
        QualityOption(120, "4K 超清"),
        QualityOption(127, "8K 超高清"),
    )

    fun getHalfScreenQuality(prefs: SharedPreferences): Int {
        return prefs.getInt(KEY_HALF_SCREEN_QUALITY, 0)
    }

    fun getFullScreenQuality(prefs: SharedPreferences): Int {
        return prefs.getInt(KEY_FULL_SCREEN_QUALITY, 0)
    }

    fun isVideoDownloadEnabled(prefs: SharedPreferences): Boolean =
        isTryFreeQualitySettingsVisible(prefs) && prefs.getBoolean(KEY_VIDEO_DOWNLOAD_ENABLED, false)

    fun isAiVideoSummaryEnabled(prefs: SharedPreferences): Boolean =
        isVideoDownloadEnabled(prefs) && prefs.getBoolean(KEY_AI_VIDEO_SUMMARY_ENABLED, false)

    fun isPlayerTransparentStatusBarEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_PLAYER_TRANSPARENT_STATUS_BAR_ENABLED, false)

    fun isHidePlayerPortraitControlEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_HIDE_PLAYER_PORTRAIT_CONTROL_ENABLED, false)

    fun isSplitScreenFullscreenEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SPLIT_SCREEN_FULLSCREEN_ENABLED, false)

    fun isDisableBackgroundPlayEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_DISABLE_BACKGROUND_PLAY_ENABLED, false)

    fun isAllowMiniPlayEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_ALLOW_MINI_PLAY_ENABLED, false)

    fun isPlayArcConfEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_PLAY_ARC_CONF_ENABLED, false)

    fun isPlayerTripleSpeedEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_PLAYER_TRIPLE_SPEED_ENABLED, false)

    fun isPlayerLongPressSpeedLockEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_PLAYER_LONG_PRESS_SPEED_LOCK_ENABLED, false)

    const val MIN_CUSTOM_LONG_PRESS_SPEED_TENTHS = 10
    const val MAX_CUSTOM_LONG_PRESS_SPEED_TENTHS = 80
    const val DEFAULT_CUSTOM_LONG_PRESS_SPEED_TENTHS = 30

    fun isPlayerCustomLongPressSpeedEnabled(prefs: SharedPreferences): Boolean =
        isPlayerTripleSpeedEnabled(prefs) &&
            prefs.getBoolean(KEY_PLAYER_CUSTOM_LONG_PRESS_SPEED_ENABLED, false)

    fun getPlayerCustomLongPressSpeedTenths(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_PLAYER_CUSTOM_LONG_PRESS_SPEED_VALUE, DEFAULT_CUSTOM_LONG_PRESS_SPEED_TENTHS)
            .coerceIn(MIN_CUSTOM_LONG_PRESS_SPEED_TENTHS, MAX_CUSTOM_LONG_PRESS_SPEED_TENTHS)

    fun getPlayerCustomLongPressSpeedValue(prefs: SharedPreferences): Float =
        getPlayerCustomLongPressSpeedTenths(prefs) / 10f

    const val MIN_DEFAULT_PLAYBACK_SPEED_TENTHS = 5
    const val MAX_DEFAULT_PLAYBACK_SPEED_TENTHS = 40
    const val DEFAULT_PLAYBACK_SPEED_TENTHS = 10

    fun isPlayerDefaultSpeedEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_PLAYER_DEFAULT_SPEED_ENABLED, false)

    fun getPlayerDefaultSpeedTenths(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_PLAYER_DEFAULT_SPEED_VALUE, DEFAULT_PLAYBACK_SPEED_TENTHS)
            .coerceIn(MIN_DEFAULT_PLAYBACK_SPEED_TENTHS, MAX_DEFAULT_PLAYBACK_SPEED_TENTHS)

    fun getPlayerDefaultSpeedValue(prefs: SharedPreferences): Float =
        getPlayerDefaultSpeedTenths(prefs) / 10f

    fun isSkipVideoAdEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SKIP_VIDEO_AD_ENABLED, false)

    fun refreshSkipVideoAdCache(prefs: SharedPreferences): SkipVideoAdCache =
        SkipVideoAdCache(
            enabled = prefs.getBoolean(KEY_SKIP_VIDEO_AD_ENABLED, false),
            autoLikeEnabled = prefs.getBoolean(KEY_SKIP_VIDEO_AD_AUTO_LIKE_ENABLED, false),
            modes = buildMap {
                val legacyCategories = prefs.getStringSet(KEY_SKIP_VIDEO_AD_CATEGORIES, null)
                skipVideoAdCategories.forEach { category ->
                    put(category.key, resolveSkipVideoAdMode(prefs, category.key, legacyCategories))
                }
            },
        ).also { cache ->
            skipVideoAdCache = cache
        }

    fun getSkipVideoAdCache(prefs: SharedPreferences): SkipVideoAdCache =
        skipVideoAdCache ?: refreshSkipVideoAdCache(prefs)

    fun isSkipVideoAdEnabledCached(prefs: SharedPreferences): Boolean =
        getSkipVideoAdCache(prefs).enabled

    fun isSkipVideoAdAutoLikeEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SKIP_VIDEO_AD_AUTO_LIKE_ENABLED, false)

    fun isSponsorBlockReportViewsEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SPONSOR_BLOCK_REPORT_VIEWS, true)

    fun getSponsorBlockServerSourceUrl(prefs: SharedPreferences): String =
        io.github.bbzq.feats.SponsorBlockServerCatalog.isServerConfigUrl(
            prefs.getString(KEY_SPONSOR_BLOCK_SERVER_SOURCE_URL, null),
        ) ?: io.github.bbzq.feats.SponsorBlockServerCatalog.COMMUNITY_SERVER_CONFIG_URL

    fun getSponsorBlockPrimaryServer(prefs: SharedPreferences): String =
        io.github.bbzq.feats.SponsorBlockServerCatalog.normalizeServerAddress(
            prefs.getString(KEY_SPONSOR_BLOCK_PRIMARY_SERVER, null),
        ).orEmpty()

    fun getSponsorBlockServerCatalogJson(prefs: SharedPreferences): String =
        prefs.getString(KEY_SPONSOR_BLOCK_SERVER_CATALOG, null).orEmpty()

    fun getSponsorBlockServerCatalogUpdatedAt(prefs: SharedPreferences): Long =
        prefs.getLong(KEY_SPONSOR_BLOCK_SERVER_CATALOG_UPDATED_AT, 0L)

    /** 類別組鍵映射（如 `aigc_voiceover` / 舊名 `aicg_voiceover` -> `aigc`），對齊 `BilibiliSponsorBlock/plugin`。 */
    fun sponsorBlockCategoryRecordKey(category: String): String {
        val normalized = category.trim()
        if (normalized.startsWith("aigc_") || normalized == "aigc" ||
            normalized.startsWith("aicg_") || normalized == "aicg"
        ) {
            return "aigc"
        }
        return normalized
    }

    fun sponsorBlockCategoryFor(category: String): SponsorBlockCategory? {
        val direct = skipVideoAdCategories.firstOrNull { it.key == category }
        if (direct != null) return direct
        val recordKey = sponsorBlockCategoryRecordKey(category)
        return skipVideoAdCategories.firstOrNull { it.key == recordKey }
    }

    fun sponsorBlockCategoryLabel(context: Context?, category: String): String {
        val normalized = category.replaceFirst(Regex("^aicg(?=_|$)"), "aigc")
        val subSuffix = when (normalized) {
            "aigc_voiceover" -> "sb_cat_aigc_voiceover"
            "aigc_script" -> "sb_cat_aigc_script"
            "aigc_video" -> "sb_cat_aigc_video"
            "aigc_overall" -> "sb_cat_aigc_overall"
            else -> null
        }
        if (subSuffix != null && context != null) {
            runCatching {
                val id = context.resources.getIdentifier(subSuffix, "string", BuildConfig.APPLICATION_ID)
                if (id != 0) context.resources.getString(id) else null
            }.getOrNull()?.let { return it }
        }
        return sponsorBlockCategoryFor(normalized)?.localizedLabel(context) ?: normalized
    }

    /** 私人 ID 的檢查結果。 */
    enum class SponsorBlockUserIdCheck {
        /** 可用。 */
        OK,
        /** 低於 BBZQ 的最低長度（4），拒絕使用。 */
        TOO_SHORT,
        /** 含空白或控制字元，拒絕使用（雜湊後會與其他平台對不上）。 */
        INVALID_CHARACTERS,
        /** 低於服務端預設 minUserIDLength（30）：提交會被拒、投票會被靜默忽略，但查詢統計與改名仍可用。 */
        BELOW_SERVER_MINIMUM,
    }

    const val SPONSOR_BLOCK_MIN_USER_ID_LENGTH = 4
    const val SPONSOR_BLOCK_SERVER_MIN_USER_ID_LENGTH = 30
    private const val SPONSOR_BLOCK_GENERATED_USER_ID_LENGTH = 64
    private const val SPONSOR_BLOCK_USER_ID_CHARSET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"

    fun checkSponsorBlockUserId(id: String): SponsorBlockUserIdCheck = when {
        id.any { it.isWhitespace() || it.isISOControl() } -> SponsorBlockUserIdCheck.INVALID_CHARACTERS
        id.length < SPONSOR_BLOCK_MIN_USER_ID_LENGTH -> SponsorBlockUserIdCheck.TOO_SHORT
        id.length < SPONSOR_BLOCK_SERVER_MIN_USER_ID_LENGTH -> SponsorBlockUserIdCheck.BELOW_SERVER_MINIMUM
        else -> SponsorBlockUserIdCheck.OK
    }

    private fun isUsableSponsorBlockUserId(id: String?): Boolean =
        id != null && checkSponsorBlockUserId(id).let {
            it == SponsorBlockUserIdCheck.OK || it == SponsorBlockUserIdCheck.BELOW_SERVER_MINIMUM
        }

    /** 以官方擴充套件相同字元集（英數）產生 64 字元私人 ID。 */
    fun generateSponsorBlockUserId(): String {
        val random = java.security.SecureRandom()
        return buildString(SPONSOR_BLOCK_GENERATED_USER_ID_LENGTH) {
            repeat(SPONSOR_BLOCK_GENERATED_USER_ID_LENGTH) {
                append(SPONSOR_BLOCK_USER_ID_CHARSET[random.nextInt(SPONSOR_BLOCK_USER_ID_CHARSET.length)])
            }
        }
    }

    /** 模組設定中已保存的私人 ID；未設定或不可用時為 null。 */
    fun getSponsorBlockUserId(prefs: SharedPreferences): String? =
        prefs.getString(KEY_SPONSOR_BLOCK_PRIVATE_USER_ID, null)?.takeIf(::isUsableSponsorBlockUserId)

    /** 模組設定頁使用：沒有私人 ID 時產生並保存。 */
    fun getOrCreateSponsorBlockUserId(prefs: SharedPreferences): String {
        getSponsorBlockUserId(prefs)?.let { return it }
        val generated = generateSponsorBlockUserId()
        prefs.edit().putString(KEY_SPONSOR_BLOCK_PRIVATE_USER_ID, generated).apply()
        return generated
    }

    /**
     * 宿主進程使用：優先讀模組設定中的私人 ID（設定頁可自訂、可與其他平台共用）。
     * 模組設定在部分框架下對宿主唯讀，若尚未在設定頁建立，退回宿主私有儲存中自動產生的 ID。
     */
    fun resolveSponsorBlockUserId(prefs: SharedPreferences, hostContext: android.content.Context): String {
        getSponsorBlockUserId(prefs)?.let { return it }
        val store = hostContext.getSharedPreferences(SPONSOR_BLOCK_LOCAL_PREFS, android.content.Context.MODE_PRIVATE)
        store.getString(SPONSOR_BLOCK_USER_ID, null)?.takeIf(::isUsableSponsorBlockUserId)?.let { return it }
        val generated = generateSponsorBlockUserId()
        store.edit().putString(SPONSOR_BLOCK_USER_ID, generated).apply()
        return generated
    }

    private const val SPONSOR_BLOCK_LOCAL_PREFS = "bbzq_sponsor_block"
    private const val SPONSOR_BLOCK_USER_ID = "user_id"

    fun getSkipVideoAdMode(prefs: SharedPreferences, category: String): SkipVideoAdMode =
        resolveSkipVideoAdMode(prefs, category)

    fun isSkipVideoAdSettingsVisible(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SKIP_VIDEO_AD_SETTINGS_VISIBLE, false)

    fun isAccessKeySettingsVisible(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_ACCESS_KEY_SETTINGS_VISIBLE, false)

    fun isTryFreeQualitySettingsVisible(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_TRY_FREE_QUALITY_SETTINGS_VISIBLE, false)

    fun isBlockVideoDetailBannerAdEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_BLOCK_VIDEO_DETAIL_BANNER_AD_ENABLED, false)

    fun isPurifyVideoMentionEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_PURIFY_VIDEO_MENTION_ENABLED, false)

    fun isBlockChronosPromotionEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_BLOCK_CHRONOS_PROMOTION_ENABLED, false)

    fun isBlockPgcActivityPopupEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_BLOCK_PGC_ACTIVITY_POPUP_ENABLED, false)

    fun isBlockAiDeclaredVideoEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_BLOCK_AI_DECLARED_VIDEO_ENABLED, false)

    fun isAutoLikeVideoDetailEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_AUTO_LIKE_VIDEO_DETAIL_ENABLED, false)

    fun isShareRedirectToOverflowEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SHARE_REDIRECT_TO_OVERFLOW_ENABLED, false)

    fun setShareRedirectToOverflowEnabled(prefs: SharedPreferences, enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHARE_REDIRECT_TO_OVERFLOW_ENABLED, enabled).apply()
    }

    fun isDisableHalfEndPage(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_DISABLE_HALF_END_PAGE, false)

    fun isDisableAllEndPage(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_DISABLE_ALL_END_PAGE, false)

    fun isFixMediaSessionCardEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_FIX_MEDIA_SESSION_CARD, true)

    /** 已知的 UPos 节点，显示名称与 PiliPlus 当前的 CDN 列表保持一致。 */
    data class CdnEndpoint(val name: String, val host: String)

    val cdnEndpoints = listOf(
        CdnEndpoint("ali（阿里）", "upos-sz-mirrorali.bilivideo.com"),
        CdnEndpoint("alib（阿里）", "upos-sz-mirroralib.bilivideo.com"),
        CdnEndpoint("alio1（阿里）", "upos-sz-mirroralio1.bilivideo.com"),
        CdnEndpoint("bos（百度）", "upos-sz-mirrorbos.bilivideo.com"),
        CdnEndpoint("cos（腾讯）", "upos-sz-mirrorcos.bilivideo.com"),
        CdnEndpoint("cosb（腾讯）", "upos-sz-mirrorcosb.bilivideo.com"),
        CdnEndpoint("coso1（腾讯）", "upos-sz-mirrorcoso1.bilivideo.com"),
        CdnEndpoint("hw（华为）", "upos-sz-mirrorhw.bilivideo.com"),
        CdnEndpoint("hwb（华为）", "upos-sz-mirrorhwb.bilivideo.com"),
        CdnEndpoint("hwo1（华为）", "upos-sz-mirrorhwo1.bilivideo.com"),
        CdnEndpoint("08c（华为）", "upos-sz-mirror08c.bilivideo.com"),
        CdnEndpoint("08h（华为）", "upos-sz-mirror08h.bilivideo.com"),
        CdnEndpoint("08ct（华为）", "upos-sz-mirror08ct.bilivideo.com"),
        CdnEndpoint("tf_hw（华为）", "upos-tf-all-hw.bilivideo.com"),
        CdnEndpoint("tf_tx（腾讯）", "upos-tf-all-tx.bilivideo.com"),
        CdnEndpoint("akamai（海外）", "upos-hz-mirrorakam.akamaized.net"),
        CdnEndpoint("aliov（阿里海外）", "upos-sz-mirroraliov.bilivideo.com"),
        CdnEndpoint("cosov（腾讯海外）", "upos-sz-mirrorcosov.bilivideo.com"),
        CdnEndpoint("hwov（华为海外）", "upos-sz-mirrorhwov.bilivideo.com"),
        CdnEndpoint("hk_bcache（Bilibili 海外）", "cn-hk-eq-bcache-01.bilivideo.com"),
    )

    fun getCustomCdnHost(prefs: SharedPreferences): String? =
        normalizeCdnHost(prefs.getString(KEY_CUSTOM_CDN_HOST, null))

    fun normalizeCdnHost(value: String?): String? {
        val host = value.orEmpty().trim().removePrefix("https://").removePrefix("http://")
            .substringBefore('/').substringBefore('?').trimEnd('/')
        return host.takeIf {
            it.length in 1..253 &&
                it.none(Char::isWhitespace) &&
                it.matches(Regex("[A-Za-z0-9](?:[A-Za-z0-9.-]*[A-Za-z0-9])?(?::[0-9]{1,5})?"))
        }
    }

    fun getCdnPriorityList(prefs: SharedPreferences, key: String): List<String> {
        val raw = prefs.getString(key, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(',')
            .mapNotNull { normalizeCdnHost(it.trim()) }
            .distinct()
            .take(MAX_CDN_PRIORITY_NODES)
    }

    fun saveCdnPriorityList(prefs: SharedPreferences, key: String, hosts: List<String>) {
        prefs.edit().putString(key, hosts.joinToString(",")).apply()
    }

    fun getActiveCdnHosts(prefs: SharedPreferences, isCellular: Boolean): List<String> {
        if (isCellular && prefs.getBoolean(KEY_CDN_CELLULAR_ENABLED, false)) {
            val list = getCdnPriorityList(prefs, KEY_CDN_CELLULAR_PRIORITY)
            if (list.isNotEmpty()) return list
        }
        if (prefs.getBoolean(KEY_CDN_WIFI_ENABLED, false)) {
            val list = getCdnPriorityList(prefs, KEY_CDN_WIFI_PRIORITY)
            if (list.isNotEmpty()) return list
        }
        // backward compat: migrate old single-host setting
        if (prefs.getBoolean(KEY_CUSTOM_CDN_ENABLED, false)) {
            val host = getCustomCdnHost(prefs)
            if (host != null) return listOf(host)
        }
        return emptyList()
    }

    fun isCdnAudioIndependent(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_CDN_AUDIO_INDEPENDENT, false)

    fun getCdnSpeedTestSizeMb(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_CDN_SPEED_TEST_SIZE_MB, 16).coerceIn(1, 64)

    fun getCdnSpeedTestWarmupMb(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_CDN_SPEED_TEST_WARMUP_MB, 4).coerceIn(0, 16)

    fun getCdnSpeedTestCooldownSec(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_CDN_SPEED_TEST_COOLDOWN_SEC, 0).coerceIn(0, 30)

    fun isCdnSpeedTestParallel(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_CDN_SPEED_TEST_PARALLEL, true)

    fun getHomeRecommendTitleKeywordsText(prefs: SharedPreferences): String =
        prefs.getString(KEY_HOME_RECOMMEND_TITLE_KEYWORDS, "").orEmpty()

    fun parseHomeRecommendTitleKeywords(raw: String): List<String> =
        raw.split('\n', '\r', ',', '，', ';', '；')
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_HOME_RECOMMEND_TITLE_KEYWORDS)
            .toList()

    fun isHomeRecommendPreloadEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_HOME_RECOMMEND_PRELOAD_ENABLED, false)

    fun isDynamicPreferredVideoTabEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_DYNAMIC_PREFERRED_VIDEO_TAB_ENABLED, false)

    fun isDynamicRemoveCityTabEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_DYNAMIC_REMOVE_CITY_TAB_ENABLED, false)

    fun isDynamicRemoveSchoolTabEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_DYNAMIC_REMOVE_SCHOOL_TAB_ENABLED, false)

    fun isDynamicForceOldTabEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_DYNAMIC_FORCE_OLD_TAB_ENABLED, false)

    fun isDynamicKeywordFilterEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_DYNAMIC_KEYWORD_FILTER_ENABLED, false)

    fun getDynamicKeywordsText(prefs: SharedPreferences): String =
        prefs.getString(KEY_DYNAMIC_KEYWORDS, "").orEmpty()

    fun parseDynamicKeywords(raw: String): List<String> =
        raw.split('\n', '\r', ',', '，', ';', '；')
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_DYNAMIC_KEYWORDS)
            .toList()

    fun getDynamicKeywords(prefs: SharedPreferences): List<String> =
        parseDynamicKeywords(getDynamicKeywordsText(prefs))

    fun isCustomHomeRecommendFilterEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_CUSTOM_HOME_RECOMMEND_FILTER_ENABLED, false) ||
            legacyHomeRecommendFilterItems(prefs).isNotEmpty()

    fun getHiddenHomeRecommendItems(prefs: SharedPreferences): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_HOME_RECOMMEND_ITEMS, emptySet())
            ?.filterTo(linkedSetOf()) { it in homeRecommendFilterKeys }
            .orEmpty() + legacyHomeRecommendFilterItems(prefs)

    fun clearLegacyHomeRecommendFilterSwitches(editor: SharedPreferences.Editor): SharedPreferences.Editor =
        editor
            .putBoolean(KEY_PURIFY_HOME_RECOMMEND_AD_ENABLED, false)
            .putBoolean(KEY_PURIFY_HOME_RECOMMEND_PICTURE_ENABLED, false)
            .putBoolean(KEY_PURIFY_HOME_RECOMMEND_GAME_PROMO_ENABLED, false)

    fun isCustomHomeRecommendTabFilterEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_CUSTOM_HOME_RECOMMEND_TAB_FILTER_ENABLED, false)

    fun getHiddenHomeRecommendTabs(prefs: SharedPreferences): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_HOME_RECOMMEND_TABS, emptySet()) ?: emptySet()

    fun getKnownHomeRecommendTabs(prefs: SharedPreferences): Set<String> =
        knownHomeRecommendTabsCache
            ?: prefs.getStringSet(KEY_KNOWN_HOME_RECOMMEND_TABS, emptySet())
            ?: emptySet()

    fun refreshKnownHomeRecommendTabsCache(prefs: SharedPreferences): Set<String> =
        prefs.getStringSet(KEY_KNOWN_HOME_RECOMMEND_TABS, emptySet())
            ?.toSet()
            .orEmpty()
            .also { knownHomeRecommendTabsCache = it }

    fun cacheKnownHomeRecommendTabs(items: Set<String>) {
        knownHomeRecommendTabsCache = items.toSet()
    }

    private fun legacyHomeRecommendFilterItems(prefs: SharedPreferences): Set<String> = buildSet {
        if (prefs.getBoolean(KEY_PURIFY_HOME_RECOMMEND_AD_ENABLED, false)) {
            add(HOME_RECOMMEND_FILTER_AD)
        }
        if (prefs.getBoolean(KEY_PURIFY_HOME_RECOMMEND_PICTURE_ENABLED, false)) {
            add(HOME_RECOMMEND_FILTER_PICTURE)
        }
        if (prefs.getBoolean(KEY_PURIFY_HOME_RECOMMEND_GAME_PROMO_ENABLED, false)) {
            add(HOME_RECOMMEND_FILTER_GAME_PROMO)
        }
    }

    fun isHideAllHomeComponentsEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_HIDE_ALL_HOME_COMPONENTS_ENABLED, false)

    fun isCustomHomeComponentHideEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_CUSTOM_HOME_COMPONENT_HIDE_ENABLED, false)

    fun getHiddenHomeComponents(prefs: SharedPreferences): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_HOME_COMPONENTS, emptySet()) ?: emptySet()

    fun isBlockAllComponentPoolsEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_BLOCK_ALL_COMPONENT_POOLS_ENABLED, false)

    fun isCustomComponentPoolBlockEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_CUSTOM_COMPONENT_POOL_BLOCK_ENABLED, false)

    fun getBlockedComponentPools(prefs: SharedPreferences): Set<String> =
        if (!isCustomComponentPoolBlockEnabled(prefs)) emptySet()
        else prefs.getStringSet(KEY_BLOCKED_COMPONENT_POOLS, emptySet())?.toSet() ?: emptySet()

    fun getKnownComponentPools(prefs: SharedPreferences): Set<String> =
        knownComponentPoolsCache
            ?: prefs.getStringSet(KEY_KNOWN_COMPONENT_POOLS, emptySet())?.toSet()
            ?: emptySet()

    fun cacheKnownComponentPools(items: Set<String>) {
        knownComponentPoolsCache = items.toSet()
    }

    fun encodeComponentPool(name: String, moduleCount: Int): String =
        name.replace('	', ' ').trim() + "	" + moduleCount

    fun decodeComponentPool(raw: String): Pair<String, Int>? {
        val parts = raw.split('	', limit = 2)
        val name = parts.getOrNull(0)?.trim().orEmpty()
        if (name.isEmpty()) return null
        return name to (parts.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    fun getKnownHomeComponents(prefs: SharedPreferences): Set<String> =
        knownHomeComponentsCache
            ?: prefs.getStringSet(KEY_KNOWN_HOME_COMPONENTS, emptySet())
            ?: emptySet()

    fun cacheKnownHomeComponents(items: Set<String>) {
        knownHomeComponentsCache = items.toSet()
    }

    fun isCustomMineComponentHideEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_CUSTOM_MINE_COMPONENT_HIDE_ENABLED, false)

    fun isMineSettingsTitle(title: String?): Boolean =
        title != null && (title == "设置" || title == "設定" || title.equals("Settings", ignoreCase = true))

    fun getHiddenMineComponents(prefs: SharedPreferences): Set<String> =
        (prefs.getStringSet(KEY_HIDDEN_MINE_COMPONENTS, emptySet()) ?: emptySet())
            .filterNot(::isMineSettingsTitle)
            .toSet()

    fun isMineComponentWhitelistMode(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_MINE_COMPONENT_WHITELIST_MODE, false)

    fun getAllowedMineComponents(prefs: SharedPreferences): Set<String> =
        (prefs.getStringSet(KEY_ALLOWED_MINE_COMPONENTS, emptySet()) ?: emptySet()).toSet()

    /**
     * 「我的」頁組件過濾規則。黑名單模式隱藏勾掉的項目；白名單模式只保留勾選的項目，
     * 熱更新新增的組件預設隱藏 (#136)。白名單為空時不過濾，避免一開啟就清空整頁。
     * 「設置」入口永遠保留。
     */
    class MineComponentFilter internal constructor(
        private val allowed: Set<String>?,
        private val hidden: Set<String>,
    ) {
        operator fun contains(title: String): Boolean = when {
            isMineSettingsTitle(title) -> false
            allowed != null -> title !in allowed
            else -> title in hidden
        }
    }

    fun mineComponentFilter(prefs: SharedPreferences): MineComponentFilter {
        if (!isCustomMineComponentHideEnabled(prefs)) return MineComponentFilter(null, emptySet())
        if (isMineComponentWhitelistMode(prefs)) {
            val allowed = getAllowedMineComponents(prefs)
            if (allowed.isNotEmpty()) return MineComponentFilter(allowed, emptySet())
        }
        return MineComponentFilter(null, getHiddenMineComponents(prefs))
    }

    fun getKnownMineComponents(prefs: SharedPreferences): Set<String> =
        (knownMineComponentsCache
            ?: prefs.getStringSet(KEY_KNOWN_MINE_COMPONENTS, emptySet())
            ?: emptySet())
            .filterNot(::isMineSettingsTitle)
            .toSet()

    fun cacheKnownMineComponents(items: Set<String>) {
        knownMineComponentsCache = items.toSet()
    }

    fun isCustomVideoDetailRelateFilterEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_CUSTOM_VIDEO_DETAIL_RELATE_FILTER_ENABLED, false)

    fun getHiddenVideoDetailRelateTypes(prefs: SharedPreferences): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_VIDEO_DETAIL_RELATE_TYPES, emptySet()) ?: emptySet()

    fun getKnownVideoDetailRelateTypes(prefs: SharedPreferences): Set<String> =
        knownVideoDetailRelateTypesCache
            ?: prefs.getStringSet(KEY_KNOWN_VIDEO_DETAIL_RELATE_TYPES, emptySet())
            ?: emptySet()

    fun cacheKnownVideoDetailRelateTypes(items: Set<String>) {
        knownVideoDetailRelateTypesCache = items.toSet()
    }

    fun refreshKnownVideoDetailRelateTypesCache(prefs: SharedPreferences) {
        knownVideoDetailRelateTypesCache = prefs.getStringSet(KEY_KNOWN_VIDEO_DETAIL_RELATE_TYPES, emptySet())?.toSet()
    }

    fun getVideoDetailRelateTitleKeywordsText(prefs: SharedPreferences): String =
        prefs.getString(KEY_VIDEO_DETAIL_RELATE_TITLE_KEYWORDS, "")?.trim().orEmpty()

    fun parseVideoDetailRelateTitleKeywords(raw: String): List<String> =
        raw.split('\n', ',', '，')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    fun getRelateTypeDisplayName(type: String, context: Context): String {
        val upper = type.trim().uppercase()
        return when (upper) {
            "AV" -> context.getString(R.string.video_detail_relate_type_av)
            "BANGUMI" -> context.getString(R.string.video_detail_relate_type_bangumi)
            "RESOURCE" -> context.getString(R.string.video_detail_relate_type_resource)
            "GAME" -> context.getString(R.string.video_detail_relate_type_game)
            "CM" -> context.getString(R.string.video_detail_relate_type_cm)
            "LIVE" -> context.getString(R.string.video_detail_relate_type_live)
            "SPECIAL" -> context.getString(R.string.video_detail_relate_type_special)
            "SPECIAL_S" -> context.getString(R.string.video_detail_relate_type_special_s)
            "COURSE" -> context.getString(R.string.video_detail_relate_type_course)
            "MINI_PROGRAM" -> context.getString(R.string.video_detail_relate_type_mini_program)
            "AI_CARD", "AI_RECOMMEND" -> context.getString(R.string.video_detail_relate_type_ai_card)
            "BANGUMI_AV" -> context.getString(R.string.video_detail_relate_type_bangumi_av)
            "BANGUMI_SEASON" -> context.getString(R.string.video_detail_relate_type_bangumi_season)
            "ACTIVITY" -> context.getString(R.string.video_detail_relate_type_activity)
            "COUPON" -> context.getString(R.string.video_detail_relate_type_coupon)
            "COMMUNITY" -> context.getString(R.string.video_detail_relate_type_community)
            "HISTORY_AV" -> context.getString(R.string.video_detail_relate_type_history_av)
            else -> context.getString(R.string.video_detail_relate_type_unknown, type)
        }
    }

    fun isPurifyStoryVideoAdEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_PURIFY_STORY_VIDEO_AD_ENABLED, false)

    fun isStoryVideoDefaultLaunchEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_STORY_VIDEO_DEFAULT_LAUNCH_ENABLED, false)

    fun isStoryVideoAsDetailEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_STORY_VIDEO_AS_DETAIL_ENABLED, false)

    fun isStoryVideoImmersiveFullscreenEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_STORY_VIDEO_IMMERSIVE_FULLSCREEN_ENABLED, false)

    fun isStoryVideoKeepDanmakuOnCommentEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_STORY_VIDEO_KEEP_DANMAKU_ON_COMMENT_ENABLED, false)

    fun getStoryVideoComponentAlphaPercent(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_STORY_VIDEO_COMPONENT_ALPHA, 100).coerceIn(0, 100)

    fun getStoryVideoComponentAlpha(prefs: SharedPreferences): Float =
        getStoryVideoComponentAlphaPercent(prefs) / 100f

    fun getPurifyStoryVideoAdTags(prefs: SharedPreferences): Set<String> =
        (prefs.getStringSet(KEY_PURIFY_STORY_VIDEO_AD_TAGS, defaultStoryVideoAdTags)
            ?: defaultStoryVideoAdTags)
            .filterTo(linkedSetOf()) { it in storyVideoAdTagKeys }

    fun isCustomDownloadThreadEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_CUSTOM_DOWNLOAD_THREAD_ENABLED, false)

    fun isCustomThemeEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_CUSTOM_THEME_ENABLED, false)

    fun isRootGateVerified(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_ROOT_GATE_VERIFIED, false)

    fun getAppLanguage(prefs: SharedPreferences): String =
        prefs.getString(KEY_APP_LANGUAGE, LANGUAGE_AUTO).orEmpty().ifBlank { LANGUAGE_AUTO }

    fun setAppLanguage(prefs: SharedPreferences, language: String) {
        prefs.edit().putString(KEY_APP_LANGUAGE, language).apply()
    }

    fun getCustomThemeColor(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_CUSTOM_THEME_COLOR, DEFAULT_CUSTOM_THEME_COLOR)
            .let { color -> (color and 0x00FFFFFF) or 0xFF000000.toInt() }

    /** 系統動態取色（莫奈）需要 Android 12。 */
    val isMonetSupported: Boolean
        get() = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S

    fun isCustomThemeMonetEnabled(prefs: SharedPreferences): Boolean =
        isMonetSupported && prefs.getBoolean(KEY_CUSTOM_THEME_MONET, false)

    /** 實際套用的主題色：開啟莫奈時取系統強調色，否則取手動設定的顏色。 */
    fun getEffectiveCustomThemeColor(context: Context, prefs: SharedPreferences): Int {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && isCustomThemeMonetEnabled(prefs)) {
            return context.getColor(android.R.color.system_accent1_500) or 0xFF000000.toInt()
        }
        return getCustomThemeColor(prefs)
    }

    fun isCustomSkinEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_CUSTOM_SKIN_ENABLED, false)

    fun isCustomFontScaleEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_CUSTOM_FONT_SCALE_ENABLED, false)

    fun getCustomFontScalePercent(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_CUSTOM_FONT_SCALE_PERCENT, DEFAULT_CUSTOM_FONT_SCALE_PERCENT)
            .coerceIn(MIN_CUSTOM_FONT_SCALE_PERCENT, MAX_CUSTOM_FONT_SCALE_PERCENT)

    fun getCustomFontScaleFloat(prefs: SharedPreferences): Float =
        getCustomFontScalePercent(prefs) / 100f

    fun isDialogBlurBackgroundEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_DIALOG_BLUR_BACKGROUND_ENABLED, false)

    fun isBlockActivityMetaStickerEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_BLOCK_ACTIVITY_META_STICKER_ENABLED, false)

    fun getCustomSkinJson(prefs: SharedPreferences): String =
        prefs.getString(KEY_CUSTOM_SKIN_JSON, "").orEmpty().trim()

    fun getCustomDownloadConcurrency(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_CUSTOM_DOWNLOAD_CONCURRENCY, 1).coerceIn(1, 12)

    fun isSkipMiniGameRewardAdEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SKIP_MINI_GAME_REWARD_AD_ENABLED, false)

    fun isSkipRewardAdEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SKIP_REWARD_AD_ENABLED, false)

    fun isBlockLiveReservationEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_BLOCK_LIVE_RESERVATION_ENABLED, false)

    fun isBlockLiveRoomQoePopupEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_BLOCK_LIVE_ROOM_QOE_POPUP_ENABLED, false)

    fun isRemoveLiveRoomBlurMaskEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_REMOVE_LIVE_ROOM_BLUR_MASK_ENABLED, false)

    fun isDisableLiveRoomVerticalSwipeEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_DISABLE_LIVE_ROOM_VERTICAL_SWIPE_ENABLED, false)

    fun isDisableLongPressCopyEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_DISABLE_LONG_PRESS_COPY_ENABLED, false)

    fun isEnhanceLongPressCopyEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_ENHANCE_LONG_PRESS_COPY_ENABLED, false)

    fun isPurifyShareEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_PURIFY_SHARE_ENABLED, false)

    fun isCustomBottomBarEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_CUSTOM_BOTTOM_BAR_ENABLED, false)

    fun getHiddenBottomBarItems(prefs: SharedPreferences): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_BOTTOM_BAR_ITEMS, emptySet()) ?: emptySet()

    fun getKnownBottomBarItems(prefs: SharedPreferences): Set<String> =
        knownBottomBarItemsCache
            ?: prefs.getStringSet(KEY_KNOWN_BOTTOM_BAR_ITEMS, emptySet())
            ?: emptySet()

    fun refreshKnownBottomBarItemsCache(prefs: SharedPreferences): Set<String> =
        prefs.getStringSet(KEY_KNOWN_BOTTOM_BAR_ITEMS, emptySet())
            ?.toSet()
            .orEmpty()
            .also { knownBottomBarItemsCache = it }

    fun cacheKnownBottomBarItems(items: Set<String>) {
        knownBottomBarItemsCache = items.toSet()
    }

    fun isHideHomeTopBarPromotionEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_HIDE_HOME_TOP_BAR_PROMOTION_ENABLED, false)

    fun isHideHomeSearchDefaultWordEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_HIDE_HOME_SEARCH_DEFAULT_WORD_ENABLED, false)

    fun isSearchHotCleanEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SEARCH_HOT_CLEAN_ENABLED, false)

    fun isSearchSuggestCleanEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SEARCH_SUGGEST_CLEAN_ENABLED, false)

    fun isSearchResultAdBlockEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SEARCH_RESULT_AD_BLOCK_ENABLED, false)

    fun isSeaBangumiUnlockEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SEA_BANGUMI_UNLOCK_ENABLED, false) && ResolverServers.configured(prefs).isNotEmpty()

    fun isSeaBangumiSearchEnabled(prefs: SharedPreferences): Boolean =
        isSeaBangumiUnlockEnabled(prefs) && prefs.getBoolean(KEY_SEA_UNLOCK_SEARCH_ENABLED, true)

    fun isSeaBangumiPlayEnabled(prefs: SharedPreferences): Boolean =
        isSeaBangumiUnlockEnabled(prefs) && prefs.getBoolean(KEY_SEA_UNLOCK_PLAY_ENABLED, true)

    fun isSeaBangumiSubtitleEnabled(prefs: SharedPreferences): Boolean =
        isSeaBangumiPlayEnabled(prefs) && prefs.getBoolean(KEY_SEA_UNLOCK_SUBTITLE_ENABLED, true)

    fun isSeaBangumiDetailEnabled(prefs: SharedPreferences): Boolean =
        isSeaBangumiUnlockEnabled(prefs) && prefs.getBoolean(KEY_SEA_UNLOCK_DETAIL_ENABLED, true)

    /** Region hints the resolver accepts on the search request; INTL, TH and SEA all reach the same upstream. */
    val SEA_RESOLVER_MODES = listOf("INTL", "TH", "SEA")

    fun getSeaResolverMode(prefs: SharedPreferences): String =
        prefs.getString(KEY_SEA_RESOLVER_MODE, null)?.uppercase()?.takeIf { it in SEA_RESOLVER_MODES } ?: SEA_RESOLVER_MODES.first()

    /** Off by default: the account key only leaves the device when the user opts in. */
    fun isSeaResolverSendAccessKeyEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SEA_RESOLVER_SEND_ACCESS_KEY, false)

    /** The region asked first when nothing is known about an episode yet; null means list order. */
    fun getResolverDefaultRegion(prefs: SharedPreferences): ResolverRegion? =
        ResolverRegion.parse(prefs.getString(KEY_RESOLVER_DEFAULT_REGION, null))

    /** Host that replaces the stream host of a region's bangumi; null follows the regular CDN settings. */
    fun getResolverCdnHost(prefs: SharedPreferences, region: ResolverRegion): String? =
        normalizeCdnHost(prefs.getString(region.cdnKey, null))

    /** Off by default: probing downloads a few hundred KB from several CDN lines. */
    fun isResolverCdnAutoEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_RESOLVER_CDN_AUTO, false)

    /** Clears the substituted reply's ability switches (mini window, background play, cast...). */
    fun isSeaRelaxPlayLimitsEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SEA_UNLOCK_RELAX_PLAY_LIMITS, true)

    /** Normalizes a resolver server address, keeping scheme, port, and subpaths. */
    fun normalizeResolverBaseUrl(value: String?): String? {
        val raw = value.orEmpty().trim().trimEnd('/')
        if (raw.isEmpty()) return null
        val hasScheme = raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)
        val uri = runCatching { java.net.URI(if (hasScheme) raw else "https://$raw") }.getOrNull() ?: return null
        val host = uri.host ?: return null
        if (host.isEmpty() || host.any(Char::isWhitespace)) return null
        val scheme = if (hasScheme) uri.scheme.lowercase() else {
            if ((uri.port > 0 && uri.port != 443) || isLocalResolverHost(host)) "http" else "https"
        }
        val portPart = if (uri.port > 0) ":${uri.port}" else ""
        val path = uri.rawPath?.trimEnd('/') ?: ""
        return "$scheme://$host$portPart$path"
    }

    private fun isLocalResolverHost(host: String): Boolean {
        val h = host.lowercase()
        return h == "localhost" || h.endsWith(".local") || h.endsWith(".localhost") ||
            h.startsWith("127.") || h.startsWith("10.") || h.startsWith("192.168.")
    }

    fun isFullNumberFormatEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_FULL_NUMBER_FORMAT_ENABLED, false)

    fun isSpaceFixEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_SPACE_FIX_ENABLED, false)

    fun isHideDesktopIconEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_HIDE_DESKTOP_ICON, false)

    fun isAcceptPrereleaseUpdateEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_ACCEPT_PRERELEASE_UPDATE, false)

    fun isCommentDisableEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_DISABLE, false)

    fun isCommentNoQuickReplyEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_NO_QUICK_REPLY, false)

    fun isCommentNoVoteEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_NO_VOTE, false)

    fun isCommentNoFollowEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_NO_FOLLOW, false)

    fun isCommentNoSearchEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_NO_SEARCH, false)

    fun isCommentNoEmptyPageEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_NO_EMPTY_PAGE, false)

    fun isCommentNoQoeEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_NO_QOE, false)

    fun isCommentNoOperationEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_NO_OPERATION, false)

    fun isUnlockCommentGifEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_UNLOCK_COMMENT_GIF_ENABLED, false)

    fun isCommentNoHotspotEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_NO_HOTSPOT, false)

    fun isCommentKeywordFilterEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_KEYWORD_FILTER_ENABLED, false)

    fun getCommentKeywordsText(prefs: SharedPreferences): String =
        prefs.getString(KEY_COMMENT_KEYWORDS, "").orEmpty()

    fun parseCommentKeywords(raw: String): List<String> =
        raw.split('\n', '\r', ',', '，', ';', '；')
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_COMMENT_KEYWORDS)
            .toList()

    fun isCommentAuthorFilterEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_AUTHOR_FILTER_ENABLED, false)

    fun getCommentAuthorRulesText(prefs: SharedPreferences): String =
        prefs.getString(KEY_COMMENT_AUTHOR_RULES, "").orEmpty()

    fun isCommentBotEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_BOT_ENABLED, false)

    fun isCommentCallBotEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_CALL_BOT_ENABLED, false)

    fun isCommentAiNoticeEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_AI_NOTICE_ENABLED, false)

    fun isCommentMinLevelEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_COMMENT_MIN_LEVEL_ENABLED, false)

    fun getCommentMinLevel(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_COMMENT_MIN_LEVEL, DEFAULT_COMMENT_MIN_LEVEL).coerceIn(0, 6)

    fun isMineRemoveVipEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_MINE_REMOVE_VIP, false)

    fun isMineKeepVipSpaceEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_MINE_KEEP_VIP_SPACE, false)

    fun isAutoClaimVipExpEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_AUTO_CLAIM_VIP_EXP_ENABLED, false)

    private fun resolveSkipVideoAdMode(
        prefs: SharedPreferences,
        category: String,
        legacyCategories: Set<String>? = prefs.getStringSet(KEY_SKIP_VIDEO_AD_CATEGORIES, null),
    ): SkipVideoAdMode =
        if (prefs.contains("$KEY_SKIP_VIDEO_AD_MODE_PREFIX$category")) {
            SkipVideoAdMode.fromValue(
                prefs.getInt(
                    "$KEY_SKIP_VIDEO_AD_MODE_PREFIX$category",
                    defaultSkipVideoAdModes[category]?.value ?: SkipVideoAdMode.IGNORE.value,
                ),
            )
        } else if (legacyCategories != null) {
            if (category in legacyCategories) SkipVideoAdMode.AUTO_SKIP else SkipVideoAdMode.IGNORE
        } else {
            defaultSkipVideoAdModes[category] ?: SkipVideoAdMode.IGNORE
        }
}

enum class SkipVideoAdMode(val value: Int, val label: String) {
    AUTO_SKIP(0, "自动跳过"),
    MANUAL_SKIP(1, "手动跳过"),
    SHOW_IN_BAR(2, "显示标记"),
    IGNORE(3, "不处理");

    companion object {
        fun fromValue(value: Int): SkipVideoAdMode =
            entries.firstOrNull { it.value == value } ?: AUTO_SKIP
    }
}

data class StoryVideoAdTag(
    val key: String,
    val label: String,
)

/** 分類名稱（多語）：讀模組資源 `sb_cat_<key>`；[context] 須能解析模組資源（模組自身或 moduleContext）。 */
fun SponsorBlockCategory.localizedLabel(context: android.content.Context?): String =
    context?.sponsorCategoryString("sb_cat_$key") ?: label

/** 分類說明（多語）：讀模組資源 `sb_cat_<key>_summary`。 */
fun SponsorBlockCategory.localizedSummary(context: android.content.Context?): String =
    context?.sponsorCategoryString("sb_cat_${key}_summary") ?: summary

private fun android.content.Context.sponsorCategoryString(name: String): String? = runCatching {
    val id = resources.getIdentifier(name, "string", BuildConfig.APPLICATION_ID)
    if (id == 0) null else resources.getString(id)
}.getOrNull()

data class SponsorBlockCategory(
    val key: String,
    val label: String,
    val summary: String,
    val color: Int,
    val previewColor: Int,
    /** 服務端允許的動作（BSB `config/categoryDefinitions.ts`）；第一個為提交時的預設動作。 */
    val actions: List<String> = listOf("skip"),
    /** 服務端對 skip 動作要求的最短時長（秒）。 */
    val minimumSkipDurationSec: Double = 0.0,
)

data class SkipVideoAdCache(
    val enabled: Boolean,
    val autoLikeEnabled: Boolean,
    val modes: Map<String, SkipVideoAdMode>,
) {
    val enabledCategories: Set<String> = modes
        .asSequence()
        .filter { (_, mode) -> mode != SkipVideoAdMode.IGNORE }
        .map { (category, _) -> category }
        .toSet()
}
