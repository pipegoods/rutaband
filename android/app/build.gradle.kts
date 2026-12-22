import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val signingDir = rootProject.file("../signing")

android {
    namespace = "co.rutaband.app"
    compileSdk = 35

    buildFeatures { buildConfig = true }

    defaultConfig {
        applicationId = "co.rutaband.app"
        minSdk = 31
        targetSdk = 35
        versionCode = 3
        versionName = "0.3.0"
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
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.maplibre.gl:android-sdk:13.8.0")
    testImplementation("junit:junit:4.13.2")
}
