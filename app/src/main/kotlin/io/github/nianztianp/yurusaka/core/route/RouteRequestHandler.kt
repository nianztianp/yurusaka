package io.github.nianztianp.yurusaka.core.route

import io.github.nianztianp.yurusaka.core.model.RouteRequest

/**
 * The seam between tabs / my places and routing (design §7.1, §7.5, §7.10).
 *
 * The map side only ever builds and stores a [RouteRequest]; `ui/route/RouteController` implements this
 * interface to search and show routes (bound in `di/RouteModule`).
 */
interface RouteRequestHandler {
    /** The user created or changed the route request of tab [tabId] (it may still be incomplete). */
    fun onRouteRequested(tabId: String, request: RouteRequest)

    /**
     * Tab [tabId], which holds a complete [request], became the visible tab (switched to, or restored as the
     * active tab). Routes are only requested from here, never for background tabs (billed requests).
     */
    fun onRouteTabOpened(tabId: String, request: RouteRequest)

    /** The route of tab [tabId] was cleared; drop whatever is held in memory for it. */
    fun onRouteCleared(tabId: String) = Unit

    /** Tab [tabId] was closed. */
    fun onTabClosed(tabId: String) = Unit
}
