plugins {
    id("puriyum.android.library")
    id("puriyum.android.compose")
}

android {
    namespace = "app.puriyum.core.designsystem"
}

dependencies {
    // Icons used by the shared components (back arrow, mic, check, lock, tab icons).
    api(libs.androidx.compose.material.icons.extended)
}
