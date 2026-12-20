package app.puriyum.core.ui.permission

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

/** Where the microphone permission stands. */
public enum class PermissionStatus {
    /** Permission is granted. */
    GRANTED,

    /** Permission has not been asked yet in this install. */
    NOT_ASKED,

    /** The person said no, but Android will still show the system dialog again. */
    DENIED,

    /** The person said no and Android will not show the dialog again; only the app settings can fix it. */
    PERMANENTLY_DENIED,
}

/**
 * Decides the [PermissionStatus] from the three facts Android gives. [requestedBefore] is whether the app has
 * already launched the request once; [shouldShowRationale] is `shouldShowRequestPermissionRationale`.
 * Pure so it is unit tested.
 */
public fun permissionStatus(
    granted: Boolean,
    requestedBefore: Boolean,
    shouldShowRationale: Boolean,
): PermissionStatus =
    when {
        granted -> PermissionStatus.GRANTED
        !requestedBefore -> PermissionStatus.NOT_ASKED
        shouldShowRationale -> PermissionStatus.DENIED
        else -> PermissionStatus.PERMANENTLY_DENIED
    }

/** State of the RECORD_AUDIO permission and the function that asks for it. */
@Immutable
public class RecordAudioPermissionState internal constructor(
    /** Current status; recomposes when it changes, also when the person returns from the app settings. */
    public val status: PermissionStatus,
    private val launch: () -> Unit,
) {
    /** True when recording is allowed. */
    public val isGranted: Boolean get() = status == PermissionStatus.GRANTED

    /** True when the explainer should offer "Open settings" instead of asking again. */
    public val needsSettings: Boolean get() = status == PermissionStatus.PERMANENTLY_DENIED

    /** Shows the system permission dialog. Does nothing useful once [needsSettings] is true. */
    public fun request(): Unit = launch()
}

/**
 * Remembers the RECORD_AUDIO permission state and a launcher for the system dialog. The status is read again every
 * time the screen resumes, so coming back from the app settings updates it. [onResult] is called with the answer
 * of each request.
 *
 * Note: `requestedBefore` is stored with `rememberSaveable`, so it survives configuration changes and process death
 * within a task but resets on a fresh cold start. Callers needing install-wide tracking should persist that flag in
 * DataStore.
 */
@Composable
public fun rememberRecordAudioPermissionState(onResult: (Boolean) -> Unit = {}): RecordAudioPermissionState {
    val context = LocalContext.current
    var requestedBefore by rememberSaveable { mutableStateOf(false) }
    var status by remember { mutableStateOf(currentStatus(context, requestedBefore)) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            status = currentStatus(context, requestedBefore = true)
            onResult(granted)
        }
    LifecycleResumeEffect(requestedBefore) {
        status = currentStatus(context, requestedBefore)
        onPauseOrDispose { }
    }
    return remember(status) {
        RecordAudioPermissionState(status) {
            requestedBefore = true
            launcher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

private fun currentStatus(context: Context, requestedBefore: Boolean): PermissionStatus {
    val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    val activity = context.findActivity()
    val rationale =
        activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
    return permissionStatus(granted, requestedBefore, rationale)
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
