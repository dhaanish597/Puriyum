plugins {
    id("puriyum.android.feature")
}

android {
    namespace = "app.puriyum.feature.onboarding"
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:audio"))
    implementation(project(":core:recognition"))
    implementation(project(":core:dsp"))
    implementation(libs.androidx.appcompat)
    testImplementation(libs.turbine)
}
