plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.nex.player"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nex.player"
        minSdk = 30            // Android 11
        targetSdk = 36         // Android 16
        versionCode = 3
        versionName = "1.2.0"
    }

    val ksFile = rootProject.file("nexplayer.jks")
    signingConfigs {
        create("release") {
            if (ksFile.exists()) {
                storeFile = ksFile
                storePassword = System.getenv("KS_PASS")?.takeIf { it.isNotBlank() } ?: "nexplayer"
                keyAlias = System.getenv("KS_ALIAS")?.takeIf { it.isNotBlank() } ?: "nex"
                keyPassword = System.getenv("KEY_PASS")?.takeIf { it.isNotBlank() } ?: "nexplayer"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Jika keystore ada -> tanda tangan release, jika tidak -> debug key (tetap bisa diinstal)
            signingConfig = if (ksFile.exists()) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf("-opt-in=androidx.media3.common.util.UnstableApi")
    }
    buildFeatures { compose = true }

    androidResources { localeFilters += listOf("id", "en") }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/*.version",
                "/META-INF/*.kotlin_module",
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json",
                "**/*.kotlin_builtins",
                "/META-INF/com/android/build/gradle/app-metadata.properties"
            )
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.01.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.5.1")
    implementation("androidx.media3:media3-transformer:1.5.1")
    implementation("androidx.documentfile:documentfile:1.0.1")
}
