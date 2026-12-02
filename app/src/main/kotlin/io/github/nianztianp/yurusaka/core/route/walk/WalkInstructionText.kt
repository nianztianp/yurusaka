package io.github.nianztianp.yurusaka.core.route.walk

/** A walking instruction split for the compact follow banner: the manoeuvre, and a trailing remark (if any). */
data class ShortInstruction(val main: String, val note: String?)

/** The kind of manoeuvre of a Google Routes `navigationInstruction.maneuver`, reduced to what the banner can draw. */
enum class ManeuverKind { STRAIGHT, LEFT, RIGHT, SLIGHT_LEFT, SLIGHT_RIGHT, SHARP_LEFT, SHARP_RIGHT, U_TURN_LEFT, U_TURN_RIGHT }

/**
 * Pure text clean-up of Google's Japanese walking instructions, e.g.
 * 「浜松町（交差点） を左折して 東海道/国道1号 に入る (小田原/戸塚/東名高速道路 の表示) 目的地は前方左側です」
 * becomes main 「浜松町を左折して 東海道/国道1号に入る」 and note 「目的地は前方左側です」.
 */
object WalkInstructionText {
    private val signage = Regex("\\s*[(（][^()（）]*表示[^()（）]*[)）]")
    private val crossing = Regex("[(（]交差点[)）]")
    private val particleGap = Regex("\\s+(?=(?:から|まで|を|に|で|へ|は|が))")
    private val spaces = Regex("\\s+")
    private val destinationNote = Regex("(?:^|\\s)(目的地は.*)$")

    fun shorten(text: String): ShortInstruction {
        var s = text.replace(signage, "").replace(crossing, "")
        var note: String? = null
        destinationNote.find(s)?.let { m ->
            val remark = m.groupValues[1].trim()
            val head = s.substring(0, m.range.first).trim()
            // A sentence that is only the remark stays as the main text.
            if (head.isNotEmpty()) {
                note = remark
                s = head
            }
        }
        s = s.replace(particleGap, "").replace(spaces, " ").trim()
        return ShortInstruction(s, note)
    }

    fun maneuverKind(maneuver: String?): ManeuverKind? = when (maneuver) {
        "TURN_LEFT", "KEEP_LEFT", "RAMP_LEFT", "FORK_LEFT", "ROUNDABOUT_LEFT" -> ManeuverKind.LEFT
        "TURN_RIGHT", "KEEP_RIGHT", "RAMP_RIGHT", "FORK_RIGHT", "ROUNDABOUT_RIGHT" -> ManeuverKind.RIGHT
        "TURN_SLIGHT_LEFT" -> ManeuverKind.SLIGHT_LEFT
        "TURN_SLIGHT_RIGHT" -> ManeuverKind.SLIGHT_RIGHT
        "TURN_SHARP_LEFT" -> ManeuverKind.SHARP_LEFT
        "TURN_SHARP_RIGHT" -> ManeuverKind.SHARP_RIGHT
        "UTURN_LEFT" -> ManeuverKind.U_TURN_LEFT
        "UTURN_RIGHT" -> ManeuverKind.U_TURN_RIGHT
        "STRAIGHT", "MERGE", "NAME_CHANGE", "DEPART" -> ManeuverKind.STRAIGHT
        else -> null
    }
}
