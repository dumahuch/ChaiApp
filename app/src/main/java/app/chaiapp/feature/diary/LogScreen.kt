package app.chaiapp.feature.diary

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import app.chaiapp.R
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.Tea
import app.chaiapp.core.tea.grams
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.Entry
import app.chaiapp.core.ui.ScreenList
import app.chaiapp.core.ui.ScreenTitle
import app.chaiapp.core.ui.Words
import app.chaiapp.core.ui.gramsText
import kotlinx.coroutines.flow.filter

/** Оценённые выше четырёх: из них берётся «Вкуснее всего было». Равные: свежее. */
fun bestBrew(brews: List<Brew>): Brew? =
    brews.filter { it.rating >= BEST_FROM }.maxWithOrNull(compareBy<Brew> { it.rating }.thenBy { it.at })

private const val BEST_FROM = 4

/** Порядок списка: свежие сверху или сначала вкусные. */
fun sortLog(brews: List<Brew>, tasty: Boolean): List<Brew> =
    brews.sortedWith(if (tasty) compareByDescending<Brew> { it.rating }.thenByDescending { it.at } else compareByDescending { it.at })

/** Все чаепития одного чая: сверху день, ниже граммы, посуда и секунды, чтобы сравнить, как было вкуснее. */
@Composable
fun LogScreen(tea: Tea, brews: List<Brew>, tasty: Boolean, now: Long, onTasty: (Boolean) -> Unit, onOpen: (Long) -> Unit, onRate: (Long) -> Unit) {
    ScreenList(tea.type) {
        item("title") { ScreenTitle(stringResource(R.string.log_title), subtitle = tea.name) }
        item("order") {
            val items = listOf(false to stringResource(R.string.sort_recent), true to stringResource(R.string.sort_tasty))
            Words(items, tasty, stringResource(R.string.log_order), onTasty, Modifier.widthIn(max = ChaiSize.content).fillMaxWidth())
        }
        items(sortLog(brews, tasty), key = { it.id }) { brew ->
            Entry(tea.type.colors.leaf, { onOpen(brew.id) }, mark = { RatingMark(tea.type, brew.rating) { onRate(brew.id) } }) {
                Text(dayText(brew.at, now), style = ChaiType.card, color = ChaiColors.ink)
                val vessel = shortVesselText(brew)
                Text(
                    if (brew.grams > 0) stringResource(R.string.dotted, gramsText(brew.grams), vessel) else vessel,
                    style = ChaiType.caption,
                    color = ChaiColors.ink,
                )
                Text(secondsListText(brew), style = ChaiType.caption, color = ChaiColors.inkSoft)
                if (brew.note.isNotEmpty()) Text(brew.note, style = ChaiType.caption, color = ChaiColors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
