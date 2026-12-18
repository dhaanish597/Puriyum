package app.puriyum.detekt

import io.gitlab.arturbosch.detekt.test.lint
import org.junit.Test
import kotlin.test.assertEquals

class SyntaxRulesTest {
    @Test
    fun `non null assertion is reported`() {
        assertEquals(1, NoNonNullAssertion().lint("fun a(x: String?) = x!!.length").size)
    }

    @Test
    fun `safe call and not-equals are accepted`() {
        assertEquals(0, NoNonNullAssertion().lint("fun a(x: String?) = if (x != null) x.length else x?.length").size)
    }

    @Test
    fun `runBlocking is reported`() {
        assertEquals(1, NoRunBlocking().lint("fun a() { runBlocking { } }").size)
    }

    @Test
    fun `launch is accepted`() {
        assertEquals(0, NoRunBlocking().lint("fun a() { launch { } }").size)
    }
}
