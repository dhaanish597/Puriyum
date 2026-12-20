package app.puriyum.feature.care.importmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.data.export.ImportError
import app.puriyum.core.designsystem.components.PrimaryButton
import app.puriyum.core.designsystem.components.SecondaryButton
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.care.CareCard
import app.puriyum.feature.care.CareConstants
import app.puriyum.feature.care.R
import java.io.IOException

/** Stateful route for P1 `ImportModel` screen. */
@Composable
public fun ImportModelRoute(
    onBack: () -> Unit,
    onImported: () -> Unit,
    viewModel: ImportModelViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                val (name, bytes) = readUri(context, uri)
                viewModel.onFileSelected(name, bytes)
            }
        }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ImportModelEffect.OpenHome -> onImported()
            }
        }
    }
    ImportModelScreen(
        state = state,
        onBack = onBack,
        onPickFile = { picker.launch(arrayOf("*/*")) },
        onPairingCodeChange = viewModel::onPairingCodeChange,
        onImport = viewModel::onImport,
    )
}

/** Stateless screen for picking and decrypting a `.puriyum` transfer bundle. */
@Composable
public fun ImportModelScreen(
    state: ImportModelUiState,
    onBack: () -> Unit,
    onPickFile: () -> Unit,
    onPairingCodeChange: (String) -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier.fillMaxSize(), containerColor = PuriyumTheme.colors.bg) { padding ->
        ImportModelBody(state, onBack, onPickFile, onPairingCodeChange, onImport, Modifier.padding(padding))
    }
}

@Composable
private fun ImportModelBody(
    state: ImportModelUiState,
    onBack: () -> Unit,
    onPickFile: () -> Unit,
    onPairingCodeChange: (String) -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.s16),
        verticalArrangement = Arrangement.spacedBy(Spacing.s16),
    ) {
        ImportHeader(onBack = onBack)
        PuriyumText(
            stringResource(R.string.care_import_sub),
            style = PuriyumTheme.typography.bodyEn,
            color = PuriyumTheme.colors.inkMuted,
        )
        FilePickerCard(state.selectedFileName, state.isBusy, onPickFile)
        OutlinedTextField(
            value = state.pairingCode,
            onValueChange = onPairingCodeChange,
            label = {
                PuriyumText(
                    stringResource(R.string.care_import_code_label),
                    style = PuriyumTheme.typography.label,
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            enabled = !state.isBusy,
            modifier = Modifier.fillMaxWidth(),
        )
        ImportStatusMessage(state.status)
        PrimaryButton(
            text = importButtonLabel(state.status),
            onClick = onImport,
            enabled = !state.isBusy,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ImportHeader(onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        IconButton(onClick = onBack, modifier = Modifier.size(TouchTarget.minimum)) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.care_back_cd),
                tint = PuriyumTheme.colors.ink,
            )
        }
        BilingualText(
            primary = stringResource(R.string.care_import_title),
            secondary = enSub(R.string.care_import_title_en_sub),
            primaryStyle = PuriyumTheme.typography.title,
        )
    }
}

@Composable
private fun FilePickerCard(
    selectedFileName: String?,
    isBusy: Boolean,
    onPickFile: () -> Unit,
) {
    CareCard {
        Column(Modifier.padding(Spacing.s16), verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            PuriyumText(
                text =
                    if (selectedFileName != null) {
                        stringResource(R.string.care_import_file_selected, selectedFileName)
                    } else {
                        stringResource(R.string.care_import_no_file)
                    },
                style = PuriyumTheme.typography.body,
            )
            SecondaryButton(
                text = stringResource(R.string.care_import_pick_file),
                onClick = onPickFile,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ImportStatusMessage(status: ImportStatus) {
    val messageRes =
        when (status) {
            ImportStatus.MissingFile -> R.string.care_import_error_no_file
            ImportStatus.InvalidCode -> R.string.care_import_error_invalid_code
            ImportStatus.ReadFailed -> R.string.care_import_error_io
            is ImportStatus.CodecError -> importErrorRes(status.error)
            else -> null
        }
    if (messageRes != null) {
        PuriyumText(
            text = stringResource(messageRes),
            style = PuriyumTheme.typography.body,
            color = PuriyumTheme.colors.red,
        )
    }
}

@Composable
private fun importButtonLabel(status: ImportStatus): String =
    when (status) {
        ImportStatus.Importing -> stringResource(R.string.care_import_working)
        ImportStatus.Retraining -> stringResource(R.string.care_import_retraining)
        else -> stringResource(R.string.care_import_button)
    }

private fun importErrorRes(error: ImportError): Int =
    when (error) {
        ImportError.INVALID_CODE -> R.string.care_import_error_invalid_code

        ImportError.BAD_MAGIC -> R.string.care_import_error_bad_magic

        ImportError.UNSUPPORTED_VERSION -> R.string.care_import_error_version

        ImportError.DECRYPT_FAILED -> R.string.care_import_error_decrypt

        ImportError.UNSAFE_ENTRY -> R.string.care_import_error_unsafe

        ImportError.SIZE_LIMIT_EXCEEDED -> R.string.care_import_error_size

        ImportError.INVALID_ARCHIVE,
        ImportError.INVALID_MANIFEST,
        ImportError.INVALID_SCHEMA,
        ImportError.COUNT_MISMATCH,
        -> R.string.care_import_error_corrupt

        ImportError.IO -> R.string.care_import_error_io
    }

private fun readUri(
    context: Context,
    uri: Uri,
): Pair<String, ByteArray?> {
    val name =
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        } catch (_: SecurityException) {
            null
        } ?: "model${CareConstants.EXPORT_EXTENSION}"
    val bytes =
        try {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    return name to bytes
}
