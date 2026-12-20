package app.puriyum.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.puriyum.core.data.settings.DataStoreSettingsRepository
import app.puriyum.core.data.settings.Settings
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DataStoreSettingsRepositoryTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun nanSpeechRateFallsBackToDefault() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val storeFile = File(temp.newFolder(), "settings.preferences_pb")
            val dataStore = PreferenceDataStoreFactory.create(scope = TestScope(dispatcher)) { storeFile }
            val repo = DataStoreSettingsRepository(dataStore)

            repo.setSpeechRate(Float.NaN)

            assertThat(repo.settings.first().speechRate).isEqualTo(Settings.DEFAULT_SPEECH_RATE)
        }
}
