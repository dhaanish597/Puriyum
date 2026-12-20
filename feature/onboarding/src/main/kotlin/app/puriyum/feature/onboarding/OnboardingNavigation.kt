package app.puriyum.feature.onboarding

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import app.puriyum.core.ui.navigation.ChoosePhrases
import app.puriyum.core.ui.navigation.Consent
import app.puriyum.core.ui.navigation.Learning
import app.puriyum.core.ui.navigation.QuickTest
import app.puriyum.core.ui.navigation.Record
import app.puriyum.core.ui.navigation.Welcome
import app.puriyum.feature.onboarding.choose.ChoosePhrasesRoute
import app.puriyum.feature.onboarding.consent.ConsentRoute
import app.puriyum.feature.onboarding.learning.LearningRoute
import app.puriyum.feature.onboarding.quicktest.QuickTestRoute
import app.puriyum.feature.onboarding.record.RecordRoute
import app.puriyum.feature.onboarding.welcome.WelcomeRoute

/** Registers all onboarding destinations (screens 01 to 05 and QuickTest) on the app [NavGraphBuilder]. */
public fun NavGraphBuilder.onboardingGraph(
    navController: NavController,
    onFinished: () -> Unit,
    onOpenImport: () -> Unit,
) {
    val popBack: () -> Unit = { navController.popBackStack() }
    composable<Welcome> {
        WelcomeRoute(
            onNavigateToConsent = { navController.navigate(Consent) },
            onNavigateToImport = onOpenImport,
        )
    }
    composable<Consent> {
        ConsentRoute(onNavigateToChoosePhrases = { navController.navigate(ChoosePhrases) }, onNavigateBack = popBack)
    }
    composable<ChoosePhrases> {
        ChoosePhrasesRoute(
            onNavigateToRecord = { index -> navController.navigate(Record(phraseIndex = index)) },
            onNavigateBack = popBack,
        )
    }
    composable<Record> {
        RecordRoute(onNavigateToLearning = { navController.navigate(Learning) }, onNavigateBack = popBack)
    }
    composable<Learning> {
        LearningRoute(
            onNavigateToQuickTest = { navController.navigate(QuickTest) },
            onNavigateToRecord = { navController.navigate(Record(phraseIndex = 0)) { popUpTo<ChoosePhrases>() } },
            onNavigateBack = popBack,
        )
    }
    composable<QuickTest> {
        QuickTestRoute(onNavigateToSpeak = onFinished, onNavigateBack = popBack)
    }
}
