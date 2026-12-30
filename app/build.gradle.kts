import groovy.json.JsonSlurper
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

// Which Firebase project keeps the accounts and crash reports. The file isn't in this repo. Without it, the app builds without both.
val firebaseFile = file("google-services.json")
val firebase: Map<String, String> = if (!firebaseFile.exists()) emptyMap() else {
    fun Any?.at(key: String) = (this as Map<*, *>)[key]
    val all = JsonSlurper().parse(firebaseFile)
    val client = (all.at("client") as List<*>).first { it.at("client_info").at("android_client_info").at("package_name") == "com.parth.technews" }
    mapOf(
        "FIREBASE_PROJECT" to all.at("project_info").at("project_id") as String,
        // Type 3 is the web client, which Google's sign-in window asks for.
        "GOOGLE_CLIENT" to (client.at("oauth_client") as List<*>).first { it.at("client_type") == 3 }.at("client_id") as String,
    )
}
if (firebaseFile.exists()) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

// Kept out of this repo. "owner" is the account id of whoever runs the app: only they get the late news warning and read the
// feedback. "help" is the address of help/worker.js. Without it, the app builds without questions and feedback.
val local = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }

android {
    namespace = "com.parth.technews"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.parth.technews"
        minSdk = 26
        targetSdk = 36
        versionCode = 22
        versionName = "0.20.1"
        for (name in listOf("FIREBASE_PROJECT", "GOOGLE_CLIENT")) buildConfigField("String", name, "\"${firebase[name].orEmpty()}\"")
        buildConfigField("String", "OWNER", "\"${local.getProperty("owner").orEmpty()}\"")
        buildConfigField("String", "HELP_URL", "\"${local.getProperty("help").orEmpty()}\"")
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
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    implementation(libs.splashscreen)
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
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.crashlytics)
    implementation(libs.coroutines.play)
    implementation(libs.credentials)
    implementation(libs.credentials.play)
    implementation(libs.googleid)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}

kotlin {
    compilerOptions { freeCompilerArgs.add("-Xannotation-default-target=param-property") }
}
