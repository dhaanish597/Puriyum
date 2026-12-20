package app.puriyum.feature.speak.board

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.designsystem.components.BottomNav
import app.puriyum.core.designsystem.components.BottomNavTab
import app.puriyum.core.designsystem.components.CategoryChip
import app.puriyum.core.designsystem.components.CategoryChips
import app.puriyum.core.designsystem.components.PhraseTile
import app.puriyum.core.designsystem.components.TagKind
import app.puriyum.core.designsystem.components.TagPill
import app.puriyum.core.designsystem.components.phraseGlyph
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.model.Source
import app.puriyum.core.ui.input.ClickEvent
import app.puriyum.core.ui.input.dwellClickable
import app.puriyum.core.ui.text.BilingualText
import app.puriyum.core.ui.text.enSub
import app.puriyum.core.ui.text.isTamilUi
import app.puriyum.feature.speak.R
import app.puriyum.feature.speak.SpeakConstants
import app.puriyum.feature.speak.speakBottomNavLabels
import kotlinx.collections.immutable.persistentListOf

/** Stateful entry point for Quick phrase board (screen 11). */
@Composable
public fun BoardRoute(
    onNavigateToSpeak: () -> Unit,
    onNavigateToMedicineCheck: (PhraseId, Source) -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
    onNavigateToCaregiverPin: () -> Unit,
    viewModel: BoardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is BoardUiEffect.NavigateToMedicineCheck -> {
                    onNavigateToMedicineCheck(effect.phraseId, effect.source)
                }

                BoardUiEffect.HapticConfirm -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
        }
    }
    BoardScreen(
        state = state,
        onEvent = viewModel::onEvent,
        onOpenCaregiverPin = onNavigateToCaregiverPin,
        onBottomNav = { tab ->
            when (tab) {
                BottomNavTab.SPEAK -> onNavigateToSpeak()
                BottomNavTab.PHRASES -> Unit
                BottomNavTab.HISTORY -> onNavigateToHistory()
                BottomNavTab.PRIVACY -> onNavigateToPrivacy()
            }
        },
    )
}

/** Stateless UI for Quick phrase board (screen 11). */
@Composable
public fun BoardScreen(
    state: BoardUiState,
    onEvent: (BoardUiEvent) -> Unit,
    onOpenCaregiverPin: () -> Unit,
    onBottomNav: (BottomNavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PuriyumTheme.colors
    val tamilUi = isTamilUi()
    val allChip = CategoryChip(SpeakConstants.CATEGORY_ALL_ID, stringResource(R.string.speak_board_all))
    val chips =
        listOf(allChip) +
            state.categories.map { category ->
                CategoryChip(category.id, if (tamilUi) category.nameTa else category.nameEn)
            }
    Surface(modifier = modifier.fillMaxSize(), color = colors.bg) {
        Column(modifier = Modifier.fillMaxSize()) {
            BoardHeader(onOpenCaregiverPin = onOpenCaregiverPin)
            BoardStatusBanner(status = state.status, modifier = Modifier.padding(horizontal = Spacing.screenHorizontal))
            CategoryChips(
                chips = chips,
                selectedId = state.selectedCategoryId,
                onSelect = { onEvent(BoardUiEvent.SelectCategory(it)) },
                modifier = Modifier.padding(vertical = Spacing.s12),
            )
            BoardPhraseGrid(
                state = state,
                onTapPhrase = { phraseId -> onEvent(BoardUiEvent.TapPhrase(phraseId, ClickEvent)) },
                modifier = Modifier.weight(1f),
            )
            BottomNav(
                selected = BottomNavTab.PHRASES,
                labels = speakBottomNavLabels(),
                onSelect = onBottomNav,
            )
        }
    }
}

@Composable
private fun BoardHeader(onOpenCaregiverPin: () -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.screenHorizontal)
                .padding(top = Spacing.screenTop, bottom = Spacing.s12),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            BilingualText(
                primary = stringResource(R.string.speak_board_title),
                secondary = enSub(R.string.speak_board_title_en_sub),
                primaryStyle = PuriyumTheme.typography.title,
            )
            PuriyumText(
                stringResource(R.string.speak_board_sub),
                style = PuriyumTheme.typography.bodyEn,
                color = PuriyumTheme.colors.inkMuted,
            )
        }
        IconButton(
            onClick = onOpenCaregiverPin,
            modifier = Modifier.size(TouchTarget.minimum),
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = stringResource(R.string.speak_caregiver_cd),
                tint = PuriyumTheme.colors.inkSubtle,
            )
        }
    }
}

@Composable
private fun BoardStatusBanner(
    status: BoardStatus,
    modifier: Modifier = Modifier,
) {
    val colors = PuriyumTheme.colors
    val (bg, fg, text) =
        when (status) {
            BoardStatus.Idle -> {
                Triple(colors.chip, colors.inkSubtle, stringResource(R.string.speak_board_status_idle))
            }

            is BoardStatus.Saying -> {
                Triple(
                    colors.greenSoft,
                    colors.greenInk,
                    stringResource(R.string.speak_board_status_saying, status.phrase.textEn),
                )
            }

            is BoardStatus.ConfirmFirst -> {
                Triple(
                    colors.redSoft,
                    colors.red,
                    stringResource(R.string.speak_board_status_confirm, status.phrase.textEn),
                )
            }

            BoardStatus.Error -> {
                Triple(colors.redSoft, colors.red, stringResource(R.string.speak_board_status_error))
            }
        }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = PuriyumTheme.shapes.button,
        color = bg,
    ) {
        PuriyumText(
            text = text,
            modifier = Modifier.padding(horizontal = Spacing.s16, vertical = Spacing.s12),
            style = PuriyumTheme.typography.label,
            color = fg,
        )
    }
}

@Composable
private fun BoardPhraseGrid(
    state: BoardUiState,
    onTapPhrase: (PhraseId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val confirmLabel = stringResource(R.string.speak_tag_confirm)
    if (state.phrases.isEmpty()) {
        Box(modifier.fillMaxWidth().padding(Spacing.s24), contentAlignment = Alignment.Center) {
            PuriyumText(
                stringResource(R.string.speak_board_empty),
                style = PuriyumTheme.typography.body,
                color = PuriyumTheme.colors.inkMuted,
            )
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(GRID_COLUMNS),
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Spacing.screenHorizontal, vertical = Spacing.s8),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        items(state.phrases, key = { it.id.value }) { phrase ->
            if (state.dwellEnabled) {
                DwellPhraseTile(
                    phrase = phrase,
                    confirmLabel = confirmLabel,
                    dwellMs = state.dwellMs.toLong(),
                    onClick = { onTapPhrase(phrase.id) },
                )
            } else {
                PhraseTile(
                    ta = phrase.textTa,
                    en = phrase.textEn,
                    critical = phrase.critical,
                    confirmLabel = confirmLabel,
                    onClick = { onTapPhrase(phrase.id) },
                )
            }
        }
    }
}

@Composable
private fun DwellPhraseTile(
    phrase: Phrase,
    confirmLabel: String,
    dwellMs: Long,
    onClick: () -> Unit,
) {
    val colors = PuriyumTheme.colors
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = TouchTarget.boardTile)
                .dwellClickable(enabled = true, dwellMs = dwellMs, onClick = onClick),
        shape = PuriyumTheme.shapes.card,
        color = colors.surface,
        border = BorderStroke(if (phrase.critical) 2.dp else 1.dp, if (phrase.critical) colors.red else colors.line),
    ) {
        Column(Modifier.padding(Spacing.s12), verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DwellGlyphBadge(phrase.textTa, phrase.critical)
                Box(Modifier.weight(1f))
                if (phrase.critical) TagPill(TagKind.MEDICINE, confirmLabel)
            }
            PuriyumText(phrase.textTa, style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold))
            PuriyumText(phrase.textEn, style = PuriyumTheme.typography.bodyEn, color = colors.inkMuted)
        }
    }
}

@Composable
private fun DwellGlyphBadge(
    textTa: String,
    critical: Boolean,
) {
    val colors = PuriyumTheme.colors
    Box(
        modifier =
            Modifier
                .defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
                .clearAndSetSemantics { }
                .background(if (critical) colors.redSoft else colors.yellowSoft, PuriyumTheme.shapes.round),
        contentAlignment = Alignment.Center,
    ) {
        PuriyumText(
            phraseGlyph(textTa),
            style = PuriyumTheme.typography.label,
            color = if (critical) colors.red else colors.yellowInk,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

private const val GRID_COLUMNS = 2

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
internal fun BoardScreenPreview() {
    PuriyumTheme {
        val water =
            Phrase(
                id = PhraseId("needs.water"),
                textTa = "தண்ணீர் வேணும்",
                textEn = "I need water",
                spokenTa = "தண்ணீர் வேணும்",
                spokenEn = "I need water",
                categoryId = "needs",
                critical = false,
                source = PhraseSource.SEED,
                familyWordLabel = null,
                active = true,
                hasFamilyVoice = false,
                createdAt = 0L,
                usageCount = 3,
            )
        val bp =
            water.copy(
                id = PhraseId("health.bp_tablet"),
                textTa = "BP மாத்திரை வேணும்",
                textEn = "My BP tablet",
                categoryId = "health",
                critical = true,
            )
        BoardScreen(
            state = BoardUiState(phrases = persistentListOf(water, bp)),
            onEvent = {},
            onOpenCaregiverPin = {},
            onBottomNav = {},
        )
    }
}
