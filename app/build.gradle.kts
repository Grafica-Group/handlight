// Kotlin is built into AGP 9, so the kotlin-android plugin is not applied.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "group.grafica.shakelight"
    // Compose 1.13 needs the Android 17 minor SDK 37.1 or later (checkDebugAarMetadata, CI run 1);
    // 37.2 is the newest stable minor, the one AGP's error recommended. A local build needs platforms;android-37.2.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "group.grafica.shakelight"
        minSdk = 26
        targetSdk = 37
        versionCode = 6
        versionName = "0.1.5"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The persistent signing key (Commission 2408). Only CI's APK job sets HANDLIGHT_KEYSTORE_FILE, decoded from
    // the repository's secrets; every other build (a pull request, the emulator jobs, a local build) keeps the
    // throwaway debug key. When the file is named, a missing password or alias stops the build rather than
    // falling back to the debug key.
    val persistentKeystore = providers.environmentVariable("HANDLIGHT_KEYSTORE_FILE").orNull
    if (persistentKeystore != null) {
        fun required(name: String): String =
            providers.environmentVariable(name).orNull?.takeIf { it.isNotEmpty() }
                ?: throw GradleException("HANDLIGHT_KEYSTORE_FILE is set but $name is empty or missing")
        signingConfigs {
            create("persistent") {
                storeFile = file(persistentKeystore)
                storeType = "pkcs12"
                storePassword = required("HANDLIGHT_KEYSTORE_PASSWORD")
                keyAlias = required("HANDLIGHT_KEY_ALIAS")
                keyPassword = required("HANDLIGHT_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            if (persistentKeystore != null) {
                signingConfig = signingConfigs.getByName("persistent")
            }
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    lint {
        abortOnError = true
        checkDependencies = false
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.rules)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
