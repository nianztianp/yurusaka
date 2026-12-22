package io.github.nianztianp.yurusaka.core.update

/**
 * Orders app versions including test builds: `0.3.0` (stable) and `0.3.0-dev.7` (pre-release from `develop`).
 * A `-dev.N` build is lower than the same `x.y.z` final; dev numbers compare numerically. Anything else (other
 * suffixes, no number) does not parse and is never offered. Pure; no Android imports.
 */
object VersionOrder {
    data class Version(val numbers: List<Int>, val dev: Int?) : Comparable<Version> {
        val isPreview: Boolean get() = dev != null

        override fun compareTo(other: Version): Int {
            for (i in 0 until maxOf(numbers.size, other.numbers.size)) {
                val c = numbers.getOrElse(i) { 0 }.compareTo(other.numbers.getOrElse(i) { 0 })
                if (c != 0) return c
            }
            return when {
                dev == other.dev -> 0
                dev == null -> 1 // final > preview
                other.dev == null -> -1
                else -> dev.compareTo(other.dev)
            }
        }

        override fun toString(): String = numbers.joinToString(".") + (dev?.let { "-dev.$it" } ?: "")
    }

    private val PATTERN = Regex("""^[vV]?(\d+(?:\.\d+)*)(?:-dev\.(\d+))?$""")

    /** `v0.3.0-dev.7` → ([0,3,0], 7); `0.3.0` → ([0,3,0], null); null when [text] is not of this form. */
    fun parse(text: String): Version? {
        val m = PATTERN.matchEntire(text.trim()) ?: return null
        val numbers = m.groupValues[1].split('.').map { it.toIntOrNull() ?: return null }
        val dev = m.groups[2]?.value?.let { it.toIntOrNull() ?: return null }
        return Version(numbers, dev)
    }

    /** True when [candidate] is higher than [current]; false when either cannot be parsed. */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = parse(candidate) ?: return false
        val b = parse(current) ?: return false
        return a > b
    }
}
