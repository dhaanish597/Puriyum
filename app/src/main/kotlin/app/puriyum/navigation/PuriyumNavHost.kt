package app.puriyum.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.ui.navigation.Board
import app.puriyum.core.ui.navigation.CaregiverPin
import app.puriyum.core.ui.navigation.History
import app.puriyum.core.ui.navigation.ImportModel
import app.puriyum.core.ui.navigation.MedicineCheck
import app.puriyum.core.ui.navigation.Privacy
import app.puriyum.core.ui.navigation.Speak
import app.puriyum.core.ui.navigation.Welcome
import app.puriyum.feature.care.careGraph
import app.puriyum.feature.onboarding.onboardingGraph
import app.puriyum.feature.speak.speakGraph

/** Maps persisted [OnboardingStep] to the initial navigation destination. */
internal fun resolveStartDestination(step: OnboardingStep): Any =
    if (step == OnboardingStep.DONE) Speak else Welcome

/** App navigation graph wiring onboarding, speak, and care feature graphs. */
@Composable
internal fun PuriyumNavHost(
    startDestination: Any,
    onRestartAfterWipe: () -> Unit,
) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = startDestination) {
        onboardingGraph(
            navController = navController,
            onFinished = {
                navController.navigate(Speak) {
                    popUpTo(0) { inclusive = true }
                    launchSingleTop = true
                }
            },
            onOpenImport = { navController.navigate(ImportModel) { launchSingleTop = true } },
        )
        speakGraph(
            navController = navController,
            onOpenHistory = { navController.navigate(History) { launchSingleTop = true } },
            onOpenPrivacy = { navController.navigate(Privacy) { launchSingleTop = true } },
            onOpenCaregiverPin = { navController.navigate(CaregiverPin) { launchSingleTop = true } },
        )
        careGraph(
            navController = navController,
            onOpenSpeak = { navigateToSpeakRoot(navController) },
            onOpenBoard = {
                navController.navigate(Board) {
                    popUpTo<Speak>()
                    launchSingleTop = true
                }
            },
            onOpenWelcomeAfterWipe = onRestartAfterWipe,
            onOpenMedicineCheck = { phraseId, source ->
                navController.navigate(MedicineCheck(phraseId = phraseId.value, source = source))
            },
        )
    }
}

private fun navigateToSpeakRoot(navController: NavController) {
    if (!navController.popBackStack<Speak>(inclusive = false)) {
        navController.navigate(Speak) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    }
}
