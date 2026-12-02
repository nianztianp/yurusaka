package io.github.nianztianp.yurusaka.core.model

/**
 * Japanese text plus optional friend-language renderings (design §6.1: "Friend-language text sits next
 * to it in a separate map … so the Japanese data is never replaced"). Keys are BCP-47 tags such as `en`.
 */
data class LocalizedText(
    val ja: String,
    val translations: Map<String, String> = emptyMap(),
)
