import org.jetbrains.kotlin.gradle.dsl.ExplicitApiMode

plugins {
    id("puriyum.jvm.library")
}

// An application module, not a library: public API is not part of its contract.
kotlin {
    explicitApi = ExplicitApiMode.Disabled
}

dependencies {
    implementation(project(":core:dsp"))
    implementation(project(":core:recognition"))
}
