package app.puriyum.buildlogic

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ModuleDependencyRulesTest {
    private fun module(
        path: String,
        android: Boolean = false,
        deps: Set<String> = emptySet(),
        groups: Set<String> = emptySet(),
    ) = ModuleInfo(path, android, deps, groups)

    @Test
    fun `valid graph has no violations`() {
        val modules =
            listOf(
                module(":core:model"),
                module(":core:dsp", deps = setOf(":core:model")),
                module(":feature:speak", android = true, deps = setOf(":core:model")),
                module(":app", android = true, deps = setOf(":feature:speak", ":core:dsp")),
            )
        assertThat(ModuleDependencyRules.violations(modules)).isEmpty()
    }

    @Test
    fun `feature depending on another feature is rejected`() {
        val modules =
            listOf(
                module(":feature:speak", android = true, deps = setOf(":feature:care")),
                module(":feature:care", android = true),
            )
        assertThat(ModuleDependencyRules.violations(modules)).hasSize(1)
    }

    @Test
    fun `dependency on app is rejected`() {
        val modules = listOf(module(":core:ui", android = true, deps = setOf(":app")), module(":app", android = true))
        assertThat(ModuleDependencyRules.violations(modules)).hasSize(1)
    }

    @Test
    fun `pure jvm modules reject android modules and android libraries`() {
        val modules =
            listOf(
                module(":core:dsp", deps = setOf(":core:ui"), groups = setOf("androidx.core")),
                module(":core:ui", android = true),
            )
        assertThat(ModuleDependencyRules.violations(modules)).hasSize(2)
    }
}
