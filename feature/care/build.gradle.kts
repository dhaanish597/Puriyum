plugins {
    id("puriyum.android.feature")
}

android {
    namespace = "app.puriyum.feature.care"
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:audio"))
    implementation(project(":core:dsp"))
    implementation(project(":core:ml"))
    implementation(project(":core:speech"))
    implementation(project(":core:recognition"))
    implementation(libs.androidx.work.runtime.ktx)
    testImplementation(libs.turbine)
}
