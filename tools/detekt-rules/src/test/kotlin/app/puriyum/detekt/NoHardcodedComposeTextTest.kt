package app.puriyum.detekt

import io.gitlab.arturbosch.detekt.test.lint
import org.junit.Test
import kotlin.test.assertEquals

class NoHardcodedComposeTextTest {
    private val rule = NoHardcodedComposeText()

    @Test
    fun `positional literal is reported`() {
        assertEquals(1, rule.lint("""fun a() { Text("Hello") }""").size)
    }

    @Test
    fun `named literal is reported`() {
        assertEquals(1, rule.lint("""fun a() { Text(text = "Hello", maxLines = 1) }""").size)
    }

    @Test
    fun `string resource is accepted`() {
        assertEquals(0, rule.lint("""fun a() { Text(stringResource(R.string.hello)) }""").size)
    }

    @Test
    fun `value from a variable is accepted`() {
        assertEquals(0, rule.lint("""fun a(name: String) { Text(text = name) }""").size)
    }

    @Test
    fun `interpolated template is accepted`() {
        assertEquals(0, rule.lint("""fun a(n: Int) { Text("${'$'}n") }""").size)
    }

    @Test
    fun `literal with an escape is reported`() {
        assertEquals(1, rule.lint("""fun a() { Text("a\\nb") }""").size)
    }

    @Test
    fun `contentDescription literal is reported`() {
        assertEquals(1, rule.lint("""fun a() { Icon(painter = p, contentDescription = "Back") }""").size)
    }

    @Test
    fun `label literal is reported on any call`() {
        assertEquals(1, rule.lint("""fun a() { Chip(label = "Pain") }""").size)
    }

    @Test
    fun `null contentDescription and resource label are accepted`() {
        assertEquals(
            0,
            rule.lint("""fun a() { Icon(contentDescription = null, label = stringResource(R.string.x)) }""").size,
        )
    }

    @Test
    fun `unrelated named literal is accepted`() {
        assertEquals(0, rule.lint("""fun a() { Route(id = "welcome") }""").size)
    }
}
