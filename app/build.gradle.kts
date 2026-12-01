import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("com.google.gms.google-services")
}

val localProperties = Properties().apply {
    val localPropsFile = rootProject.file("local.properties")
    if (localPropsFile.exists()) {
        localPropsFile.inputStream().use { load(it) }
    }
}

fun localOrProjectProperty(name: String): String {
    return (project.findProperty(name) as String?)
        ?: localProperties.getProperty(name)
        ?: ""
}

fun sanitizeApiKey(raw: String): String =
    raw.trim().removeSurrounding("\"").removeSurrounding("'").trim()

/** Escape for embedding inside a Java string literal in BuildConfig.java. */
fun escapeForBuildConfigValue(value: String): String =
    value.replace("\\", "\\\\").replace("\"", "\\\"")

/** Massive hosts the former Polygon stock API; accept either key name from local.properties. */
fun massiveOrPolygonApiKey(): String {
    val massive = sanitizeApiKey(localOrProjectProperty("MASSIVE_API_KEY"))
    if (massive.isNotBlank()) return massive
    return sanitizeApiKey(localOrProjectProperty("POLYGON_API_KEY"))
}

android {
    namespace = "com.trewsmith.capcheck"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.trewsmith.capcheck"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField(
                "String",
                "MASSIVE_API_KEY",
                "\"${escapeForBuildConfigValue(massiveOrPolygonApiKey())}\""
            )
            buildConfigField(
                "String",
                "GROQ_API_KEY",
                "\"${escapeForBuildConfigValue(localOrProjectProperty("GROQ_API_KEY"))}\""
            )
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            buildConfigField(
                "String",
                "MASSIVE_API_KEY",
                "\"${escapeForBuildConfigValue(massiveOrPolygonApiKey())}\""
            )
            buildConfigField(
                "String",
                "GROQ_API_KEY",
                "\"${escapeForBuildConfigValue(localOrProjectProperty("GROQ_API_KEY"))}\""
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation("androidx.compose.material:material-icons-extended")
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    implementation(platform("com.google.firebase:firebase-bom:34.9.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.0")
    implementation("androidx.navigation:navigation-compose:2.8.0")
    implementation("androidx.compose.material:material:1.6.0")
    
    // Drag and drop for Watchlist
    implementation("sh.calvin.reorderable:reorderable:1.3.1")
    
    // Charting
    implementation("com.github.PhilJay:MPAndroidChart:v3.1.0")

    implementation("com.google.android.gms:play-services-auth:21.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")

    // DataStore
    implementation("androidx.datastore:datastore-preferences:1.0.0")

    // WorkManager (background price alerts)
    implementation("androidx.work:work-runtime-ktx:2.10.0")
}
