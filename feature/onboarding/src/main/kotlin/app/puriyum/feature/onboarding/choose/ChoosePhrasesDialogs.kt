package app.puriyum.feature.onboarding.choose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.puriyum.core.designsystem.components.CategoryChip
import app.puriyum.core.designsystem.components.CategoryChips
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.model.Category
import app.puriyum.core.ui.text.isTamilUi
import app.puriyum.feature.onboarding.R

/** Dialog for adding a user-authored phrase with optional safety-critical toggle. */
@Composable
internal fun CustomPhraseDialog(
    categories: List<Category>,
    error: ChooseError?,
    onDismiss: () -> Unit,
    onSave: (textTa: String, textEn: String, categoryId: String, critical: Boolean) -> Unit,
) {
    var textTa by remember { mutableStateOf("") }
    var textEn by remember { mutableStateOf("") }
    var critical by remember { mutableStateOf(false) }
    var categoryId by remember(categories) { mutableStateOf(categories.firstOrNull()?.id.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            PuriyumText(
                stringResource(R.string.onboarding_custom_dialog_title),
                style = PuriyumTheme.typography.heading,
            )
        },
        text = {
            CustomPhraseFields(
                textTa = textTa,
                textEn = textEn,
                categories = categories,
                selectedCategoryId = categoryId,
                critical = critical,
                showBlankError = error == ChooseError.BLANK_REQUIRED_FIELD,
                onTaChange = { textTa = it },
                onEnChange = { textEn = it },
                onCategorySelect = { categoryId = it },
                onCriticalChange = { critical = it },
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(textTa, textEn, categoryId, critical) }) {
                PuriyumText(stringResource(R.string.onboarding_save), style = PuriyumTheme.typography.label)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                PuriyumText(stringResource(R.string.onboarding_cancel), style = PuriyumTheme.typography.label)
            }
        },
    )
}

@Suppress("LongParameterList")
@Composable
private fun CustomPhraseFields(
    textTa: String,
    textEn: String,
    categories: List<Category>,
    selectedCategoryId: String,
    critical: Boolean,
    showBlankError: Boolean,
    onTaChange: (String) -> Unit,
    onEnChange: (String) -> Unit,
    onCategorySelect: (String) -> Unit,
    onCriticalChange: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        OutlinedTextField(
            value = textTa,
            onValueChange = onTaChange,
            modifier = Modifier.fillMaxWidth(),
            label = { PuriyumText(stringResource(R.string.onboarding_custom_ta_label)) },
        )
        OutlinedTextField(
            value = textEn,
            onValueChange = onEnChange,
            modifier = Modifier.fillMaxWidth(),
            label = { PuriyumText(stringResource(R.string.onboarding_custom_en_label)) },
        )
        DialogCategoryPicker(categories, selectedCategoryId, onCategorySelect)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PuriyumText(
                stringResource(R.string.onboarding_custom_critical_toggle),
                modifier = Modifier.weight(1f).padding(end = Spacing.s8),
                style = PuriyumTheme.typography.bodyEn,
            )
            Switch(checked = critical, onCheckedChange = onCriticalChange)
        }
        if (showBlankError) {
            PuriyumText(
                stringResource(R.string.onboarding_required_field_error),
                style = PuriyumTheme.typography.label,
                color = PuriyumTheme.colors.red,
            )
        }
    }
}

/** Dialog for adding a family-only word mapped to its spoken Tamil and English meanings. */
@Composable
internal fun FamilyWordDialog(
    categories: List<Category>,
    error: ChooseError?,
    onDismiss: () -> Unit,
    onSave: (label: String, meaningTa: String, meaningEn: String, categoryId: String) -> Unit,
) {
    var word by remember { mutableStateOf("") }
    var meaningTa by remember { mutableStateOf("") }
    var meaningEn by remember { mutableStateOf("") }
    var categoryId by remember(categories) { mutableStateOf(categories.firstOrNull()?.id.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            PuriyumText(
                stringResource(R.string.onboarding_family_dialog_title),
                style = PuriyumTheme.typography.heading,
            )
        },
        text = {
            FamilyWordFields(
                word = word,
                meaningTa = meaningTa,
                meaningEn = meaningEn,
                categories = categories,
                selectedCategoryId = categoryId,
                showBlankError = error == ChooseError.BLANK_REQUIRED_FIELD,
                onWordChange = { word = it },
                onMeaningTaChange = { meaningTa = it },
                onMeaningEnChange = { meaningEn = it },
                onCategorySelect = { categoryId = it },
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(word, meaningTa, meaningEn, categoryId) }) {
                PuriyumText(stringResource(R.string.onboarding_save), style = PuriyumTheme.typography.label)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                PuriyumText(stringResource(R.string.onboarding_cancel), style = PuriyumTheme.typography.label)
            }
        },
    )
}

@Suppress("LongParameterList")
@Composable
private fun FamilyWordFields(
    word: String,
    meaningTa: String,
    meaningEn: String,
    categories: List<Category>,
    selectedCategoryId: String,
    showBlankError: Boolean,
    onWordChange: (String) -> Unit,
    onMeaningTaChange: (String) -> Unit,
    onMeaningEnChange: (String) -> Unit,
    onCategorySelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        OutlinedTextField(
            value = word,
            onValueChange = onWordChange,
            modifier = Modifier.fillMaxWidth(),
            label = { PuriyumText(stringResource(R.string.onboarding_family_word_label)) },
        )
        OutlinedTextField(
            value = meaningTa,
            onValueChange = onMeaningTaChange,
            modifier = Modifier.fillMaxWidth(),
            label = { PuriyumText(stringResource(R.string.onboarding_family_meaning_ta_label)) },
        )
        OutlinedTextField(
            value = meaningEn,
            onValueChange = onMeaningEnChange,
            modifier = Modifier.fillMaxWidth(),
            label = { PuriyumText(stringResource(R.string.onboarding_family_meaning_en_label)) },
        )
        DialogCategoryPicker(categories, selectedCategoryId, onCategorySelect)
        if (showBlankError) {
            PuriyumText(
                stringResource(R.string.onboarding_required_field_error),
                style = PuriyumTheme.typography.label,
                color = PuriyumTheme.colors.red,
            )
        }
    }
}

@Composable
private fun DialogCategoryPicker(
    categories: List<Category>,
    selectedCategoryId: String,
    onSelect: (String) -> Unit,
) {
    if (categories.isEmpty()) return
    val tamil = isTamilUi()
    val chips = categories.map { CategoryChip(it.id, if (tamil) it.nameTa else it.nameEn) }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        PuriyumText(
            stringResource(R.string.onboarding_custom_category_label),
            style = PuriyumTheme.typography.label,
        )
        CategoryChips(
            chips = chips,
            selectedId = selectedCategoryId,
            onSelect = onSelect,
        )
    }
}
