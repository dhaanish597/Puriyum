package app.puriyum.feature.care

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.Source
import app.puriyum.core.ui.navigation.Caregiver
import app.puriyum.core.ui.navigation.CaregiverPin
import app.puriyum.core.ui.navigation.History
import app.puriyum.core.ui.navigation.ImportModel
import app.puriyum.core.ui.navigation.OnDeviceAi
import app.puriyum.core.ui.navigation.Privacy
import app.puriyum.core.ui.navigation.TeachMode
import app.puriyum.core.ui.navigation.TeachPhrase
import app.puriyum.feature.care.caregiver.CaregiverNavigator
import app.puriyum.feature.care.caregiver.CaregiverRoute
import app.puriyum.feature.care.history.HistoryNavigator
import app.puriyum.feature.care.history.HistoryRoute
import app.puriyum.feature.care.importmodel.ImportModelRoute
import app.puriyum.feature.care.ondeviceai.OnDeviceAiRoute
import app.puriyum.feature.care.pin.CaregiverPinRoute
import app.puriyum.feature.care.privacy.PrivacyNavigator
import app.puriyum.feature.care.privacy.PrivacyRoute
import app.puriyum.feature.care.teach.TeachPhraseRoute

/**
 * Registers all Care destinations (screens 12, 13, 14, CaregiverPin, TeachPhrase, ImportModel,
 * OnDeviceAi) on the app [NavGraphBuilder].
 */
public fun NavGraphBuilder.careGraph(
    navController: NavController,
    onOpenSpeak: () -> Unit,
    onOpenBoard: () -> Unit,
    onOpenWelcomeAfterWipe: () -> Unit,
    onOpenMedicineCheck: (PhraseId, Source) -> Unit,
) {
    registerCaregiverFlow(navController)
    registerHistoryAndPrivacy(navController, onOpenSpeak, onOpenBoard, onOpenWelcomeAfterWipe, onOpenMedicineCheck)
    composable<ImportModel> { ImportModelRoute(onBack = { navController.popBackStack() }, onImported = onOpenSpeak) }
    composable<OnDeviceAi> { OnDeviceAiRoute(onBack = { navController.popBackStack() }) }
}

private fun NavGraphBuilder.registerCaregiverFlow(navController: NavController) {
    composable<CaregiverPin> {
        CaregiverPinRoute(
            onUnlocked = {
                navController.navigate(Caregiver) { popUpTo<CaregiverPin> { inclusive = true } }
            },
            onOpenPrivacy = { navController.navigate(Privacy) { launchSingleTop = true } },
            onBack = { navController.popBackStack() },
        )
    }
    composable<Caregiver> {
        CaregiverRoute(
            navigator =
                CaregiverNavigator(
                    onBack = { navController.popBackStack() },
                    onTeachNewPhrase = { navController.navigate(TeachPhrase(TeachMode.NEW, null)) },
                    onAddFamilyWord = { navController.navigate(TeachPhrase(TeachMode.FAMILY_WORD, null)) },
                    onRerecordPhrase = { id -> navController.navigate(TeachPhrase(TeachMode.RERECORD, id.value)) },
                ),
        )
    }
    composable<TeachPhrase> {
        TeachPhraseRoute(
            onBack = { navController.popBackStack() },
            onDone = { navController.popBackStack<Caregiver>(inclusive = false) },
        )
    }
}

private fun NavGraphBuilder.registerHistoryAndPrivacy(
    navController: NavController,
    onOpenSpeak: () -> Unit,
    onOpenBoard: () -> Unit,
    onOpenWelcomeAfterWipe: () -> Unit,
    onOpenMedicineCheck: (PhraseId, Source) -> Unit,
) {
    composable<History> {
        HistoryRoute(
            navigator =
                HistoryNavigator(
                    onOpenSpeak = onOpenSpeak,
                    onOpenBoard = onOpenBoard,
                    onOpenPrivacy = { navController.navigate(Privacy) { launchSingleTop = true } },
                    onOpenMedicineCheck = onOpenMedicineCheck,
                ),
        )
    }
    composable<Privacy> {
        PrivacyRoute(
            navigator =
                PrivacyNavigator(
                    onOpenSpeak = onOpenSpeak,
                    onOpenBoard = onOpenBoard,
                    onOpenHistory = { navController.navigate(History) { launchSingleTop = true } },
                    onOpenCaregiverPin = { navController.navigate(CaregiverPin) { launchSingleTop = true } },
                    onOpenImportModel = { navController.navigate(ImportModel) { launchSingleTop = true } },
                    onOpenOnDeviceAi = { navController.navigate(OnDeviceAi) { launchSingleTop = true } },
                    onOpenWelcomeAfterWipe = onOpenWelcomeAfterWipe,
                ),
        )
    }
}
