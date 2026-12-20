plugins {
    id("puriyum.jvm.library")
    id("puriyum.serialization")
}

dependencies {
    api(project(":core:model"))
    api(project(":core:dsp"))
    implementation(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.serialization.json)
}
