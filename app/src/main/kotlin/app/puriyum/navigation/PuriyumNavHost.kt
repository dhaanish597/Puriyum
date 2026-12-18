package app.puriyum.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.puriyum.R
import app.puriyum.core.ui.navigation.Board
import app.puriyum.core.ui.navigation.Caregiver
import app.puriyum.core.ui.navigation.CaregiverPin
import app.puriyum.core.ui.navigation.ChoosePhrases
import app.puriyum.core.ui.navigation.Consent
import app.puriyum.core.ui.navigation.Conversation
import app.puriyum.core.ui.navigation.DidYouMean
import app.puriyum.core.ui.navigation.History
import app.puriyum.core.ui.navigation.ImportModel
import app.puriyum.core.ui.navigation.Learning
import app.puriyum.core.ui.navigation.MedicineCheck
import app.puriyum.core.ui.navigation.NotSure
import app.puriyum.core.ui.navigation.OnDeviceAi
import app.puriyum.core.ui.navigation.Privacy
import app.puriyum.core.ui.navigation.QuickTest
import app.puriyum.core.ui.navigation.Record
import app.puriyum.core.ui.navigation.Speak
import app.puriyum.core.ui.navigation.TeachPhrase
import app.puriyum.core.ui.navigation.Welcome

/** Navigation graph with the type-safe routes from source of truth 5.1; every destination is a placeholder. */
@Composable
internal fun PuriyumNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Welcome) {
        composable<Welcome> { PlaceholderScreen(R.string.route_welcome) }
        composable<Consent> { PlaceholderScreen(R.string.route_consent) }
        composable<ChoosePhrases> { PlaceholderScreen(R.string.route_choose_phrases) }
        composable<Record> { PlaceholderScreen(R.string.route_record) }
        composable<Learning> { PlaceholderScreen(R.string.route_learning) }
        composable<QuickTest> { PlaceholderScreen(R.string.route_quick_test) }
        composable<ImportModel> { PlaceholderScreen(R.string.route_import_model) }
        composable<Speak> { PlaceholderScreen(R.string.route_speak) }
        composable<DidYouMean> { PlaceholderScreen(R.string.route_did_you_mean) }
        composable<MedicineCheck> { PlaceholderScreen(R.string.route_medicine_check) }
        composable<NotSure> { PlaceholderScreen(R.string.route_not_sure) }
        composable<Conversation> { PlaceholderScreen(R.string.route_conversation) }
        composable<Board> { PlaceholderScreen(R.string.route_board) }
        composable<History> { PlaceholderScreen(R.string.route_history) }
        composable<Privacy> { PlaceholderScreen(R.string.route_privacy) }
        composable<CaregiverPin> { PlaceholderScreen(R.string.route_caregiver_pin) }
        composable<Caregiver> { PlaceholderScreen(R.string.route_caregiver) }
        composable<TeachPhrase> { PlaceholderScreen(R.string.route_teach_phrase) }
        composable<OnDeviceAi> { PlaceholderScreen(R.string.route_on_device_ai) }
    }
}
