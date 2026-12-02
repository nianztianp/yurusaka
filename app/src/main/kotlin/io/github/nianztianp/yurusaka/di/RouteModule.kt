package io.github.nianztianp.yurusaka.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.nianztianp.yurusaka.core.route.RouteRequestHandler
import io.github.nianztianp.yurusaka.core.route.walk.ElevationSource
import io.github.nianztianp.yurusaka.data.elevation.GsiElevation
import io.github.nianztianp.yurusaka.ui.route.RouteController
import javax.inject.Singleton

/** Binds the routing implementation behind the seams the map side uses. */
@Module
@InstallIn(SingletonComponent::class)
abstract class RouteModule {
    @Binds
    @Singleton
    abstract fun routeRequestHandler(impl: RouteController): RouteRequestHandler

    @Binds
    @Singleton
    abstract fun elevationSource(impl: GsiElevation): ElevationSource

    /** Saved Google places are re-fetched by place id (only the id is stored, see `PlaceStorage`). */
    @Binds
    @Singleton
    abstract fun placeHydrator(impl: io.github.nianztianp.yurusaka.data.google.PlaceResolver): io.github.nianztianp.yurusaka.core.places.PlaceHydrator
}
