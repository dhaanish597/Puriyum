package app.puriyum.feature.onboarding.welcome

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.designsystem.components.ChoiceCard
import app.puriyum.core.designsystem.components.OfflinePill
import app.puriyum.core.designsystem.components.PrimaryButton
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.model.UiLanguage
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.feature.onboarding.R

private val LOGO_TILE_SIZE = 88.dp
private val LOGO_GLYPH_SIZE = 44.sp

/** Stateful entry point for screen 01 (Welcome). */
@Composable
public fun WelcomeRoute(
    onNavigateToConsent: () -> Unit,
    onNavigateToImport: () -> Unit,
    viewModel: WelcomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is WelcomeUiEffect.ApplyLocale -> {
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(effect.languageTag))
                }

                WelcomeUiEffect.NavigateToConsent -> {
                    onNavigateToConsent()
                }

                WelcomeUiEffect.NavigateToImport -> {
                    onNavigateToImport()
                }
            }
        }
    }
    WelcomeScreen(
        state = state,
        onEvent = viewModel::onEvent,
    )
}

/** Stateless UI for screen 01 (Welcome). */
@Composable
public fun WelcomeScreen(
    state: WelcomeUiState,
    onEvent: (WelcomeUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = PuriyumTheme.colors.bg) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenTop),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            WelcomeTopBar()
            WelcomeBrandSection()
            WelcomeBottomActions(state = state, onEvent = onEvent)
        }
    }
}

@Composable
private fun WelcomeTopBar() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OfflinePill(stringResource(R.string.onboarding_works_offline))
        PuriyumText(
            stringResource(R.string.onboarding_version_label),
            style = PuriyumTheme.typography.label,
            color = PuriyumTheme.colors.inkMuted,
        )
    }
}

@Composable
private fun WelcomeBrandSection() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.s24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s16),
    ) {
        WelcomeLogoTile()
        BilingualText(
            primary = stringResource(R.string.onboarding_app_name),
            secondary = enSub(R.string.onboarding_app_name_en_sub),
            primaryStyle = PuriyumTheme.typography.display,
            textAlign = TextAlign.Center,
        )
        BilingualText(
            primary = stringResource(R.string.onboarding_tagline),
            secondary = enSub(R.string.onboarding_tagline_en_sub),
            primaryStyle = PuriyumTheme.typography.heading,
            textAlign = TextAlign.Center,
        )
        PuriyumText(
            stringResource(R.string.onboarding_welcome_body),
            style = PuriyumTheme.typography.body,
            color = PuriyumTheme.colors.inkSubtle,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun WelcomeLogoTile() {
    val logoDescription = stringResource(R.string.onboarding_logo_cd)
    Box(
        modifier =
            Modifier
                .size(LOGO_TILE_SIZE)
                .background(PuriyumTheme.colors.yellow, PuriyumTheme.shapes.logoTile)
                .semantics { contentDescription = logoDescription },
        contentAlignment = Alignment.Center,
    ) {
        PuriyumText(
            stringResource(R.string.onboarding_logo_glyph),
            style = PuriyumTheme.typography.display.copy(fontSize = LOGO_GLYPH_SIZE),
            color = PuriyumTheme.colors.ink,
        )
    }
}

@Composable
private fun WelcomeBottomActions(
    state: WelcomeUiState,
    onEvent: (WelcomeUiEvent) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        BilingualText(
            primary = stringResource(R.string.onboarding_choose_language),
            secondary = enSub(R.string.onboarding_choose_language_en_sub),
            primaryStyle = PuriyumTheme.typography.label,
            modifier = Modifier.fillMaxWidth(),
        )
        LanguageSegmentedRow(
            selected = state.selectedLanguage,
            onSelect = { onEvent(WelcomeUiEvent.SelectLanguage(it)) },
        )
        Spacer(Modifier.height(Spacing.s4))
        PrimaryButton(
            text = stringResource(R.string.onboarding_start_setup),
            onClick = { onEvent(WelcomeUiEvent.StartSetup) },
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(
            onClick = { onEvent(WelcomeUiEvent.OpenImport) },
            modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum),
        ) {
            PuriyumText(
                stringResource(R.string.onboarding_have_model),
                style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold),
                color = PuriyumTheme.colors.inkSubtle,
            )
        }
    }
}

@Composable
private fun LanguageSegmentedRow(
    selected: UiLanguage,
    onSelect: (UiLanguage) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        ChoiceCard(
            text = stringResource(R.string.onboarding_lang_ta),
            selected = selected == UiLanguage.TA,
            onClick = { onSelect(UiLanguage.TA) },
            modifier = Modifier.weight(1f),
            minHeight = TouchTarget.primary,
        )
        ChoiceCard(
            text = stringResource(R.string.onboarding_lang_en),
            selected = selected == UiLanguage.EN,
            onClick = { onSelect(UiLanguage.EN) },
            modifier = Modifier.weight(1f),
            minHeight = TouchTarget.primary,
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
internal fun WelcomeScreenPreview() {
    PuriyumTheme {
        WelcomeScreen(
            state = WelcomeUiState(selectedLanguage = UiLanguage.TA),
            onEvent = {},
        )
    }
}
