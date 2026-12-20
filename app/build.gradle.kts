plugins {
    id("com.android.application") version "8.9.2"
    id("org.jetbrains.kotlin.android") version "2.1.20"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.20"
}
android {
    namespace = "app.replayclips"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.replayclips"
        minSdk = 29
        targetSdk = 35
        versionCode = 37
        versionName = providers.gradleProperty("releaseVersion").orElse("0.3.8").get()
    }

    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.media3:media3-transformer:1.6.1")
    implementation("androidx.media3:media3-exoplayer:1.6.1")
    implementation(platform("androidx.compose:compose-bom:2025.04.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")
}
