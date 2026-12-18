package app.puriyum.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** Stand-in for a screen that a later milestone builds; it shows the route name from string resources. */
@Composable
internal fun PlaceholderScreen(
    @StringRes title: Int,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text = stringResource(title), style = MaterialTheme.typography.headlineMedium)
    }
}
