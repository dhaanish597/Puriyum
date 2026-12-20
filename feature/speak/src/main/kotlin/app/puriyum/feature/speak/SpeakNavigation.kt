package app.puriyum.feature.speak

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import app.puriyum.core.ui.navigation.Board
import app.puriyum.core.ui.navigation.Conversation
import app.puriyum.core.ui.navigation.DidYouMean
import app.puriyum.core.ui.navigation.MedicineCheck
import app.puriyum.core.ui.navigation.NotSure
import app.puriyum.core.ui.navigation.Speak
import app.puriyum.feature.speak.board.BoardRoute
import app.puriyum.feature.speak.conversation.ConversationRoute
import app.puriyum.feature.speak.didyoumean.DidYouMeanRoute
import app.puriyum.feature.speak.home.SpeakRoute
import app.puriyum.feature.speak.medicinecheck.MedicineCheckRoute
import app.puriyum.feature.speak.notsure.NotSureRoute

/**
 * Registers all Speak destinations (screens 06 to 11) on the app [NavGraphBuilder].
 *
 * Cross-feature destinations (History, Privacy, CaregiverPin) are invoked via callbacks so feature
 * modules never depend on each other (source of truth section 9.2).
 */
public fun NavGraphBuilder.speakGraph(
    navController: NavController,
    onOpenHistory: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenCaregiverPin: () -> Unit,
) {
    val returnToSpeak: () -> Unit = { navController.popBackStack<Speak>(inclusive = false) }
    val toMedicineCheck: (app.puriyum.core.model.PhraseId, app.puriyum.core.model.Source) -> Unit = { id, source ->
        navController.navigate(MedicineCheck(phraseId = id.value, source = source))
    }
    val toConversation: (app.puriyum.core.model.PhraseId) -> Unit = { id ->
        navController.navigate(Conversation(phraseId = id.value)) { popUpTo<Speak>() }
    }
    val toBoard: () -> Unit = {
        navController.navigate(Board) {
            popUpTo<Speak>()
            launchSingleTop = true
        }
    }
    registerSpeakHomeAndBoard(
        navController,
        toMedicineCheck,
        toConversation,
        toBoard,
        onOpenHistory,
        onOpenPrivacy,
        onOpenCaregiverPin,
    )
    composable<DidYouMean> {
        DidYouMeanRoute(toMedicineCheck, toConversation, returnToSpeak)
    }
    composable<MedicineCheck> {
        MedicineCheckRoute(toConversation, onNavigateBack = { navController.popBackStack() })
    }
    composable<NotSure> {
        NotSureRoute(onNavigateToSpeak = returnToSpeak, onNavigateToBoard = toBoard)
    }
    composable<Conversation> {
        ConversationRoute(onNavigateToSpeak = returnToSpeak)
    }
}

@Suppress("LongParameterList")
private fun NavGraphBuilder.registerSpeakHomeAndBoard(
    navController: NavController,
    toMedicineCheck: (app.puriyum.core.model.PhraseId, app.puriyum.core.model.Source) -> Unit,
    toConversation: (app.puriyum.core.model.PhraseId) -> Unit,
    toBoard: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenCaregiverPin: () -> Unit,
) {
    val navigator =
        app.puriyum.feature.speak.home.SpeakNavigator(
            onNavigateToDidYouMean = { id -> navController.navigate(DidYouMean(utteranceId = id)) },
            onNavigateToNotSure = { id -> navController.navigate(NotSure(utteranceId = id)) },
            onNavigateToMedicineCheck = toMedicineCheck,
            onNavigateToConversation = toConversation,
            onNavigateToBoard = toBoard,
            onNavigateToHistory = onOpenHistory,
            onNavigateToPrivacy = onOpenPrivacy,
            onNavigateToCaregiverPin = onOpenCaregiverPin,
        )
    composable<Speak> { SpeakRoute(navigator = navigator) }
    composable<Board> {
        BoardRoute(
            onNavigateToSpeak = { navController.popBackStack<Speak>(inclusive = false) },
            onNavigateToMedicineCheck = toMedicineCheck,
            onNavigateToHistory = onOpenHistory,
            onNavigateToPrivacy = onOpenPrivacy,
            onNavigateToCaregiverPin = onOpenCaregiverPin,
        )
    }
}
