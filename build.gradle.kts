plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.paparazzi) apply false
    alias(libs.plugins.detekt)
}

detekt {
    source.setFrom("app/src/main/java", "app/src/test/java", "app/src/androidTest/java")
    buildUponDefaultConfig = true
    config.setFrom("config/detekt.yml")
    // The full scan stays available for reviewing the remaining legacy findings.
    if (!providers.gradleProperty("fullDetekt").isPresent) {
        baseline = file("config/detekt-baseline.xml")
    }
    parallel = true
}

dependencies {
    detektPlugins("io.gitlab.arturbosch.detekt:detekt-formatting:${libs.versions.detekt.get()}")
}
