package app.puriyum.buildlogic

import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register

/** Fails when a merged manifest declares INTERNET, ACCESS_NETWORK_STATE or ACCESS_WIFI_STATE. */
abstract class VerifyNoNetworkPermissionsTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    @get:OutputFile
    abstract val marker: RegularFileProperty

    @TaskAction
    fun verify() {
        val manifest = mergedManifest.get().asFile
        val found = NetworkPermissionScanner.findForbidden(manifest.readText())
        if (found.isNotEmpty()) {
            throw GradleException(
                "INV-04 violated: ${manifest.path} declares forbidden network permissions: ${found.joinToString()}",
            )
        }
        marker.get().asFile.writeText("ok\n")
    }
}

/** Fails when a merged manifest exports any component other than the launcher activity. */
abstract class VerifyExportedComponentsTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    @get:OutputFile
    abstract val marker: RegularFileProperty

    @TaskAction
    fun verify() {
        val manifest = mergedManifest.get().asFile
        val found = ExportedComponentScanner.findDisallowed(manifest.readText())
        if (found.isNotEmpty()) {
            throw GradleException(
                "Exported components violate the privacy rules: ${manifest.path} exports ${found.joinToString()}",
            )
        }
        marker.get().asFile.writeText("ok\n")
    }
}

/**
 * Registers `verifyNoNetworkPermissions<Variant>` for each app variant and an aggregate
 * `verifyNoNetworkPermissions`. `check` and every `assemble<Variant>` depend on them.
 */
internal fun Project.registerNetworkPermissionChecks() {
    val aggregate =
        tasks.register("verifyNoNetworkPermissions") {
            group = "verification"
            description = "Fails if any merged manifest declares a network permission (INV-04)."
        }
    extensions.getByType<ApplicationAndroidComponentsExtension>().onVariants { variant ->
        val capitalized = variant.name.replaceFirstChar { it.uppercase() }
        val task =
            tasks.register<VerifyNoNetworkPermissionsTask>("verifyNoNetworkPermissions$capitalized") {
                group = "verification"
                mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
                marker.set(layout.buildDirectory.file("verifyNoNetworkPermissions/${variant.name}.ok"))
            }
        aggregate.configure { dependsOn(task) }
        tasks.matching { it.name == "assemble$capitalized" }.configureEach { dependsOn(task) }
    }
    tasks.matching { it.name == "check" }.configureEach { dependsOn(aggregate) }
}

/** Registers `verifyExportedComponents<Variant>` and an aggregate `verifyExportedComponents`, wired like the network check. */
internal fun Project.registerExportedComponentChecks() {
    val aggregate =
        tasks.register("verifyExportedComponents") {
            group = "verification"
            description = "Fails if a merged manifest exports anything but the launcher activity."
        }
    extensions.getByType<ApplicationAndroidComponentsExtension>().onVariants { variant ->
        val capitalized = variant.name.replaceFirstChar { it.uppercase() }
        val task =
            tasks.register<VerifyExportedComponentsTask>("verifyExportedComponents$capitalized") {
                group = "verification"
                mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
                marker.set(layout.buildDirectory.file("verifyExportedComponents/${variant.name}.ok"))
            }
        aggregate.configure { dependsOn(task) }
        tasks.matching { it.name == "assemble$capitalized" }.configureEach { dependsOn(task) }
    }
    tasks.matching { it.name == "check" }.configureEach { dependsOn(aggregate) }
}
