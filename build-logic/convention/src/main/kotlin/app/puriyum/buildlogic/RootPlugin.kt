package app.puriyum.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.register

/** Fails when the module graph breaks the architecture rules in source of truth 9.2. */
abstract class VerifyModuleDependenciesTask : DefaultTask() {
    /** One encoded line per module, see [encode]. */
    @get:Input
    abstract val modules: ListProperty<String>

    @TaskAction
    fun verify() {
        val problems = ModuleDependencyRules.violations(modules.get().map(::decode))
        if (problems.isNotEmpty()) {
            throw GradleException("Module dependency rules violated:\n" + problems.joinToString("\n") { " - $it" })
        }
    }

    internal companion object {
        fun encode(info: ModuleInfo): String =
            listOf(
                info.path,
                info.isAndroid.toString(),
                info.projectDependencies.joinToString(","),
                info.externalGroups.joinToString(","),
            ).joinToString("|")

        fun decode(line: String): ModuleInfo {
            val parts = line.split("|")
            return ModuleInfo(
                path = parts[0],
                isAndroid = parts[1].toBoolean(),
                projectDependencies = parts[2].split(",").filter { it.isNotEmpty() }.toSet(),
                externalGroups = parts[3].split(",").filter { it.isNotEmpty() }.toSet(),
            )
        }
    }
}

private val declarationConfigurations = setOf("api", "implementation", "compileOnly", "runtimeOnly")
private val declarationSuffixes = listOf("Implementation", "Api", "CompileOnly", "RuntimeOnly")

/**
 * Root project convention: formatting of build files, module rules and build-logic tests in `check`.
 *
 * Limits of `verifyModuleDependencies`: it reads the declared dependencies of every subproject while the
 * task graph is calculated, not while the task executes, but it still reaches into other projects, so it
 * is not ready for project isolation. It checks `api`, `implementation`, `compileOnly`, `runtimeOnly` and
 * the variant-specific configurations that end in `Implementation`, `Api`, `CompileOnly` or `RuntimeOnly`.
 * It skips processor configurations such as `ksp`, and it judges whether an external library is Android
 * only by the group prefix of a direct dependency.
 */
class RootConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("base")
            pluginManager.apply("puriyum.detekt")
            val verify =
                tasks.register<VerifyModuleDependenciesTask>("verifyModuleDependencies") {
                    group = "verification"
                    description = "Checks the module dependency rules from source of truth 9.2."
                    modules.set(provider { collectModules().map(VerifyModuleDependenciesTask::encode) })
                }
            tasks.named("check") {
                dependsOn(verify)
                dependsOn(gradle.includedBuild("build-logic").task(":convention:check"))
            }
        }
    }

    private fun isDeclarationConfiguration(name: String): Boolean =
        name in declarationConfigurations || declarationSuffixes.any { name.endsWith(it) }

    private fun Project.collectModules(): List<ModuleInfo> =
        subprojects.map { sub ->
            val declared =
                sub.configurations
                    .filter { isDeclarationConfiguration(it.name) }
                    .flatMap { it.dependencies }
            ModuleInfo(
                path = sub.path,
                isAndroid =
                    sub.plugins.hasPlugin(
                        "com.android.library",
                    ) || sub.plugins.hasPlugin("com.android.application"),
                projectDependencies = declared.filterIsInstance<ProjectDependency>().map { it.path }.toSet(),
                externalGroups = declared.filter { it !is ProjectDependency }.mapNotNull { it.group }.toSet(),
            )
        }
}
