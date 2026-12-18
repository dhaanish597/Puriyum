plugins {
    id("puriyum.android.library")
    id("puriyum.hilt")
}

android {
    namespace = "app.puriyum.core.data"
}

dependencies {
    api(project(":core:model"))
    api(project(":core:recognition"))
    implementation(libs.kotlinx.coroutines.android)
}
