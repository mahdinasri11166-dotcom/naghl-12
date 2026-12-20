=import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.offlineshare"
    compileSdk = 35

    defaultConfig {
        resourceConfigurations += listOf("fa", "en", "ar")
        applicationId = "com.offlineshare"
        minSdk = 29
        targetSdk = 35
        versionCode = 126
        versionName = "5.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            // Native .so conflicts (FFmpeg / Tesseract / ML Kit)
            pickFirsts += setOf(
                "lib/armeabi-v7a/libc++_shared.so",
                "lib/arm64-v8a/libc++_shared.so",
                "lib/x86/libc++_shared.so",
                "lib/x86_64/libc++_shared.so"
            )
        }
        resources {
            pickFirsts += setOf(
                "META-INF/LICENSE.txt",
                "META-INF/LICENSE",
                "META-INF/NOTICE.txt",
                "META-INF/NOTICE",
                "META-INF/DEPENDENCIES",
                "META-INF/INDEX.LIST",
                "META-INF/*.kotlin_module",
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            )
        }
    }

    flavorDimensions += "edition"
    productFlavors {
        create("full") {
            dimension = "edition"
            buildConfigField("boolean", "LITE", "false")
        }
        create("lite") {
            dimension = "edition"
            applicationIdSuffix = ".lite"
            versionNameSuffix = "-lite"
            buildConfigField("boolean", "LITE", "true")
        }
    }

    // Release signing: signing.properties or env SIGNING_*
    val signingProps = Properties().apply {
        val f = rootProject.file("signing.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    val storeFilePath = (signingProps.getProperty("storeFile") ?: System.getenv("SIGNING_STORE_FILE")).orEmpty()
    val storePasswordVal = (signingProps.getProperty("storePassword") ?: System.getenv("SIGNING_STORE_PASSWORD")).orEmpty()
    val keyAliasVal = (signingProps.getProperty("keyAlias") ?: System.getenv("SIGNING_KEY_ALIAS")).orEmpty()
    val keyPasswordVal = (signingProps.getProperty("keyPassword") ?: System.getenv("SIGNING_KEY_PASSWORD")).orEmpty()
    val releaseStore = sequenceOf(
        rootProject.file(storeFilePath),
        file(storeFilePath),
        rootProject.file("app/keystore/naghl-release.jks")
    ).firstOrNull { storeFilePath.isNotBlank() && it.exists() }
        ?: rootProject.file("app/keystore/naghl-release.jks").takeIf { it.exists() }

    signingConfigs {
        create("release") {
            if (releaseStore != null && storePasswordVal.isNotBlank() && keyAliasVal.isNotBlank()) {
                storeFile = releaseStore
                storePassword = storePasswordVal
                keyAlias = keyAliasVal
                keyPassword = keyPasswordVal.ifBlank { storePasswordVal }
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (releaseStore != null && storePasswordVal.isNotBlank() && keyAliasVal.isNotBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            // default debug signing
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        compose = true
    }
}

dependencies {
    // —— Core ——
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // ZXing: exclude old support-v4 if pulled transitively
    implementation("com.journeyapps:zxing-android-embedded:4.3.0") {
        exclude(group = "com.android.support")
    }

    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("dev.ffmpegkit-maintained:ffmpeg-kit-min:6.0.3")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.8.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
}

// —— Resolve version conflicts across transitive graphs ——
configurations.configureEach {
    resolutionStrategy {
        // Prefer newest when ranges conflict
        preferProjectModules()
        // Align common AndroidX / Kotlin families
        force(
            "androidx.core:core-ktx:1.15.0",
            "androidx.core:core:1.15.0",
            "androidx.appcompat:appcompat:1.7.0",
            "androidx.activity:activity:1.9.3",
            "androidx.activity:activity-ktx:1.9.3",
            "androidx.lifecycle:lifecycle-runtime-ktx:2.8.7",
            "androidx.lifecycle:lifecycle-runtime:2.8.7",
            "androidx.annotation:annotation:1.9.1",
            "org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0",
            "org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0"
        )
        eachDependency {
            if (requested.group == "com.android.support") {
                // Block legacy support library; use AndroidX
                useTarget("androidx.legacy:legacy-support-v4:1.0.0")
                because("Migrate transitive com.android.support → AndroidX")
            }
        }
    }
}
