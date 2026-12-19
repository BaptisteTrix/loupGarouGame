plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Numéro de compilation donné par GitHub Actions, 1 en local.
val buildNumber = System.getenv("BUILD_NUMBER")?.toInt() ?: 1
// Clé fixe, hors du dépôt : sans elle, Android refuse d'installer une mise à jour.
val keystore = file(System.getenv("KEYSTORE_FILE") ?: "${System.getProperty("user.home")}/.android/nuitdeloups.keystore")

android {
    namespace = "com.nuitdeloups"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.nuitdeloups"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.$buildNumber"
    }
    if (keystore.exists()) {
        signingConfigs.getByName("debug") {
            storeFile = keystore
            storePassword = "nuitdeloups"
            keyAlias = "nuitdeloups"
            keyPassword = "nuitdeloups"
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.3")
    testImplementation("junit:junit:4.13.2")
}
