package app.puriyum.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.gradle.dsl.ExplicitApiMode
import org.jetbrains.kotlin.gradle.dsl.KotlinBaseExtension

/** Convention for the `:app` module. */
class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.application")
            pluginManager.apply("puriyum.detekt")
            extensions.configure<ApplicationExtension> {
                configureAndroidCommon(this)
                defaultConfig.targetSdk = BuildConstants.TARGET_SDK
            }
            addTestDependencies()
            registerNetworkPermissionChecks()
            registerExportedComponentChecks()
        }
    }
}

/** Convention for Android library modules. `:core:*` libraries use explicit API mode. */
class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.library")
            pluginManager.apply("puriyum.detekt")
            extensions.configure<LibraryExtension> {
                configureAndroidCommon(this)
            }
            if (path.startsWith(":core:")) {
                extensions.configure<KotlinBaseExtension> { explicitApi = ExplicitApiMode.Strict }
            }
            addTestDependencies()
        }
    }
}

/** Convention for feature modules: library, Compose, Hilt and the shared core modules. */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("puriyum.android.library")
            pluginManager.apply("puriyum.android.compose")
            pluginManager.apply("puriyum.hilt")
            dependencies {
                add("implementation", project(":core:designsystem"))
                add("implementation", project(":core:ui"))
                add("implementation", project(":core:model"))
                add("implementation", libs.library("androidx-navigation-compose"))
                add("implementation", libs.library("androidx-hilt-navigation-compose"))
                add("implementation", libs.library("androidx-lifecycle-runtime-compose"))
                add("implementation", libs.library("androidx-lifecycle-viewmodel-compose"))
                add("implementation", libs.library("kotlinx-coroutines-android"))
                add("implementation", libs.library("kotlinx-collections-immutable"))
            }
        }
    }
}

private fun Project.addTestDependencies() {
    dependencies {
        add("testImplementation", libs.library("junit"))
        add("testImplementation", libs.library("kotlin-test"))
        add("testImplementation", libs.library("truth"))
        add("testImplementation", libs.library("kotlinx-coroutines-test"))
    }
}
