import org.jetbrains.kotlin.gradle.dsl.ExplicitApiMode

plugins {
    id("puriyum.jvm.library")
}

kotlin {
    explicitApi = ExplicitApiMode.Disabled
}

dependencies {
    compileOnly(libs.detekt.api)
    testImplementation(libs.detekt.api)
    testImplementation(libs.detekt.test)
}
