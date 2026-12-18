package app.puriyum.buildlogic

import com.diffplug.gradle.spotless.SpotlessExtension
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType

/** Applies detekt (strict config, no baseline) and Spotless with ktlint to a project. */
class DetektConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.diffplug.spotless")
            configureSpotless()
            if (this != rootProject) configureDetekt()
        }
    }

    private fun Project.configureDetekt() {
        pluginManager.apply("io.gitlab.arturbosch.detekt")
        extensions.configure<DetektExtension> {
            config.setFrom(rootProject.file("config/detekt/detekt.yml"))
            buildUponDefaultConfig = true
            parallel = true
        }
        if (path == DETEKT_RULES_PROJECT) {
            // The rules module checks itself with its own freshly compiled classes.
            afterEvaluate {
                val main = extensions.getByType<JavaPluginExtension>().sourceSets.getByName("main")
                dependencies.add("detektPlugins", main.output)
            }
        } else {
            dependencies.add("detektPlugins", project(DETEKT_RULES_PROJECT))
        }
    }

    private fun Project.configureSpotless() {
        val ktlintVersion = libs.version("ktlint")
        val isRoot = this == rootProject
        val kotlinTargets = if (isRoot) arrayOf("src/**/*.kt", "build-logic/**/src/**/*.kt") else arrayOf("src/**/*.kt")
        val scriptTargets =
            if (isRoot) {
                arrayOf(
                    "*.gradle.kts",
                    "build-logic/**/*.gradle.kts",
                )
            } else {
                arrayOf("*.gradle.kts")
            }
        extensions.configure<SpotlessExtension> {
            kotlin {
                target(*kotlinTargets)
                targetExclude("**/build/**")
                ktlint(ktlintVersion)
            }
            kotlinGradle {
                target(*scriptTargets)
                targetExclude("**/build/**")
                ktlint(ktlintVersion)
            }
        }
    }

    private companion object {
        const val DETEKT_RULES_PROJECT = ":tools:detekt-rules"
    }
}
