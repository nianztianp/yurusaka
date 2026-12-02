package io.github.nianztianp.yurusaka

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import io.github.nianztianp.yurusaka.core.search.SharedText
import io.github.nianztianp.yurusaka.data.update.UpdateManager
import io.github.nianztianp.yurusaka.ui.YurusakaNavHost
import io.github.nianztianp.yurusaka.ui.map.MapRequest
import io.github.nianztianp.yurusaka.ui.map.MapRequests
import io.github.nianztianp.yurusaka.ui.theme.YurusakaTheme
import io.github.nianztianp.yurusaka.ui.update.UpdatePrompt
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var updateManager: UpdateManager

    @Inject
    lateinit var mapRequests: MapRequests

    @Inject
    lateinit var settings: io.github.nianztianp.yurusaka.data.local.SettingsRepository

    /** Tells the navigation to go back to the map when a shared place name arrives while another screen is open. */
    private val showMap = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only for a fresh launch: after a rotation / recreation the same shared text must not be searched again.
        if (savedInstanceState == null) {
            handleSharedText(intent)
        }
        updateManager.start()
        enableEdgeToEdge()
        setContent {
            YurusakaTheme {
                YurusakaNavHost(
                    showMap = showMap,
                    // First start: the setup screen (API keys) once; 設定 → キーの取り方 opens it again later.
                    showSetup = androidx.compose.runtime.remember { settings.setupDone.filter { !it }.take(1).map { } },
                )
                UpdatePrompt()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSharedText(intent)
    }

    /**
     * Text shared to us from another app (share sheet) or selected text sent via the text-selection menu becomes a
     * search. Not replayed when the task is brought back from recents with its old intent.
     */
    private fun handleSharedText(intent: Intent) {
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val raw = when (intent.action) {
            Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
            else -> return
        }
        val query = SharedText.toQuery(raw)
        if (query == null) {
            Toast.makeText(this, R.string.share_no_text, Toast.LENGTH_LONG).show()
            return
        }
        mapRequests.post(MapRequest.SearchText(query))
        showMap.tryEmit(Unit)
    }
}
