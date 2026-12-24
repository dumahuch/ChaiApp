package app.chaiapp.feature.rate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.BowlPicture
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiField
import app.chaiapp.core.ui.DockPair
import app.chaiapp.core.ui.DockScreen
import app.chaiapp.core.ui.SplitRow
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.gramsText
import app.chaiapp.core.ui.paper
import app.chaiapp.core.ui.ratingWord
import app.chaiapp.core.ui.tourAnchor
import app.chaiapp.core.ui.vesselText
import java.util.Locale

class RateActions(
    val onRating: (Int) -> Unit = {},
    val onNote: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onLater: () -> Unit = {},
    val onBrewMore: () -> Unit = {},
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RateScreen(subject: RateSubject, rating: Int, note: String, canSave: Boolean, actions: RateActions) {
    val isNew = subject.old == null
    // Пока открыта клавиатура, кнопки не закрывают поле
    val typing = WindowInsets.isImeVisible
    val dock: @Composable ColumnScope.() -> Unit = {
        DockPair(
            second = if (isNew) ({ ChaiButton(stringResource(R.string.rate_later), actions.onLater, kind = ChaiButtonKind.Text) }) else null,
            secondFirst = false,
            hint = if (canSave) null else stringResource(if (isNew) R.string.rate_choose else R.string.rate_choose_or_note),
        ) { ChaiButton(stringResource(if (isNew) R.string.rate_save_new else R.string.save), actions.onSave, it, enabled = canSave) }
    }
    Box(Modifier.fillMaxSize().paper(subject.type.colors.tint)) {
        DockScreen(dock.takeUnless { typing }) { bottom ->
            Column(
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = ChaiSize.contentMax)
                    .padding(start = ChaiSpace.s4, end = ChaiSpace.s4, bottom = if (typing) ChaiSpace.s4 else bottom + ChaiSpace.s2),
                verticalArrangement = Arrangement.spacedBy(ChaiSpace.s3),
            ) {
                SplitRow(
                    Modifier.heightIn(min = 72.dp).padding(top = ChaiSpace.s3),
                    leftMin = 180.dp,
                    left = {
                        Text(
                            stringResource(if (isNew) R.string.rate_title else R.string.rate_title_edit),
                            style = ChaiType.title, color = ChaiColors.ink, modifier = Modifier.semantics { heading() },
                        )
                        val name = subject.teaName
                        Text(
                            if (subject.grams > 0) stringResource(R.string.dotted, name, gramsText(subject.grams)) else name,
                            style = ChaiType.caption, color = ChaiColors.inkSoft,
                        )
                        Text(
                            stringResource(
                                R.string.dotted,
                                vesselText(subject.vessel, subject.volume),
                                pluralStringResource(R.plurals.infusions, subject.infusions, subject.infusions),
                            ),
                            style = ChaiType.caption, color = ChaiColors.inkSoft,
                        )
                    },
                    right = { if (isNew) ChaiButton(stringResource(R.string.rate_brew_more), actions.onBrewMore, kind = ChaiButtonKind.Text) },
                )
                ChaiCard(Modifier.tourAnchor("rating"), tint = subject.type.colors.tint) {
                    RatingBowls(subject.type, rating, actions.onRating)
                    val locale = LocalResources.current.appLocale()
                    Text(
                        if (rating > 0) stringResource(rating.ratingWord).capitalized(locale) else stringResource(R.string.rate_range),
                        style = ChaiType.card,
                        color = if (rating > 0) ChaiColors.ink else ChaiColors.inkSoft,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = ChaiSpace.s2),
                    )
                }
                ChaiCard(tint = subject.type.colors.tint) {
                    ChaiField(stringResource(R.string.rate_note), note, actions.onNote, placeholder = stringResource(R.string.rate_note_example), lines = 4)
                }
            }
        }
    }
}

private fun String.capitalized(locale: Locale) = replaceFirstChar { it.titlecase(locale) }

/** Пять пиал: налито столько, сколько заслужил чай. */
@Composable
private fun RatingBowls(type: TeaType, rating: Int, onRating: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        for (value in 1..5) {
            val label = stringResource(R.string.rating_label, value, stringResource(value.ratingWord))
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 84.dp)
                    .clip(ChaiShape.field)
                    .selectable(selected = value == rating, role = Role.RadioButton) { onRating(value) }
                    .semantics { contentDescription = label },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1, Alignment.CenterVertically),
            ) {
                BoxWithConstraints(contentAlignment = Alignment.Center) {
                    BowlPicture(type, 0, 1, minOf(56.dp, maxWidth), Modifier.scale(if (value == rating) 1.1f else 1f), full = value <= rating)
                }
                Text(value.toString(), style = ChaiType.strong, color = ChaiColors.ink)
            }
        }
    }
}
