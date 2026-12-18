package app.puriyum

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.MaterialTheme
import app.puriyum.navigation.PuriyumNavHost
import dagger.hilt.android.AndroidEntryPoint

/**
 * The single activity. It extends [AppCompatActivity] so that
 * `AppCompatDelegate.setApplicationLocales` can switch between Tamil and English per app.
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                PuriyumNavHost()
            }
        }
    }
}
