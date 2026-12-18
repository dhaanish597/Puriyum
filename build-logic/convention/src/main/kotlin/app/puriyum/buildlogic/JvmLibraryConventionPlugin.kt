package app.puriyum.buildlogic

import com.android.build.api.dsl.Lint
import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.ExplicitApiMode
import org.jetbrains.kotlin.gradle.dsl.KotlinBaseExtension

/** Convention for pure JVM modules: Kotlin JVM, toolchain 17, explicit API, JUnit 4 and coverage rules. */
class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.jvm")
            pluginManager.apply("puriyum.detekt")
            pluginManager.apply("com.android.lint")
            extensions.configure<Lint> {
                abortOnError = true
                checkDependencies = true
                lintConfig = rootProject.file("lint.xml")
                error += setOf("HardcodedText", "MissingTranslation", "UnusedResources")
            }
            configureKotlin()
            extensions.configure<KotlinBaseExtension> { explicitApi = ExplicitApiMode.Strict }
            tasks.withType<Test>().configureEach {
                useJUnit()
                failOnNoDiscoveredTests.set(false)
            }
            dependencies {
                add("testImplementation", libs.library("junit"))
                add("testImplementation", libs.library("kotlin-test"))
                add("testImplementation", libs.library("truth"))
            }
            if (path in BuildConstants.COVERAGE_MODULES) configureCoverage()
        }
    }

    private fun Project.configureCoverage() {
        pluginManager.apply("org.jetbrains.kotlinx.kover")
        extensions.configure<KoverProjectExtension> {
            reports.verify.rule("Line coverage at least ${BuildConstants.COVERAGE_MIN_PERCENT} percent") {
                minBound(BuildConstants.COVERAGE_MIN_PERCENT)
            }
        }
    }
}
