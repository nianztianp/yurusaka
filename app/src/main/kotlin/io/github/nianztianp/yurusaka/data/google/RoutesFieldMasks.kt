package io.github.nianztianp.yurusaka.data.google

/** Field mask for the walking `computeRoutes` call: exactly what the card and follow mode read (design §7.2, §9). */
object RoutesFieldMasks {
    const val WALK = "routes.duration,routes.distanceMeters,routes.polyline.encodedPolyline," +
        "routes.legs.steps.distanceMeters,routes.legs.steps.staticDuration," +
        "routes.legs.steps.polyline.encodedPolyline,routes.legs.steps.navigationInstruction"
}
