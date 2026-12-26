package app.chaiapp.feature.stand

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.chaiapp.R
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.RowsOnlyPadding
import app.chaiapp.core.ui.ScreenTitle
import app.chaiapp.core.ui.paper

/** Экран для проверок. Виден только в пробной сборке. */
@Composable
fun StandScreen(onFill: () -> Unit, onMany: () -> Unit, onClear: () -> Unit, onProbes: () -> Unit, control: String? = null, onControl: () -> Unit = {}) {
    Box(Modifier.fillMaxSize().paper()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = ChaiSize.contentMax)
                .padding(ChaiSpace.s4),
            verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
        ) {
            ScreenTitle(stringResource(R.string.stand_title))
            Text(stringResource(R.string.stand_text), style = ChaiType.body, color = ChaiColors.inkSoft)
            ChaiCard(padding = RowsOnlyPadding) {
                ChaiRow(stringResource(R.string.stand_fill), first = true, onClick = onFill)
                ChaiRow(stringResource(R.string.stand_many), onClick = onMany)
                ChaiRow(stringResource(R.string.open_probes), onClick = onProbes)
                ChaiRow(stringResource(R.string.stand_control), caption = control ?: stringResource(R.string.stand_control_note), onClick = onControl)
                ChaiRow(stringResource(R.string.stand_clear), danger = true, onClick = onClear)
            }
        }
    }
}
