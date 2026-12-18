package app.puriyum.buildlogic

import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.getByType

/** Android and Java settings shared by every module. */
internal object BuildConstants {
    const val MIN_SDK = 26
    const val COMPILE_SDK = 37
    const val TARGET_SDK = 37
    const val JVM_TARGET = 17
    const val COVERAGE_MIN_PERCENT = 80
    const val MAX_LINE_LENGTH = 120

    /** Modules whose line coverage must reach [COVERAGE_MIN_PERCENT] (source of truth 26.12). */
    val COVERAGE_MODULES = setOf(":core:dsp", ":core:recognition")
}

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.library(alias: String): Provider<MinimalExternalModuleDependency> =
    findLibrary(alias).orElseThrow { IllegalStateException("Missing catalog library: $alias") }

internal fun VersionCatalog.version(alias: String): String =
    findVersion(alias).orElseThrow { IllegalStateException("Missing catalog version: $alias") }.requiredVersion
