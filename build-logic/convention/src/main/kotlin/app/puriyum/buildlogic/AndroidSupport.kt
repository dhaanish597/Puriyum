package app.puriyum.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.withType

/** Settings every Android module shares: SDK levels, Java 17, lint, Robolectric resources. */
internal fun Project.configureAndroidCommon(extension: CommonExtension) {
    extension.apply {
        compileSdk = BuildConstants.COMPILE_SDK
        defaultConfig.minSdk = BuildConstants.MIN_SDK
        compileOptions.sourceCompatibility = JavaVersion.VERSION_17
        compileOptions.targetCompatibility = JavaVersion.VERSION_17
        testOptions.unitTests.isIncludeAndroidResources = true
        lint.abortOnError = true
        lint.checkDependencies = true
        lint.warningsAsErrors = false
        lint.lintConfig = rootProject.file("lint.xml")
        lint.error += setOf("HardcodedText", "MissingTranslation", "UnusedResources")
    }
    configureKotlin()
    tasks.withType<Test>().configureEach { failOnNoDiscoveredTests.set(false) }
}
