package app.chaiapp.feature.stand

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import app.chaiapp.ChaiApplication
import app.chaiapp.PROBE
import app.chaiapp.R
import app.chaiapp.close
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.secure.KeyVault
import app.chaiapp.core.ui.LocalSnack
import app.chaiapp.feature.ai.AiGate
import app.chaiapp.feature.brew.brewing
import app.chaiapp.open
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun StandRoute(nav: NavHostController) {
    val app = LocalContext.current.applicationContext as ChaiApplication
    val snack = LocalSnack.current
    val done = stringResource(R.string.stand_done)
    fun replace(teas: List<TeaFull>, brews: List<Pair<Int, Brew>> = emptyList(), toad: Int = 0) {
        app.brewing.drop()
        app.background.launch { app.repository.replaceAll(teas, brews, toad) }
        nav.close()
        snack.show(done)
    }
    val context = LocalContext.current
    val resources = LocalResources.current
    // Прогон живёт в приложении, а не на экране: за каждый запрос уже заплачено
    val control by ControlState.text.collectAsStateWithLifecycle()
    StandScreen(
        control = control?.let { (step, all) -> resources.getString(R.string.stand_control_step, step, all) },
        onControl = {
            app.background.launch {
                if (control != null) return@launch
                val key = withContext(Dispatchers.IO) { KeyVault(app).load(app.ai.service.id) }
                if (key == null || app.ai.gate() != AiGate.Open) {
                    withContext(Dispatchers.Main) { snack.show(resources.getString(R.string.nokey_title)) }
                    return@launch
                }
                try {
                    val report = ControlRun(app.ai, key, app.repository).run { step, all -> ControlState.text.value = step to all }
                    withContext(Dispatchers.Main) {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report)
                        runCatching { context.startActivity(Intent.createChooser(send, null)) }
                    }
                } finally {
                    ControlState.text.value = null
                }
            }
        },
        onFill = { System.currentTimeMillis().let { replace(Samples.teas(it), Samples.brews(it), Samples.TOAD) } },
        onMany = { replace(Samples.many(System.currentTimeMillis())) },
        onClear = { replace(emptyList()) },
        onProbes = { nav.open(PROBE) },
    )
}

/** Ход контрольного набора: какой запрос из скольких. */
private object ControlState {
    val text = MutableStateFlow<Pair<Int, Int>?>(null)
}
