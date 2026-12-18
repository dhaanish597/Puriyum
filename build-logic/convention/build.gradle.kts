plugins {
    `kotlin-dsl`
}

group = "app.puriyum.buildlogic"

java {
    toolchain.languageVersion = JavaLanguageVersion.of(17)
}

dependencies {
    implementation(libs.android.gradlePlugin)
    implementation(libs.kotlin.gradlePlugin)
    implementation(libs.kotlin.composeGradlePlugin)
    implementation(libs.kotlin.serializationGradlePlugin)
    implementation(libs.ksp.gradlePlugin)
    implementation(libs.hilt.gradlePlugin)
    implementation(libs.detekt.gradlePlugin)
    implementation(libs.spotless.gradlePlugin)
    implementation(libs.kover.gradlePlugin)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
}

tasks.withType<Test>().configureEach {
    useJUnit()
}

gradlePlugin {
    plugins {
        register("root") {
            id = "puriyum.root"
            implementationClass = "app.puriyum.buildlogic.RootConventionPlugin"
        }
        register("androidApplication") {
            id = "puriyum.android.application"
            implementationClass = "app.puriyum.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "puriyum.android.library"
            implementationClass = "app.puriyum.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("androidFeature") {
            id = "puriyum.android.feature"
            implementationClass = "app.puriyum.buildlogic.AndroidFeatureConventionPlugin"
        }
        register("androidCompose") {
            id = "puriyum.android.compose"
            implementationClass = "app.puriyum.buildlogic.AndroidComposeConventionPlugin"
        }
        register("jvmLibrary") {
            id = "puriyum.jvm.library"
            implementationClass = "app.puriyum.buildlogic.JvmLibraryConventionPlugin"
        }
        register("hilt") {
            id = "puriyum.hilt"
            implementationClass = "app.puriyum.buildlogic.HiltConventionPlugin"
        }
        register("serialization") {
            id = "puriyum.serialization"
            implementationClass = "app.puriyum.buildlogic.SerializationConventionPlugin"
        }
        register("detekt") {
            id = "puriyum.detekt"
            implementationClass = "app.puriyum.buildlogic.DetektConventionPlugin"
        }
    }
}
