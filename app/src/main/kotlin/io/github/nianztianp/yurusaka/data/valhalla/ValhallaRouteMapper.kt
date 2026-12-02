package io.github.nianztianp.yurusaka.data.valhalla

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Leg
import io.github.nianztianp.yurusaka.core.model.Provider
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.Stop
import io.github.nianztianp.yurusaka.core.model.WalkStep
import io.github.nianztianp.yurusaka.core.route.walk.PolylineCodec
import io.github.nianztianp.yurusaka.core.route.walk.RouteGeometry
import java.time.ZonedDateTime
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Valhalla pedestrian response → [Route] with provider [Provider.VALHALLA_WALK] and one [Leg.Walk], shaped like the one
 * [io.github.nianztianp.yurusaka.data.google.WalkRouteMapper] builds, so the slope profile, the map drawing and follow mode need no
 * special cases. The steps carry Valhalla's own Japanese text; their [WalkStep.maneuver] uses the Google names that
 * `WalkInstructionText.maneuverKind` understands, so the banner arrows work.
 */
object ValhallaRouteMapper {

    fun map(response: ValhallaResponse, from: LatLng, to: LatLng, departAt: ZonedDateTime): Route? {
        val trip = response.trip ?: return null
        val leg = trip.legs.firstOrNull() ?: return null
        val line = PolylineCodec.decode(leg.shape, PRECISION)
        if (line.size < 2) return null

        val summary = leg.summary ?: trip.summary
        val seconds = (summary?.time ?: leg.maneuvers.sumOf { it.time }).roundToInt()
        val minutes = ceil(seconds / 60.0).toInt().coerceAtLeast(1)
        val meters = ((summary?.length ?: leg.maneuvers.sumOf { it.length }) * 1000).roundToInt()

        // Valhalla's instruction belongs to the start of its manoeuvre, like Google's navigationInstruction.
        // startAlongM is measured on the decoded line, the way FollowProgress measures the user's progress.
        val along = RouteGeometry(line).cumulative
        val steps = leg.maneuvers.mapNotNull { m ->
            val maneuver = maneuverName(m.type)
            val text = japanese(m.instruction?.trim()?.trimEnd('。')?.trim().orEmpty(), maneuver) ?: return@mapNotNull null
            WalkStep(
                instruction = text,
                meters = (m.length * 1000).roundToInt(),
                startAlongM = along[m.beginShapeIndex.coerceIn(0, along.size - 1)].roundToInt(),
                maneuver = maneuver,
            )
        }

        val walk = Leg.Walk(
            from = Stop(name = "出発地", coord = from),
            to = Stop(name = "目的地", coord = to),
            minutes = minutes,
            meters = meters,
            polyline = line,
            exit = null,
            offsetMin = 0,
            steps = steps,
        )
        return Route(
            provider = Provider.VALHALLA_WALK,
            departAt = departAt,
            arriveAt = departAt.plusMinutes(minutes.toLong()),
            durationMin = minutes,
            fareYen = null,
            transfers = 0,
            legs = listOf(walk),
            durationSec = seconds,
        )
    }

    private val LATIN_WORD = Regex("[A-Za-z]{2,}")
    private val JAPANESE = Regex("[\\u3040-\\u30FF\\u4E00-\\u9FFF]")
    private val KNOWN_ENGLISH = listOf(
        Regex("the crosswalk", RegexOption.IGNORE_CASE) to "横断歩道",
        Regex("crosswalk", RegexOption.IGNORE_CASE) to "横断歩道",
        Regex("the stairs", RegexOption.IGNORE_CASE) to "階段",
        Regex("stairs", RegexOption.IGNORE_CASE) to "階段",
        Regex("the elevator", RegexOption.IGNORE_CASE) to "エレベーター",
        Regex("elevator", RegexOption.IGNORE_CASE) to "エレベーター",
    )

    /**
     * The instruction as the banner should show it. The public server translates only part of a sentence
     * (「右方向です。その先the crosswalkです。」, 「関内さくら通り/Kannai Sakura-dori Avenue」): known English words are
     * replaced, an 「日本語/English」 name keeps the Japanese half, and any other Latin word makes the text fall back to
     * a short sentence from the manoeuvre type (右へ, 左へ, 直進 …). Null when nothing usable is left.
     */
    fun japanese(text: String, maneuver: String?): String? {
        var t = text
        KNOWN_ENGLISH.forEach { (re, ja) -> t = re.replace(t, ja) }
        // 「日本語/English」 (also with spaces around the slash): keep the Japanese side.
        t = t.replace(Regex("([^\\s/]*${JAPANESE.pattern}[^\\s/]*)\\s*/\\s*[A-Za-z][^。、]*?(?=です|を|に|$|。|、)")) { it.groupValues[1] }
        if (!LATIN_WORD.containsMatchIn(t)) return t.trim().takeIf { it.isNotEmpty() }
        return when (maneuver) {
            "DEPART" -> "出発"
            "STRAIGHT" -> "直進"
            "TURN_RIGHT", "KEEP_RIGHT" -> "右へ"
            "TURN_LEFT", "KEEP_LEFT" -> "左へ"
            "TURN_SLIGHT_RIGHT" -> "斜め右へ"
            "TURN_SLIGHT_LEFT" -> "斜め左へ"
            "TURN_SHARP_RIGHT" -> "右後方へ"
            "TURN_SHARP_LEFT" -> "左後方へ"
            "UTURN_RIGHT", "UTURN_LEFT" -> "Uターン"
            else -> null
        }
    }

    /** Valhalla manoeuvre type → the Google Routes `maneuver` name the banner knows; null for the rest (no arrow). */
    fun maneuverName(type: Int): String? = when (type) {
        1, 2, 3 -> "DEPART"
        7, 8, 17, 22, 25 -> "STRAIGHT"
        9 -> "TURN_SLIGHT_RIGHT"
        10 -> "TURN_RIGHT"
        11 -> "TURN_SHARP_RIGHT"
        12 -> "UTURN_RIGHT"
        13 -> "UTURN_LEFT"
        14 -> "TURN_SHARP_LEFT"
        15 -> "TURN_LEFT"
        16 -> "TURN_SLIGHT_LEFT"
        18, 20, 23 -> "KEEP_RIGHT"
        19, 21, 24 -> "KEEP_LEFT"
        else -> null
    }

    const val PRECISION = 6
}
