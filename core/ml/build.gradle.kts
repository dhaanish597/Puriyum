plugins {
    id("puriyum.android.library")
    id("puriyum.hilt")
}

android {
    namespace = "app.puriyum.core.ml"
}

dependencies {
    api(project(":core:recognition"))
    api(project(":core:model"))
    implementation(libs.kotlinx.coroutines.android)
}
