package io.github.nianztianp.yurusaka

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import io.github.nianztianp.yurusaka.core.i18n.LocaleEnforcer
import io.github.nianztianp.yurusaka.platform.crash.CrashLog
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class YurusakaApplication : Application(), SingletonImageLoader.Factory {

    @Inject
    lateinit var okHttpClient: Lazy<OkHttpClient>

    @Inject
    lateinit var crashLog: CrashLog

    override fun onCreate() {
        super.onCreate()
        // Local crash log only; no crash-reporting SDK (design §8).
        crashLog.install()
        // First start (and every start, it's cheap): the app is Japanese only (design §7.3).
        LocaleEnforcer.ensureJapanese(this)
    }

    /**
     * Coil loads place photos through the app's OkHttp client so they get the Google API headers and show
     * up in the request log like every other call (design G4).
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient.get() })) }
            .build()
}
