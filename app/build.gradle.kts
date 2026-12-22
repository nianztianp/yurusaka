import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    // Generates the list of open-source libraries and their licences shown in 設定 → オープンソースライセンス.
    alias(libs.plugins.aboutlibraries)
}

// ---- Secrets: local.properties (never committed) → BuildConfig / manifest placeholder ----------------------
// Environment variables with the same names are honoured as a fallback (CI). Missing values become "" so the
// build still works; the app then shows a hint instead of crashing (design §9).
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

fun secret(name: String): String = (localProps.getProperty(name) ?: System.getenv(name) ?: "").trim()

// ---- Release signing ----------------------------------------------------------------------------------------
// Release builds are signed only when the keystore and its password are given (CI: repository secrets). Never commit
// a keystore or a password to this public repository.
//   YURUSAKA_KEYSTORE_FILE      path to the .jks (absolute, or relative to the project root)
//   YURUSAKA_KEYSTORE_PASSWORD  store password (PKCS12: also the key password)
//   YURUSAKA_KEY_ALIAS          default "yurusaka"
// Without them `assembleRelease` still works and yields an unsigned APK (fine for building it yourself).
val releaseKeystore: File? = secret("YURUSAKA_KEYSTORE_FILE").takeIf { it.isNotEmpty() }?.let { rootProject.file(it) }
val releaseStorePassword = secret("YURUSAKA_KEYSTORE_PASSWORD")
val releaseKeyAlias = secret("YURUSAKA_KEY_ALIAS").ifEmpty { "yurusaka" }
val releaseKeyPassword = secret("YURUSAKA_KEY_PASSWORD").ifEmpty { releaseStorePassword }
val hasReleaseSigning = releaseKeystore != null && releaseStorePassword.isNotEmpty()
if (hasReleaseSigning && !releaseKeystore!!.isFile) {
    throw GradleException("YURUSAKA_KEYSTORE_FILE does not exist: $releaseKeystore")
}

// ---- Maps SDK key (the map itself) ----------------------------------------------------------------------------
// MAPS_SDK_API_KEY goes into the manifest. In official releases it is the project's key, restricted to this app's
// package + signing certificate and to the "Maps SDK for Android" API only (map loads without a map ID are free and
// unlimited). Search and routes use the user's own key, entered in the app. For your own build, put your key in
// local.properties as MAPS_SDK_API_KEY (or GOOGLE_MAPS_API_KEY, used for both).
val mapsSdkKey = secret("MAPS_SDK_API_KEY").ifEmpty { secret("GOOGLE_MAPS_API_KEY") }

fun String.asBuildConfigString(): String =
    "\"" + replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "io.github.nianztianp.yurusaka"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.nianztianp.yurusaka"
        minSdk = 33
        targetSdk = 36
        // Shipping a version = bump versionName (x.y.z) and merge to main; versionCode is derived from x.y.z only.
        // CI previews (.github/workflows/preview.yml) pass -PversionSuffix=-dev.N: the installed name becomes
        // `x.y.z-dev.N` (versionNameSuffix is appended to versionName, so BuildConfig and the manifest carry it),
        // while versionCode stays that of x.y.z. A preview and the final x.y.z therefore share a versionCode, which
        // Android accepts for an update; the updater orders them by name (core/update/VersionOrder).
        versionName = "0.2.1"
        versionNameSuffix = (findProperty("versionSuffix") as String?).orEmpty().trim()
        versionCode = versionName!!.split(".").map { it.toInt() }.let { it[0] * 10000 + it[1] * 100 + it.getOrElse(2) { 0 } }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Developer convenience only: prefills the user's key / Valhalla URL. Release CI leaves both empty.
        buildConfigField("String", "GOOGLE_MAPS_API_KEY", secret("GOOGLE_MAPS_API_KEY").asBuildConfigString())
        buildConfigField("String", "VALHALLA_URL", secret("VALHALLA_URL").asBuildConfigString())
        // The Maps SDK reads its key from the manifest (see "Maps SDK key" above).
        manifestPlaceholders["MAPS_SDK_API_KEY"] = mapsSdkKey
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
            // R8 stays off until keep rules exist (kotlinx.serialization DTOs, Hilt, Room).
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        // Robolectric needs merged resources/manifest to render Compose screens in testDebugUnitTest.
        unitTests.isIncludeAndroidResources = true
        unitTests.isReturnDefaultValues = true
        unitTests.all {
            // Robolectric + Compose need more than Gradle's default 512 MB test heap.
            it.maxHeapSize = "3g"
            it.jvmArgs("-XX:+UseParallelGC")
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    // Room exports its schema for migration tests / review.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // AndroidX core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat) // AppCompatDelegate.setApplicationLocales (design §7.3)
    implementation(libs.androidx.browser) // Custom Tabs for web handoffs
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Compose + Material 3
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Maps + location
    implementation(libs.play.services.maps)
    implementation(libs.play.services.location)
    implementation(libs.maps.compose)

    // DI
    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    ksp(libs.hilt.compiler)

    // Persistence
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)

    // Networking + serialization + images
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // Third-party licence notices (Apache-2.0 §4) in the app
    implementation(libs.aboutlibraries.compose.m3)

    // Unit tests (pure JVM; see also tools/jvm-check for running them without the Android SDK)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)

    // Robolectric + Compose UI tests (smoke tests of the screens, run by testDebugUnitTest; no emulator needed)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.navigation.testing)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
