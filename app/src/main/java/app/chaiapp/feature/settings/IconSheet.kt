package app.chaiapp.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import app.chaiapp.R
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.SheetTitle

/** Сколько значков в ряд: берётся первое число, при котором влезают все имена. */
private val COLUMNS = listOf(4, 2, 1)

/** Во сколько раз слой значка шире видимого круга (108 dp против 72 dp у Android). */
private const val LAYER = 1.5f

/** Питомец в кремовом кружке, как на самом значке. Выбранный обведён чёрным. */
@Composable
fun IconPicture(icon: AppIcon, size: Dp, selected: Boolean = false) {
    val ring = if (selected) ChaiColors.ink else ChaiColors.line
    Box(
        Modifier
            .size(size)
            .drawBehind {
                val line = (if (selected) ChaiSize.stroke else ChaiSize.hairline).toPx()
                val gap = if (selected) ChaiSize.stroke.toPx() else 0f
                drawCircle(ring, this.size.minDimension / 2 + gap + line / 2, style = Stroke(line))
            }
            .clip(ChaiShape.pill)
            .background(ChaiColors.iconGround),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(icon.picture), contentDescription = null, Modifier.requiredSize(size * LAYER))
    }
}

/** Выбор значка: по четыре в ряд, а если имя не влезает (узкий экран, крупный шрифт), по два или по одному. */
@Composable
fun ColumnScope.IconSheet(current: AppIcon, onSet: (AppIcon) -> Unit) {
    var choice by rememberSaveable { mutableStateOf(current) }
    SheetTitle(stringResource(R.string.icon_title))
    val names = AppIcon.entries.associateWith { stringResource(it.title) }
    val plain = ChaiType.caption
    val strong = plain.copy(fontWeight = FontWeight.SemiBold)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = ChaiSpace.s2)) {
        val density = LocalDensity.current
        val widest = names.values.maxOf { measurer.measure(it, strong).size.width }
        val columns = COLUMNS.firstOrNull { widest <= with(density) { ((maxWidth - ChaiSpace.s2 * (it - 1)) / it).toPx() } } ?: 1
        Column(verticalArrangement = Arrangement.spacedBy(ChaiSpace.s4)) {
            AppIcon.entries.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
                    row.forEach { icon ->
                        val selected = icon == choice
                        Column(
                            Modifier
                                .weight(1f)
                                .selectable(selected = selected, role = Role.RadioButton, onClick = { choice = icon })
                                .padding(top = ChaiSpace.s2),
                            verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            IconPicture(icon, ChaiSize.iconPick, selected)
                            Text(names.getValue(icon), style = if (selected) strong else plain, color = ChaiColors.ink, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
    Text(
        stringResource(R.string.icon_note),
        style = plain,
        color = ChaiColors.inkSoft,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = ChaiSpace.s2, bottom = ChaiSpace.s4),
    )
    ChaiButton(stringResource(R.string.icon_set), { onSet(choice) }, Modifier.fillMaxWidth())
}
