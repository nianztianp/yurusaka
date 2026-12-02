package io.github.nianztianp.yurusaka.core.route.along

/** How far off the route a stop may take the owner (ルート沿いで探す). Levels are local filters, never separate requests. */
enum class DetourLevel(val limitMin: Int) {
    /** 寄り道なし: at most 2 extra minutes. The default. */
    NONE(2),

    /** 少し: at most 5 extra minutes. */
    SLIGHT(5),

    /** しっかり: at most 12 extra minutes. */
    FULL(12),
    ;

    /** The next wider level, null at the widest. */
    fun next(): DetourLevel? = entries.getOrNull(ordinal + 1)
}
