plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

val appMain = "../../app/src/main/kotlin"
val appTest = "../../app/src/test/kotlin"

sourceSets {
    main {
        kotlin {
            srcDir(appMain)
            // Only files that must not (and do not) import android.* / androidx.* / Hilt-generated code.
            include(
                "io/github/nianztianp/yurusaka/core/model/**",
                "io/github/nianztianp/yurusaka/core/tabs/**",
                "io/github/nianztianp/yurusaka/core/search/**",
                "io/github/nianztianp/yurusaka/core/places/**",
                "io/github/nianztianp/yurusaka/core/sync/**",
                "io/github/nianztianp/yurusaka/core/export/**",
                "io/github/nianztianp/yurusaka/core/update/**",
                "io/github/nianztianp/yurusaka/core/route/**",
                "io/github/nianztianp/yurusaka/core/i18n/AppLanguage.kt",
                "io/github/nianztianp/yurusaka/core/i18n/FriendLanguage.kt",
                "io/github/nianztianp/yurusaka/data/ApiJson.kt",
                "io/github/nianztianp/yurusaka/data/google/**",
                "io/github/nianztianp/yurusaka/data/valhalla/**",
                "io/github/nianztianp/yurusaka/data/update/GithubReleaseApi.kt",
                "io/github/nianztianp/yurusaka/platform/crash/CrashLog.kt",
                "io/github/nianztianp/yurusaka/data/local/ApiKeys.kt",
                "io/github/nianztianp/yurusaka/data/local/SecretCipher.kt",
                "io/github/nianztianp/yurusaka/data/netlog/RequestLogRecord.kt",
                "io/github/nianztianp/yurusaka/data/netlog/ParamMasker.kt",
                "io/github/nianztianp/yurusaka/data/netlog/RequestLogDisplay.kt",
                "io/github/nianztianp/yurusaka/core/export/ListsCsv.kt",
                "io/github/nianztianp/yurusaka/data/netlog/RequestLogInterceptor.kt",
                "io/github/nianztianp/yurusaka/platform/gmaps/GoogleMapsUrls.kt",
                "io/github/nianztianp/yurusaka/platform/gmaps/RouteRequestUrls.kt",
                "io/github/nianztianp/yurusaka/platform/gmaps/MapsHandoff.kt",
                "io/github/nianztianp/yurusaka/platform/links/**",
            )
            // Needs the Android-side key provider (DataStore): tested in the app's unit tests only.
            exclude("io/github/nianztianp/yurusaka/data/google/PlaceResolver.kt")
        }
    }
    test {
        kotlin {
            srcDir(appTest)
            // Robolectric / Compose UI tests need the Android SDK: they run in the app's testDebugUnitTest only.
            exclude("io/github/nianztianp/yurusaka/ui/**", "io/github/nianztianp/yurusaka/androidtest/**")
        }
        resources.srcDir("../../app/src/test/resources")
    }
}

dependencies {
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.javax.inject)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
}

tasks.test {
    useJUnit()
    testLogging {
        events("passed", "failed", "skipped")
        showStandardStreams = false
    }
}
