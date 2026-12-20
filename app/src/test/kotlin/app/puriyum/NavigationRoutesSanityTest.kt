package app.puriyum

import app.puriyum.core.data.settings.OnboardingStep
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
import app.puriyum.navigation.resolveStartDestination
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Sanity checks for app navigation routes and start-destination selection. */
class NavigationRoutesSanityTest {
    @Test
    fun allRouteClassesAreDistinct() {
        val routes =
            listOf(
                Welcome::class,
                Consent::class,
                ChoosePhrases::class,
                Record::class,
                Learning::class,
                QuickTest::class,
                ImportModel::class,
                Speak::class,
                DidYouMean::class,
                MedicineCheck::class,
                NotSure::class,
                Conversation::class,
                Board::class,
                History::class,
                Privacy::class,
                CaregiverPin::class,
                Caregiver::class,
                TeachPhrase::class,
                OnDeviceAi::class,
            )

        assertThat(routes.distinct()).hasSize(routes.size)
        assertThat(routes).hasSize(19)
    }

    @Test
    fun startDestinationIsSpeakOnlyWhenOnboardingDone() {
        for (step in OnboardingStep.entries) {
            val expected = if (step == OnboardingStep.DONE) Speak else Welcome
            assertThat(resolveStartDestination(step)).isEqualTo(expected)
        }
    }
}
