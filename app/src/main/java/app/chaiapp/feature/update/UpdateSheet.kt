package app.chaiapp.feature.update

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.chaiapp.R
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.Scene
import app.chaiapp.core.ui.StateSheet
import kotlin.math.roundToInt

/** Строка настроек справа: что известно о новой версии. */
@Composable
fun updateValue(state: UpdateState): String? = when (state) {
    UpdateState.Idle -> stringResource(R.string.update_check)
    UpdateState.Checking -> stringResource(R.string.update_checking)
    UpdateState.Latest -> stringResource(R.string.update_latest)
    UpdateState.NoNet -> stringResource(R.string.update_no_net)
    else -> state.found?.let { stringResource(R.string.update_found, it.version) }
}

/** Шторка обновления: предложение, загрузка, установка, неудача. */
@Composable
fun ColumnScope.UpdateSheet(state: UpdateState, onDownload: () -> Unit, onInstall: () -> Unit, onClose: () -> Unit) {
    val release = state.found ?: return
    val title = stringResource(R.string.update_title, release.version)
    val later = stringResource(R.string.update_later)
    when (state) {
        is UpdateState.Loading -> {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Scene(title, stringResource(R.string.update_loading, state.part))
                ChaiButton(later, onClose, Modifier.fillMaxWidth(), ChaiButtonKind.Second)
            }
        }
        is UpdateState.Ready -> StateSheet(null, title, stringResource(R.string.update_ready), stringResource(R.string.update_install), onInstall, later, onClose)
        is UpdateState.Failed -> StateSheet(
            null, stringResource(R.string.update_failed), stringResource(R.string.update_failed_text),
            stringResource(R.string.update_retry), onDownload, later, onClose,
        )
        else -> {
            val megabytes = (release.size / 1_048_576.0).roundToInt().coerceAtLeast(1)
            StateSheet(null, title, stringResource(R.string.update_text, megabytes), stringResource(R.string.update_get), onDownload, later, onClose)
        }
    }
}
