package app.puriyum.buildlogic

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NoNetworkPermissionsTest {
    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/manifests/$name")) { "Missing fixture $name" }
            .bufferedReader()
            .use { it.readText() }

    @Test
    fun `clean manifest has no forbidden permissions`() {
        assertThat(NetworkPermissionScanner.findForbidden(fixture("clean.xml"))).isEmpty()
    }

    @Test
    fun `manifest with INTERNET is reported`() {
        assertThat(NetworkPermissionScanner.findForbidden(fixture("internet.xml")))
            .containsExactly("android.permission.INTERNET")
    }

    @Test
    fun `manifest with network and wifi state is reported including sdk specific tags`() {
        assertThat(NetworkPermissionScanner.findForbidden(fixture("network_state.xml")))
            .containsExactly("android.permission.ACCESS_NETWORK_STATE", "android.permission.ACCESS_WIFI_STATE")
    }
}
