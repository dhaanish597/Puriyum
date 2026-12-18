package app.puriyum.buildlogic

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ExportedComponentScannerTest {
    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/manifests/$name")) { "Missing fixture $name" }
            .bufferedReader()
            .use { it.readText() }

    @Test
    fun `launcher activity and private components are allowed`() {
        assertThat(ExportedComponentScanner.findDisallowed(fixture("exported_launcher_only.xml"))).isEmpty()
    }

    @Test
    fun `exported receiver, implicit intent filter activity and exported provider are reported`() {
        assertThat(ExportedComponentScanner.findDisallowed(fixture("exported_receiver.xml")))
            .containsExactly(
                "activity app.puriyum.Deep",
                "provider androidx.core.content.FileProvider",
                "receiver androidx.profileinstaller.ProfileInstallReceiver",
            )
    }
}
