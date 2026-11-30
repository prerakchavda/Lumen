// Standalone build (not included in the Android app's settings) so the TV app's CI and the proxy
// build independently. Build with the repo's wrapper: ./gradlew -p server test installDist
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "lumen-torbox-proxy"
