package app.puriyum

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.designsystem.theme.PuriyumTheme
import app.puriyum.navigation.PuriyumNavHost
import app.puriyum.navigation.resolveStartDestination
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * The single activity. It extends [AppCompatActivity] so that
 * `AppCompatDelegate.setApplicationLocales` can switch between Tamil and English per app.
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject
    internal lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PuriyumTheme {
                val initialStep by produceState<OnboardingStep?>(initialValue = null) {
                    value = settingsRepository.settings.first().onboardingStep
                }
                val step = initialStep
                if (step == null) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = PuriyumTheme.colors.surface,
                    ) {}
                } else {
                    PuriyumNavHost(
                        startDestination = resolveStartDestination(step),
                        onRestartAfterWipe = ::restartToWelcome,
                    )
                }
            }
        }
    }

    private fun restartToWelcome() {
        val intent =
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
        startActivity(intent)
        finish()
    }
}
