plugins {
    id("puriyum.android.library")
    id("puriyum.hilt")
}

android {
    namespace = "app.puriyum.core.audio"
}

dependencies {
    api(project(":core:dsp"))
    api(project(":core:model"))
    implementation(libs.kotlinx.coroutines.android)
}
