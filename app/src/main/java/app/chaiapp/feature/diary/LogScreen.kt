package app.chaiapp.feature.diary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.Tea
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiChip
import app.chaiapp.core.ui.ScreenList
import app.chaiapp.core.ui.ScreenTitle
import app.chaiapp.core.ui.SplitRow
import app.chaiapp.core.ui.gramsText

/** Оценённые выше четырёх: из них берётся «Вкуснее всего было». Равные: свежее. */
fun bestBrew(brews: List<Brew>): Brew? =
    brews.filter { it.rating >= BEST_FROM }.maxWithOrNull(compareBy<Brew> { it.rating }.thenBy { it.at })

private const val BEST_FROM = 4

/** Порядок списка: свежие сверху или сначала вкусные. */
fun sortLog(brews: List<Brew>, tasty: Boolean): List<Brew> =
    brews.sortedWith(if (tasty) compareByDescending<Brew> { it.rating }.thenByDescending { it.at } else compareByDescending { it.at })

/** Все чаепития одного чая: сверху день, ниже граммы, посуда и секунды, чтобы сравнить, как было вкуснее. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogScreen(tea: Tea, brews: List<Brew>, tasty: Boolean, now: Long, onTasty: (Boolean) -> Unit, onOpen: (Long) -> Unit, onRate: (Long) -> Unit) {
    ScreenList(top = tea.type.colors.tint) {
        item("title") { ScreenTitle(stringResource(R.string.log_title), Modifier.widthIn(max = ChaiSize.contentMax), subtitle = tea.name) }
        item("order") {
            val order = stringResource(R.string.log_order)
            FlowRow(
                Modifier.widthIn(max = ChaiSize.contentMax).fillMaxWidth().semantics { contentDescription = order },
                horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
            ) {
                ChaiChip(stringResource(R.string.sort_recent), !tasty, { onTasty(false) })
                ChaiChip(stringResource(R.string.sort_tasty), tasty, { onTasty(true) })
            }
        }
        items(sortLog(brews, tasty), key = { it.id }) { brew -> LogCard(tea, brew, now, { onOpen(brew.id) }) { onRate(brew.id) } }
    }
}

@Composable
private fun LogCard(tea: Tea, brew: Brew, now: Long, onOpen: () -> Unit, onRate: () -> Unit) {
    ChaiCard(
        Modifier.widthIn(max = ChaiSize.contentMax),
        tint = tea.type.colors.tint,
        padding = PaddingValues(horizontal = ChaiSpace.s4, vertical = ChaiSpace.s3),
        onClick = onOpen,
    ) {
        SplitRow(
            leftMin = 220.dp,
            left = {
                Text(dayText(brew.at, now), style = ChaiType.card, color = ChaiColors.ink)
                val vessel = shortVesselText(brew)
                Text(
                    if (brew.grams > 0) stringResource(R.string.dotted, gramsText(brew.grams), vessel) else vessel,
                    style = ChaiType.caption,
                    color = ChaiColors.ink,
                )
                Text(secondsListText(brew), style = ChaiType.caption, color = ChaiColors.inkSoft)
                if (brew.note.isNotEmpty()) {
                    Text(brew.note, style = ChaiType.caption, color = ChaiColors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            right = { RatingMark(brew.rating, onRate) },
        )
    }
}
