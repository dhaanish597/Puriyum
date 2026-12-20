package app.puriyum.core.ui.permission

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

private const val PACKAGE_SCHEME = "package"

/** The intent that opens this app's page in the system settings, where permissions can be changed. */
public fun appSettingsIntent(packageName: String): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts(PACKAGE_SCHEME, packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/**
 * Opens this app's settings page. Returns false when the phone has no activity that handles it, so the caller can
 * keep showing its own explanation instead of crashing.
 */
public fun Context.openAppSettings(): Boolean =
    try {
        startActivity(appSettingsIntent(packageName))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
