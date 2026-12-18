plugins {
    id("puriyum.android.feature")
}

android {
    namespace = "app.puriyum.feature.care"
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:speech"))
    implementation(project(":core:recognition"))
}
