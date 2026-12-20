plugins {
    id("puriyum.android.feature")
}

android {
    namespace = "app.puriyum.feature.speak"
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:audio"))
    implementation(project(":core:dsp"))
    implementation(project(":core:speech"))
    implementation(project(":core:recognition"))
    testImplementation(libs.turbine)
}
