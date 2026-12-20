plugins {
    id("puriyum.android.library")
    id("puriyum.hilt")
    id("puriyum.serialization")
}

android {
    namespace = "app.puriyum.core.ml"
}

dependencies {
    api(project(":core:recognition"))
    api(project(":core:model"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.onnxruntime.android)

    testImplementation(libs.onnxruntime.jvm)
}
