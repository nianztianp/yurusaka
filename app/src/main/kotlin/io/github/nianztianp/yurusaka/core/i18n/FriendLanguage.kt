package io.github.nianztianp.yurusaka.core.i18n

/**
 * Languages offered by the "friend view" (design §5 R1 simple version / §7.3 R2).
 * [googleHl] is the `hl=` value for the Google Maps *web* UI, so the Maps app's own language setting
 * is never touched.
 */
enum class FriendLanguage(val googleHl: String, val displayName: String) {
    ENGLISH("en", "English"),
    CHINESE_SIMPLIFIED("zh-CN", "简体中文"),
    CHINESE_TRADITIONAL("zh-TW", "繁體中文"),
    KOREAN("ko", "한국어"),
}
