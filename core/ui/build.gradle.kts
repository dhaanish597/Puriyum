plugins {
    id("puriyum.android.library")
    id("puriyum.android.compose")
    id("puriyum.serialization")
}

android {
    namespace = "app.puriyum.core.ui"
}

dependencies {
    api(project(":core:designsystem"))
    api(project(":core:model"))
}
