// Standalone JVM build that compiles and tests the Android-free parts of ../../app, so pure logic can be
// verified on machines without an Android SDK (see README "Without an Android SDK").
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories { mavenCentral() }
    versionCatalogs {
        create("libs") { from(files("../../gradle/libs.versions.toml")) }
    }
}

rootProject.name = "jvm-check"
