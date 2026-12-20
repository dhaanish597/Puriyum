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

    @Test
    fun `work manager SystemJobService is allowed only with BIND_JOB_SERVICE permission`() {
        val protectedXml =
            """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
              <application>
                <service
                  android:name="androidx.work.impl.background.systemjob.SystemJobService"
                  android:exported="true"
                  android:permission="android.permission.BIND_JOB_SERVICE" />
              </application>
            </manifest>
            """.trimIndent()
        val unprotectedXml =
            """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
              <application>
                <service
                  android:name="androidx.work.impl.background.systemjob.SystemJobService"
                  android:exported="true" />
              </application>
            </manifest>
            """.trimIndent()
        assertThat(ExportedComponentScanner.findDisallowed(protectedXml)).isEmpty()
        assertThat(ExportedComponentScanner.findDisallowed(unprotectedXml))
            .containsExactly("service androidx.work.impl.background.systemjob.SystemJobService")
    }
}
