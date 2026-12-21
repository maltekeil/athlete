package malteish.athlete

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import malteish.athlete.ui.AppTheme
import malteish.athlete.ui.AthleteTheme

/** The system permissions UI can display this explanation without opening the training log. */
class HealthPrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val theme = AppTheme.fromKey(getSharedPreferences("settings", MODE_PRIVATE).getString("theme", null))
        setContent {
            AthleteTheme(theme, onThemeChange = {}) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        Text(stringResource(R.string.hc_privacy_title), style = MaterialTheme.typography.headlineSmall)
                        Text(stringResource(R.string.hc_privacy))
                        Button(onClick = { finish() }) { Text(stringResource(R.string.hc_done)) }
                    }
                }
            }
        }
    }
}
