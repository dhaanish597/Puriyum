plugins {
    id("puriyum.android.application")
    id("puriyum.android.compose")
    id("puriyum.hilt")
}

val releaseStoreFile = providers.gradleProperty("PURIYUM_RELEASE_STORE_FILE")
val releaseStorePassword = providers.gradleProperty("PURIYUM_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = providers.gradleProperty("PURIYUM_RELEASE_KEY_ALIAS")
val releaseKeyPassword = providers.gradleProperty("PURIYUM_RELEASE_KEY_PASSWORD")
val hasReleaseSigning =
    releaseStoreFile.isPresent &&
        releaseStorePassword.isPresent &&
        releaseKeyAlias.isPresent &&
        releaseKeyPassword.isPresent

android {
    namespace = "app.puriyum"

    defaultConfig {
        applicationId = "app.puriyum"
        versionCode = 1
        versionName = "0.1.0-prototype"
    }

    flavorDimensions += "accel"
    productFlavors {
        // The snapdragon flavor (ORT QNN) is a P2 item and is added later.
        create("generic") {
            dimension = "accel"
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFile.get())
                storePassword = releaseStorePassword.get()
                keyAlias = releaseKeyAlias.get()
                keyPassword = releaseKeyPassword.get()
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            // ADR-0007: minify stays off for the prototype because ONNX Runtime uses JNI reflection.
            isMinifyEnabled = false
            signingConfig =
                if (hasReleaseSigning) {
                    signingConfigs.getByName("release")
                } else {
                    signingConfigs.getByName("debug")
                }
        }
    }

    androidResources {
        // ONNX models are memory-mapped, so they must stay uncompressed in the APK.
        noCompress += "onnx"
    }

    buildFeatures {
        buildConfig = false
    }
}

// Warn about the debug-key fallback only when a release artifact is actually being built.
gradle.taskGraph.whenReady {
    val buildsRelease =
        allTasks.any {
            it.project == project && it.name.matches(Regex("(assemble|package|bundle|install).*Release"))
        }
    if (buildsRelease && !hasReleaseSigning) {
        logger.warn(
            "WARNING: PURIYUM_RELEASE_* properties are missing in ~/.gradle/gradle.properties; " +
                "the release build is signed with the debug key.",
        )
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:dsp"))
    implementation(project(":core:recognition"))
    implementation(project(":core:ml"))
    implementation(project(":core:audio"))
    implementation(project(":core:speech"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:speak"))
    implementation(project(":feature:care"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.onnxruntime.android)
    implementation(libs.androidx.profileinstaller)
}
