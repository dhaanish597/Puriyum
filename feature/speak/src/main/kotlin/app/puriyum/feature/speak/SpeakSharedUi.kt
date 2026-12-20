package app.puriyum.feature.speak

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.puriyum.core.designsystem.components.BottomNavLabels

/** Builds translated labels for the four home bottom navigation tabs. */
@Composable
internal fun speakBottomNavLabels(): BottomNavLabels =
    BottomNavLabels(
        speak = stringResource(R.string.speak_nav_speak),
        phrases = stringResource(R.string.speak_nav_phrases),
        history = stringResource(R.string.speak_nav_history),
        privacy = stringResource(R.string.speak_nav_privacy),
    )
