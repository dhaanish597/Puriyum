package app.puriyum.core.ui.permission

import android.provider.Settings
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PermissionTest {
    @Test
    fun `granted wins over every other fact`() {
        assertThat(permissionStatus(granted = true, requestedBefore = false, shouldShowRationale = false))
            .isEqualTo(PermissionStatus.GRANTED)
        assertThat(permissionStatus(granted = true, requestedBefore = true, shouldShowRationale = true))
            .isEqualTo(PermissionStatus.GRANTED)
    }

    @Test
    fun `a permission never requested is not asked yet even without rationale`() {
        assertThat(permissionStatus(granted = false, requestedBefore = false, shouldShowRationale = false))
            .isEqualTo(PermissionStatus.NOT_ASKED)
    }

    @Test
    fun `denied with rationale can be asked again`() {
        assertThat(permissionStatus(granted = false, requestedBefore = true, shouldShowRationale = true))
            .isEqualTo(PermissionStatus.DENIED)
    }

    @Test
    fun `denied twice without rationale needs the app settings`() {
        assertThat(permissionStatus(granted = false, requestedBefore = true, shouldShowRationale = false))
            .isEqualTo(PermissionStatus.PERMANENTLY_DENIED)
    }

    @Test
    fun `the settings intent targets this app's details page`() {
        val intent = appSettingsIntent("app.puriyum")
        assertThat(intent.action).isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        assertThat(intent.data.toString()).isEqualTo("package:app.puriyum")
    }
}
