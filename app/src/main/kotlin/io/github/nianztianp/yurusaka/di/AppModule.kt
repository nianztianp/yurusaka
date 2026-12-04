package io.github.nianztianp.yurusaka.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.nianztianp.yurusaka.BuildConfig
import io.github.nianztianp.yurusaka.data.ApiJson
import io.github.nianztianp.yurusaka.data.google.ForeignHostCredentialStripper
import io.github.nianztianp.yurusaka.data.google.GoogleApiHeadersInterceptor
import io.github.nianztianp.yurusaka.data.local.ApiKeyProvider
import io.github.nianztianp.yurusaka.data.local.AesGcmSecretCipher
import io.github.nianztianp.yurusaka.data.local.ApiKeys
import io.github.nianztianp.yurusaka.data.local.KeystoreKey
import io.github.nianztianp.yurusaka.data.local.SecretCipher
import io.github.nianztianp.yurusaka.data.local.BriskRecordDao
import io.github.nianztianp.yurusaka.data.local.FavoriteDao
import io.github.nianztianp.yurusaka.data.local.LabeledPlaceDao
import io.github.nianztianp.yurusaka.data.local.YurusakaDatabase
import io.github.nianztianp.yurusaka.data.local.PlaceListDao
import io.github.nianztianp.yurusaka.data.local.RouteHistoryDao
import io.github.nianztianp.yurusaka.data.local.SearchHistoryDao
import io.github.nianztianp.yurusaka.data.local.TabDao
import io.github.nianztianp.yurusaka.data.update.AppVersion
import io.github.nianztianp.yurusaka.data.update.GithubReleaseApi
import io.github.nianztianp.yurusaka.data.netlog.RequestLogDao
import io.github.nianztianp.yurusaka.data.netlog.RequestLogInterceptor
import io.github.nianztianp.yurusaka.data.valhalla.ValhallaApi
import io.github.nianztianp.yurusaka.data.netlog.RequestLogRepository
import io.github.nianztianp.yurusaka.platform.AppSignature
import io.github.nianztianp.yurusaka.platform.crash.CrashLog
import io.github.nianztianp.yurusaka.platform.haptics.AndroidBriskVibrator
import io.github.nianztianp.yurusaka.platform.haptics.BriskVibrator
import io.github.nianztianp.yurusaka.platform.haptics.ElapsedClock
import io.github.nianztianp.yurusaka.platform.haptics.SystemElapsedClock
import io.github.nianztianp.yurusaka.platform.voice.AndroidBriskSpeaker
import io.github.nianztianp.yurusaka.platform.voice.BriskSpeaker
import io.github.nianztianp.yurusaka.platform.update.AndroidApkInstaller
import io.github.nianztianp.yurusaka.platform.update.ApkInstaller
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    @ApplicationScope
    fun applicationScope(crashLog: CrashLog): CoroutineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO +
            // A failed background job (disk full, for example) is written to the local crash log instead of killing the app.
            CoroutineExceptionHandler { _, error -> crashLog.record(Thread.currentThread(), error) },
    )

    /** Build-time defaults from local.properties (developer builds; empty in CI releases); the user's values are applied by [ApiKeyProvider]. */
    @Provides
    @Singleton
    fun defaultApiKeys(): ApiKeys = ApiKeys(
        googleMaps = BuildConfig.GOOGLE_MAPS_API_KEY,
        valhallaUrl = BuildConfig.VALHALLA_URL,
    )

    /** Local crash log in the app's private files directory (design §8); installed by [io.github.nianztianp.yurusaka.YurusakaApplication]. */
    @Provides
    @Singleton
    fun crashLog(@ApplicationContext context: Context): CrashLog = CrashLog(
        file = File(context.filesDir, "crash.log"),
        header = "${BuildConfig.APPLICATION_ID} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) " +
            "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}) ${android.os.Build.MODEL}",
    )

    /** AES-GCM with a Keystore-held key for the API-key overrides (design §9). */
    @Provides
    @Singleton
    fun secretCipher(): SecretCipher = AesGcmSecretCipher(key = { KeystoreKey.getOrCreate() })

    @Provides
    @Singleton
    fun json(): Json = ApiJson.instance

    @Provides
    @Singleton
    fun okHttpClient(
        @ApplicationContext context: Context,
        keys: ApiKeyProvider,
        requestLog: RequestLogRepository,
    ): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        // Order matters: credentials are attached first, then the request log sees (and masks) the result.
        .addInterceptor(
            GoogleApiHeadersInterceptor(
                apiKey = { keys.current.googleMaps },
                packageName = context.packageName,
                certSha1 = { AppSignature.certSha1(context) },
            ),
        )
        .addInterceptor(
            RequestLogInterceptor(
                requestLog,
                knownSecrets = { listOf(keys.current.googleMaps) },
            ),
        )
        // Redirect hops (place photos → googleusercontent.com) must not carry the credentials to other hosts.
        .addNetworkInterceptor(ForeignHostCredentialStripper())
        .build()

    @Provides
    fun appVersion(): AppVersion = AppVersion(BuildConfig.APPLICATION_ID, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong())

    @Provides
    @Singleton
    fun apkInstaller(installer: AndroidApkInstaller): ApkInstaller = installer

    @Provides
    @Singleton
    fun briskVibrator(vibrator: AndroidBriskVibrator): BriskVibrator = vibrator

    @Provides
    @Singleton
    fun briskSpeaker(speaker: AndroidBriskSpeaker): BriskSpeaker = speaker

    @Provides
    @Singleton
    fun briskForeground(foreground: io.github.nianztianp.yurusaka.service.AndroidBriskForeground): io.github.nianztianp.yurusaka.service.BriskForeground = foreground

    @Provides
    @Singleton
    fun elapsedClock(clock: SystemElapsedClock): ElapsedClock = clock

    /**
     * The optional OpenStreetMap walking candidate (`docs/HILLS.md`), only when the user set a server URL: the shared
     * client, so the request log shows the call; its own throttle keeps to one request per second.
     */
    @Provides
    @Singleton
    fun valhallaApi(client: OkHttpClient, json: Json, keys: ApiKeyProvider): ValhallaApi =
        ValhallaApi(client, json, { ValhallaApi.parseUrl(keys.current.valhallaUrl) }, ValhallaApi.userAgent(BuildConfig.VERSION_NAME))

    /** GitHub gets its own plain client: the shared one carries the Google key and writes the request log. */
    @Provides
    @Singleton
    fun githubReleaseApi(json: Json): GithubReleaseApi = GithubReleaseApi(
        client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build(),
        json = json,
        baseUrl = GithubReleaseApi.DEFAULT_BASE_URL.toHttpUrl(),
    )

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): YurusakaDatabase =
        Room.databaseBuilder(context, YurusakaDatabase::class.java, YurusakaDatabase.NAME)
            .addMigrations(*YurusakaDatabase.MIGRATIONS)
            .build()

    @Provides
    fun requestLogDao(db: YurusakaDatabase): RequestLogDao = db.requestLogDao()

    @Provides
    fun tabDao(db: YurusakaDatabase): TabDao = db.tabDao()

    @Provides
    fun labeledPlaceDao(db: YurusakaDatabase): LabeledPlaceDao = db.labeledPlaceDao()

    @Provides
    fun favoriteDao(db: YurusakaDatabase): FavoriteDao = db.favoriteDao()

    @Provides
    fun placeListDao(db: YurusakaDatabase): PlaceListDao = db.placeListDao()

    @Provides
    fun searchHistoryDao(db: YurusakaDatabase): SearchHistoryDao = db.searchHistoryDao()

    @Provides
    fun routeHistoryDao(db: YurusakaDatabase): RouteHistoryDao = db.routeHistoryDao()

    @Provides
    fun briskRecordDao(db: YurusakaDatabase): BriskRecordDao = db.briskRecordDao()

    @Provides
    @Singleton
    fun preferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { context.preferencesDataStoreFile("settings") },
        )
}
