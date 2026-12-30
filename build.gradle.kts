plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.firebase.crashlytics) apply false
}

// OneDrive locks and syncs files while Gradle is writing them, so build output goes elsewhere.
if ("OneDrive" in rootDir.path) {
    allprojects {
        layout.buildDirectory = File(System.getProperty("user.home"), ".tech-news-build/${project.name}")
    }
}
