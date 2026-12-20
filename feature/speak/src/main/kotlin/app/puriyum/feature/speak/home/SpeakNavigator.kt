package app.puriyum.feature.speak.home

import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.Source

/** Navigation callbacks consumed by [SpeakRoute]. */
public data class SpeakNavigator(
    val onNavigateToDidYouMean: (String) -> Unit,
    val onNavigateToNotSure: (String) -> Unit,
    val onNavigateToMedicineCheck: (PhraseId, Source) -> Unit,
    val onNavigateToConversation: (PhraseId) -> Unit,
    val onNavigateToBoard: () -> Unit,
    val onNavigateToHistory: () -> Unit,
    val onNavigateToPrivacy: () -> Unit,
    val onNavigateToCaregiverPin: () -> Unit,
)
