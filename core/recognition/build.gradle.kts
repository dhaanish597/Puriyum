plugins {
    id("puriyum.jvm.library")
}

dependencies {
    api(project(":core:model"))
    api(project(":core:dsp"))
    implementation(libs.kotlinx.coroutines.core)
}
