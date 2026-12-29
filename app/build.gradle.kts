import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

// The permanent key stays outside this public repo. Without it, release builds are left unsigned.
val signingFolder = File(System.getProperty("user.home"), "tech-news-signing")
val signingFile = File(signingFolder, "signing.properties")

android {
    namespace = "com.parth.technews"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.parth.technews"
        minSdk = 26
        targetSdk = 36
        versionCode = 12
        versionName = "0.11.0"
        buildConfigField("String", "FILES_URL", "\"https://raw.githubusercontent.com/Parth-2024/tech-news-app/main/public/v1/\"")
        buildConfigField("String", "RELEASES_URL", "\"https://github.com/Parth-2024/tech-news-app/releases/\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    signingConfigs {
        if (signingFile.exists()) create("permanent") {
            val signing = Properties().apply { signingFile.inputStream().use { load(it) } }
            storeFile = File(signingFolder, signing.getProperty("storeFile"))
            keyAlias = signing.getProperty("keyAlias")
            storePassword = signing.getProperty("password")
            keyPassword = signing.getProperty("password")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("permanent")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

room { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.preview)
    debugImplementation(libs.compose.tooling)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.work.runtime)
    implementation(libs.datastore.preferences)
    implementation(libs.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}

kotlin {
    compilerOptions { freeCompilerArgs.add("-Xannotation-default-target=param-property") }
}
