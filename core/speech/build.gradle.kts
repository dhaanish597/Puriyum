plugins {
    id("puriyum.android.library")
    id("puriyum.hilt")
}

android {
    namespace = "app.puriyum.core.speech"
}

dependencies {
    api(project(":core:recognition"))
    api(project(":core:audio"))
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.turbine)
}
