import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val signingDir = rootProject.file("../signing")

android {
    namespace = "co.rutaband.app"
    compileSdk = 35

    buildFeatures {
        aidl = true
        buildConfig = true
        compose = true
    }

    defaultConfig {
        applicationId = "co.rutaband.app"
        minSdk = 31
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        targetSdk = 35
        versionCode = 5
        versionName = "0.4.0"
    }

    // La app de la pulsera se firma con el mismo certificado; así ambas mitades comparten identidad.
    val shared = signingConfigs.create("shared") {
        val secrets = Properties().apply { signingDir.resolve("signing.properties").inputStream().use(::load) }
        storeFile = signingDir.resolve("rutaband.p12")
        storeType = "PKCS12"
        storePassword = secrets.getProperty("password")
        keyAlias = "rutaband"
        keyPassword = secrets.getProperty("password")
    }
    buildTypes.configureEach { signingConfig = shared }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

// La app de la pulsera viaja dentro del APK para instalarla por Bluetooth.
val bundleBandApp by tasks.registering(Copy::class) {
    from(rootProject.file("../band-app/dist/rutaband.rpk"))
    into(layout.projectDirectory.dir("src/main/assets"))
}
tasks.named("preBuild") { dependsOn(bundleBandApp) }

dependencies {
    implementation(project(":band"))
    implementation(project(":navigation"))
    implementation(project(":roads"))
    implementation(platform("androidx.compose:compose-bom:2025.08.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.maplibre.gl:android-sdk:13.8.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
