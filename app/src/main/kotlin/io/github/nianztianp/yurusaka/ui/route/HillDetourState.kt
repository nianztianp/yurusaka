package io.github.nianztianp.yurusaka.ui.route

import io.github.nianztianp.yurusaka.core.model.LatLng
import io.github.nianztianp.yurusaka.core.model.Route
import io.github.nianztianp.yurusaka.core.model.SlopeSpan
import io.github.nianztianp.yurusaka.core.route.along.ViaStop
import io.github.nianztianp.yurusaka.core.route.walk.DetourChoice
import java.time.ZonedDateTime

/** Where the 「この坂を迂回」 search stands. */
sealed interface DetourPhase {
    data object Searching : DetourPhase

    /** [recommended] is the rule of `HillDetour.recommend` with the user's two settings. */
    data class Found(val choice: DetourChoice, val recommended: Boolean) : DetourPhase

    data object None : DetourPhase
}

/**
 * The 「この坂を迂回」 card (owner request 2026-11-21, `docs/HILLS.md` "0.4.3"): one red stretch ([span]) of [route] (the route
 * line that was tapped, in follow mode the followed one). Memory only; closes when the shown route changes.
 */
data class DetourUi(
    val tabId: String,
    val follow: Boolean,
    val route: Route,
    val span: SlopeSpan,
    val climbMin: Int,
    val phase: DetourPhase = DetourPhase.Searching,
    /** The tab's `searchedAtMs` when asked (preview): a detour is only applied to the same search. */
    val searchedAtMs: Long = 0,
)

/** Everything [RouteController.findDetour] needs, prepared by the caller from the preview or the follow state. */
class DetourSpec(
    val from: LatLng,
    val to: LatLng,
    val departAt: ZonedDateTime,
    /** The whole current route line: the stretch and the via points are measured on it. */
    val baseLine: List<LatLng>,
    val span: SlopeSpan,
    /** Minutes the current route (preview) or the rest of it (follow) takes. */
    val baseMin: Int,
    /** Red metres the current route (rest) has outside this stretch. */
    val baseOtherRedM: Double,
    /** Routes already known (chips, hidden, far list); empty when stops are in play (they would not pass them). */
    val known: List<Route>,
    val stops: List<ViaStop>,
    /** The line the stops and the via point are ordered along. */
    val orderLine: List<LatLng>,
)
