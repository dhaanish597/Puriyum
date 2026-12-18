package app.puriyum.buildlogic

/** A module with the dependencies it declares, reduced to what the rules need. */
data class ModuleInfo(
    val path: String,
    val isAndroid: Boolean,
    val projectDependencies: Set<String>,
    val externalGroups: Set<String>,
)

/** Architecture rules from source of truth 9.2. */
object ModuleDependencyRules {
    private val pureJvmModules = setOf(":core:model", ":core:dsp", ":core:recognition")
    private val androidGroupPrefixes = listOf("androidx.", "com.android.", "com.google.android.", "com.google.dagger")
    private const val FEATURE_PREFIX = ":feature:"
    private const val APP = ":app"

    /** Returns one message per violated rule; an empty list means the module graph is valid. */
    fun violations(modules: List<ModuleInfo>): List<String> {
        val byPath = modules.associateBy { it.path }
        return modules
            .flatMap { module ->
                featureToFeature(module) + dependsOnApp(module) + pureJvm(module, byPath)
            }.sorted()
    }

    private fun featureToFeature(module: ModuleInfo): List<String> =
        if (!module.path.startsWith(FEATURE_PREFIX)) {
            emptyList()
        } else {
            module.projectDependencies
                .filter { it.startsWith(FEATURE_PREFIX) && it != module.path }
                .map { "${module.path} must not depend on another feature module ($it)" }
        }

    private fun dependsOnApp(module: ModuleInfo): List<String> =
        if (APP in module.projectDependencies) listOf("${module.path} must not depend on $APP") else emptyList()

    private fun pureJvm(module: ModuleInfo, byPath: Map<String, ModuleInfo>): List<String> {
        if (module.path !in pureJvmModules) return emptyList()
        val problems = mutableListOf<String>()
        if (module.isAndroid) problems += "${module.path} must be a pure JVM module but applies an Android plugin"
        module.projectDependencies
            .filter { byPath[it]?.isAndroid == true }
            .forEach { problems += "${module.path} must not depend on Android module $it" }
        module.externalGroups
            .filter { group -> androidGroupPrefixes.any { group.startsWith(it) } }
            .forEach { problems += "${module.path} must not depend on Android library group $it" }
        return problems
    }
}
