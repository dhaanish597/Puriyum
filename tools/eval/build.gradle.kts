import org.gradle.api.tasks.JavaExec
import org.jetbrains.kotlin.gradle.dsl.ExplicitApiMode

plugins {
    id("puriyum.jvm.library")
    application
}

// An application module, not a library: public API is not part of its contract.
kotlin {
    explicitApi = ExplicitApiMode.Disabled
}

application {
    mainClass = "app.puriyum.eval.MainKt"
}

tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
}

dependencies {
    implementation(project(":core:dsp"))
    implementation(project(":core:recognition"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.onnxruntime.jvm)
}
