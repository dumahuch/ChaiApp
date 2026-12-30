package app.chaiapp.feature.rate

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import app.chaiapp.R
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.grams
import app.chaiapp.core.tea.infusions
import app.chaiapp.core.tea.volume
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiMotion
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.Bowl
import app.chaiapp.core.ui.BowlSize
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiField
import app.chaiapp.core.ui.Dock
import app.chaiapp.core.ui.DockAction
import app.chaiapp.core.ui.FormPage
import app.chaiapp.core.ui.PageTitle
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.gramsText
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

@Composable
fun RateScreen(subject: RateSubject, rating: Int, note: String, canSave: Boolean, actions: RateActions) {
    val isNew = subject.old == null
    val second = if (!isNew) emptyList() else listOf(
        DockAction(stringResource(R.string.rate_brew_more), actions.onBrewMore),
        DockAction(stringResource(R.string.rate_later), actions.onLater),
    )
    FormPage(
        Dock(
            DockAction(stringResource(if (isNew) R.string.rate_save_new else R.string.save), actions.onSave, enabled = canSave),
            second,
            if (canSave) null else stringResource(if (isNew) R.string.rate_choose else R.string.rate_choose_or_note),
        ),
        subject.type,
    ) {
        val name = subject.teaName
        PageTitle(
            stringResource(if (isNew) R.string.rate_title else R.string.rate_title_edit), onClose = null,
            under = listOf(
                if (subject.grams > 0) stringResource(R.string.dotted, name, gramsText(subject.grams)) else name,
                stringResource(
                    R.string.dotted,
                    vesselText(subject.vessel, subject.volume, subject.ownVessel),
                    pluralStringResource(R.plurals.infusions, subject.infusions, subject.infusions),
                ),
            ),
        )
        ChaiCard(Modifier.tourAnchor("rating"), tint = subject.type.colors.leaf) {
            RatingBowls(subject.type, rating, actions.onRating)
            val locale = LocalResources.current.appLocale()
            Text(
                if (rating > 0) stringResource(rating.ratingWord).capitalized(locale) else stringResource(R.string.rate_range),
                style = if (rating > 0) ChaiType.card else ChaiType.body,
                color = if (rating > 0) ChaiColors.ink else ChaiColors.inkSoft,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        ChaiCard(tint = subject.type.colors.leaf) {
            ChaiField(stringResource(R.string.rate_note), note, actions.onNote, placeholder = stringResource(R.string.rate_note_example), lines = 4)
        }
    }
}

private fun String.capitalized(locale: Locale) = replaceFirstChar { it.titlecase(locale) }

/** Пять пиал: налито столько, сколько заслужил чай, цифра внутри. */
@Composable
private fun RatingBowls(type: TeaType, rating: Int, onRating: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s1)) {
        for (value in 1..5) {
            val label = stringResource(R.string.rating_label, value, stringResource(value.ratingWord))
            val grow by animateFloatAsState(if (value == rating) 1.1f else 1f, tween(ChaiMotion.TAP), label = "bowl")
            Box(
                Modifier
                    .weight(1f)
                    .height(ChaiSize.rateCell)
                    .selectable(selected = value == rating, role = Role.RadioButton, interactionSource = null, indication = null) { onRating(value) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) { Bowl(type.colors.brew.takeIf { value <= rating }, BowlSize.Large, value.toString(), Modifier.scale(grow)) }
        }
    }
}
