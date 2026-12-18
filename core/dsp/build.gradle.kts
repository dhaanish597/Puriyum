plugins {
    id("puriyum.jvm.library")
}

dependencies {
    api(project(":core:model"))
    testImplementation(libs.kotlinx.serialization.json)
}
