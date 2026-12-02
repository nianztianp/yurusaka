package io.github.nianztianp.yurusaka.core.update

/** Compares app version names such as `0.3.5` and release tags such as `v0.3.6`. Pure; no Android imports. */
object VersionName {
    /** The numeric parts of [text] (`v0.3.6-beta` → [0, 3, 6]), or null when it does not start with a number. */
    fun parse(text: String): List<Int>? {
        val core = text.trim().removePrefix("v").removePrefix("V").takeWhile { it.isDigit() || it == '.' }
        val parts = core.split('.').filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: return null }
        return parts.ifEmpty { null }
    }

    /** True when [candidate] is a higher version than [current]; false when either cannot be read. */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = parse(candidate) ?: return false
        val b = parse(current) ?: return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
