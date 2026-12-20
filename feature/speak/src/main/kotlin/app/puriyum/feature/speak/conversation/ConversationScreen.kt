package app.puriyum.feature.speak.conversation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.puriyum.core.designsystem.components.PrimaryButton
import app.puriyum.core.designsystem.components.PrimaryButtonVariant
import app.puriyum.core.designsystem.components.SecondaryButton
import app.puriyum.core.designsystem.components.Waveform
import app.puriyum.core.designsystem.theme.PuriyumText
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.core.designsystem.theme.Spacing
import app.puriyum.core.designsystem.theme.TouchTarget
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.speech.CaptionAvailability
import app.puriyum.core.ui.input.ClickEvent
import app.puriyum.feature.speak.R
import app.puriyum.feature.speak.SpeakConstants
import kotlinx.collections.immutable.persistentListOf

/** Stateful entry point for Conversation (screen 09). Stops captions on ON_STOP. */
@Composable
public fun ConversationRoute(
    onNavigateToSpeak: () -> Unit,
    viewModel: ConversationViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.onEvent(ConversationUiEvent.ResumeCaptions)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onEvent(ConversationUiEvent.PauseCaptions)
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ConversationUiEffect.NavigateToSpeak -> onNavigateToSpeak()
                ConversationUiEffect.HapticConfirm -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }
    ConversationScreen(state = state, onEvent = viewModel::onEvent)
}

/** Stateless UI for Conversation (screen 09). */
@Composable
public fun ConversationScreen(
    state: ConversationUiState,
    onEvent: (ConversationUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.showThemMode && state.primaryPhrase != null) {
        ShowThemOverlay(
            phrase = state.primaryPhrase,
            isRotated = state.isRotated,
            onRotate = { onEvent(ConversationUiEvent.ToggleRotate) },
            onBackToChat = { onEvent(ConversationUiEvent.SetShowThem(false)) },
            modifier = modifier,
        )
    } else {
        ConversationChatContent(state = state, onEvent = onEvent, modifier = modifier)
    }
}

@Composable
private fun ConversationChatContent(
    state: ConversationUiState,
    onEvent: (ConversationUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = PuriyumTheme.colors.bg) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenTop),
            verticalArrangement = Arrangement.spacedBy(Spacing.s12),
        ) {
            ConversationHeader(onBack = { onEvent(ConversationUiEvent.SpeakAgain) })
            state.primaryPhrase?.let { phrase ->
                ForPersonCard(phrase = phrase, onShowThem = { onEvent(ConversationUiEvent.SetShowThem(true)) })
            }
            ConversationMessageList(state = state, modifier = Modifier.weight(1f).fillMaxWidth())
            CaptionStatusCard(state = state, onToggleHelp = { onEvent(ConversationUiEvent.ToggleCaptionHelp) })
            QuickReplyBar(
                replies = state.quickReplies,
                onTapReply = { id -> onEvent(ConversationUiEvent.TapQuickReply(id, ClickEvent)) },
            )
            PrimaryButton(
                text = stringResource(R.string.speak_conv_speak_again),
                onClick = { onEvent(ConversationUiEvent.SpeakAgain) },
                modifier = Modifier.fillMaxWidth(),
                variant = PrimaryButtonVariant.YELLOW,
            )
        }
    }
}

@Composable
private fun ConversationMessageList(
    state: ConversationUiState,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        items(state.messages, key = { it.id }) { message ->
            MessageBubble(message = message)
        }
        if (state.partialCaption.isNotBlank()) {
            item(key = "partial") {
                MessageBubble(ConversationMessage("partial", isFromUser = false, textTa = state.partialCaption))
            }
        }
    }
}

@Composable
private fun ConversationHeader(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(TouchTarget.minimum)) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.speak_back_cd),
            )
        }
        Column {
            PuriyumText(stringResource(R.string.speak_conv_title), style = PuriyumTheme.typography.heading)
            PuriyumText(
                stringResource(R.string.speak_conv_sub),
                style = PuriyumTheme.typography.label,
                color = PuriyumTheme.colors.inkMuted,
            )
        }
    }
}

@Composable
private fun ForPersonCard(
    phrase: Phrase,
    onShowThem: () -> Unit,
) {
    val colors = PuriyumTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PuriyumTheme.shapes.card,
        color = colors.yellowSoft,
        border = BorderStroke(1.dp, colors.ink),
    ) {
        Column(modifier = Modifier.padding(Spacing.s16), verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PuriyumText(
                    stringResource(R.string.speak_conv_for_person),
                    style = PuriyumTheme.typography.tag,
                    color = colors.yellowInk,
                    modifier = Modifier.weight(1f),
                )
                ShowThemButton(onClick = onShowThem)
            }
            PuriyumText(phrase.textTa, style = PuriyumTheme.typography.phraseTa, color = colors.ink)
            PuriyumText(phrase.textEn, style = PuriyumTheme.typography.bodyEn, color = colors.ink)
        }
    }
}

@Composable
private fun ShowThemButton(onClick: () -> Unit) {
    val colors = PuriyumTheme.colors
    Surface(
        onClick = onClick,
        modifier = Modifier.heightIn(min = TouchTarget.minimum),
        shape = PuriyumTheme.shapes.pill,
        color = colors.ink,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = Spacing.s12, vertical = Spacing.s8),
            contentAlignment = Alignment.Center,
        ) {
            PuriyumText(
                stringResource(R.string.speak_conv_show_them),
                style = PuriyumTheme.typography.label,
                color = colors.surface,
            )
        }
    }
}

@Composable
private fun MessageBubble(message: ConversationMessage) {
    val colors = PuriyumTheme.colors
    val shape =
        if (message.isFromUser) {
            RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp)
        } else {
            RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
        }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isFromUser) Arrangement.End else Arrangement.Start,
    ) {
        MessageBubbleCard(
            message = message,
            shape = shape,
            container = if (message.isFromUser) colors.surface else colors.greenSoft,
            borderColor = if (message.isFromUser) colors.line else colors.green,
        )
    }
}

@Composable
private fun MessageBubbleCard(
    message: ConversationMessage,
    shape: RoundedCornerShape,
    container: androidx.compose.ui.graphics.Color,
    borderColor: androidx.compose.ui.graphics.Color,
) {
    val colors = PuriyumTheme.colors
    val label =
        stringResource(
            if (message.isFromUser) R.string.speak_conv_you_confirmed else R.string.speak_conv_them_caption,
        )
    Surface(
        modifier = Modifier.fillMaxWidth(BUBBLE_WIDTH_FRACTION),
        shape = shape,
        color = container,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(Spacing.s12), verticalArrangement = Arrangement.spacedBy(Spacing.s4)) {
            PuriyumText(
                label,
                style = PuriyumTheme.typography.tag,
                color = if (message.isFromUser) colors.inkSubtle else colors.greenInk,
            )
            PuriyumText(message.textTa, style = PuriyumTheme.typography.body, color = colors.ink)
            message.textEn?.let { en ->
                PuriyumText(en, style = PuriyumTheme.typography.bodyEn, color = colors.inkMuted)
            }
        }
    }
}

@Composable
private fun CaptionStatusCard(
    state: ConversationUiState,
    onToggleHelp: () -> Unit,
) {
    when (state.captionAvailability) {
        CaptionAvailability.READY -> {
            CaptionListeningBanner(isListening = state.isListeningCaptions)
        }

        CaptionAvailability.MODEL_MISSING,
        CaptionAvailability.UNAVAILABLE,
        -> {
            CaptionUnavailableCard(
                modelMissing = state.captionAvailability == CaptionAvailability.MODEL_MISSING,
                showHelp = state.showCaptionHelp,
                onToggleHelp = onToggleHelp,
            )
        }

        CaptionAvailability.CHECKING -> {
            // Wait for the caption engine availability check to finish.
        }
    }
}

@Composable
private fun CaptionListeningBanner(isListening: Boolean) {
    val colors = PuriyumTheme.colors
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(colors.greenSoft, PuriyumTheme.shapes.pill)
                .padding(horizontal = Spacing.s16, vertical = Spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s8),
    ) {
        Waveform(
            levels =
                List(SpeakConstants.MINI_WAVEFORM_BAR_COUNT) { index ->
                    if (isListening) miniWaveLevel(index) else 0f
                },
            color = colors.green,
            height = 18.dp,
            barWidth = 3.dp,
            barGap = 2.dp,
        )
        PuriyumText(
            stringResource(R.string.speak_conv_listening_them),
            style = PuriyumTheme.typography.label,
            color = colors.greenInk,
        )
    }
}

@Composable
private fun CaptionUnavailableCard(
    modelMissing: Boolean,
    showHelp: Boolean,
    onToggleHelp: () -> Unit,
) {
    val colors = PuriyumTheme.colors
    val messageRes = if (modelMissing) R.string.speak_conv_caption_missing else R.string.speak_conv_caption_unavailable
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PuriyumTheme.shapes.button,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.line),
    ) {
        Column(modifier = Modifier.padding(Spacing.s12), verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
            PuriyumText(stringResource(messageRes), style = PuriyumTheme.typography.label, color = colors.inkMuted)
            if (showHelp) {
                PuriyumText(
                    stringResource(R.string.speak_conv_caption_help),
                    style = PuriyumTheme.typography.bodyEn,
                    color = colors.ink,
                )
            }
            SecondaryButton(
                text = stringResource(R.string.speak_conv_caption_how_to),
                onClick = onToggleHelp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun QuickReplyBar(
    replies: List<Phrase>,
    onTapReply: (PhraseId) -> Unit,
) {
    val colors = PuriyumTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s8)) {
        PuriyumText(
            stringResource(R.string.speak_conv_quick_reply_title),
            style = PuriyumTheme.typography.label,
            color = colors.inkSubtle,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s8)) {
            items(replies, key = { it.id.value }) { reply ->
                Surface(
                    onClick = { onTapReply(reply.id) },
                    modifier = Modifier.heightIn(min = TouchTarget.minimum),
                    shape = PuriyumTheme.shapes.button,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.lineStrong),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = Spacing.s16, vertical = Spacing.s8),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PuriyumText(
                            stringResource(quickReplyTaRes(reply.id.value)),
                            style = PuriyumTheme.typography.body.copy(fontWeight = FontWeight.Bold),
                            color = colors.ink,
                        )
                        PuriyumText(
                            stringResource(quickReplyEnRes(reply.id.value)),
                            style = PuriyumTheme.typography.bodyEn,
                            color = colors.inkMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShowThemOverlay(
    phrase: Phrase,
    isRotated: Boolean,
    onRotate: () -> Unit,
    onBackToChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PuriyumTheme.colors
    Surface(modifier = modifier.fillMaxSize(), color = colors.yellowSoft) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.screenTop),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onRotate, modifier = Modifier.size(TouchTarget.minimum)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.RotateRight,
                        contentDescription = stringResource(R.string.speak_conv_rotate_cd),
                        tint = colors.ink,
                    )
                }
            }
            ShowThemText(phrase = phrase, isRotated = isRotated, modifier = Modifier.weight(1f).fillMaxWidth())
            PrimaryButton(
                text = stringResource(R.string.speak_conv_back_to_chat),
                onClick = onBackToChat,
                modifier = Modifier.fillMaxWidth(),
                variant = PrimaryButtonVariant.INK,
            )
        }
    }
}

@Composable
private fun ShowThemText(
    phrase: Phrase,
    isRotated: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = PuriyumTheme.colors
    val rotation = if (isRotated) SpeakConstants.ROTATION_UPSIDE_DOWN else SpeakConstants.ROTATION_NORMAL
    Column(
        modifier = modifier.graphicsLayer { rotationZ = rotation },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PuriyumText(
            phrase.textTa,
            style = PuriyumTheme.typography.display,
            color = colors.ink,
            textAlign = TextAlign.Center,
        )
        PuriyumText(
            phrase.textEn,
            style = PuriyumTheme.typography.title.copy(fontWeight = FontWeight.SemiBold),
            color = colors.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.s16),
        )
    }
}

private const val BUBBLE_WIDTH_FRACTION = 0.88f
private const val WAVE_PERIOD = 4

private fun miniWaveLevel(index: Int): Float = ((index % WAVE_PERIOD) + 1) / WAVE_PERIOD.toFloat()

private fun quickReplyTaRes(id: String): Int =
    when (id) {
        "quick_reply.yes" -> R.string.speak_conv_quick_yes_ta
        "quick_reply.no" -> R.string.speak_conv_quick_no_ta
        "quick_reply.wait" -> R.string.speak_conv_quick_wait_ta
        else -> R.string.speak_conv_quick_thanks_ta
    }

private fun quickReplyEnRes(id: String): Int =
    when (id) {
        "quick_reply.yes" -> R.string.speak_conv_quick_yes_en
        "quick_reply.no" -> R.string.speak_conv_quick_no_en
        "quick_reply.wait" -> R.string.speak_conv_quick_wait_en
        else -> R.string.speak_conv_quick_thanks_en
    }

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
internal fun ConversationScreenPreview() {
    PuriyumTheme {
        val sample =
            Phrase(
                id = PhraseId("health.bp_tablet"),
                textTa = "எனக்கு BP மாத்திரை வேணும்",
                textEn = "I need my BP tablet",
                spokenTa = "எனக்கு BP மாத்திரை வேணும்",
                spokenEn = "I need my BP tablet",
                categoryId = "health",
                critical = true,
                source = PhraseSource.SEED,
                familyWordLabel = null,
                active = true,
                hasFamilyVoice = false,
                createdAt = 0L,
                usageCount = 1,
            )
        ConversationScreen(
            state =
                ConversationUiState(
                    primaryPhrase = sample,
                    messages =
                        persistentListOf(
                            ConversationMessage("1", true, sample.textTa, sample.textEn),
                        ),
                    captionAvailability = CaptionAvailability.MODEL_MISSING,
                ),
            onEvent = {},
        )
    }
}
