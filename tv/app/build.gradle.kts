plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The release key and its password live outside the project, in ~/.gradle/gradle.properties: see tv/INSTALL.md.
val releaseKeystore = providers.gradleProperty("novaosKeystore").orNull
val releasePassword = providers.gradleProperty("novaosKeystorePassword").orNull

android {
    namespace = "com.novaos.launcher"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.novaos.launcher"
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (releaseKeystore != null) create("release") {
            storeFile = file(releaseKeystore)
            storePassword = releasePassword
            keyAlias = "novaos"
            keyPassword = releasePassword
        }
    }

    buildTypes {
        // Without the key the release APK is built unsigned and no TV accepts it.
        release { signingConfig = signingConfigs.findByName("release") }
    }

    buildFeatures {
        compose = true
    }

    // The in-app language switcher (and the screensaver) need every language in the base APK of an app bundle.
    bundle {
        language {
            enableSplit = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.ui)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    // Android's built-in org.json is a stub in local JVM tests; this is the real implementation.
    testImplementation(libs.org.json)
}
