package io.github.nianztianp.yurusaka.di

import javax.inject.Qualifier

/** Process-lifetime [kotlinx.coroutines.CoroutineScope] (SupervisorJob + Dispatchers.IO). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
