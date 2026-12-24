package app.chaiapp.feature.settings

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.data.BackupFailed
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.ChaiSheet
import app.chaiapp.core.ui.Pet
import app.chaiapp.core.ui.ScreenList
import app.chaiapp.core.ui.ScreenTitle
import app.chaiapp.feature.diary.dateText
import app.chaiapp.feature.diary.dayOf
import app.chaiapp.feature.diary.timeText

class BackupActions(
    val onSave: () -> Unit = {},
    val onRestore: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onConfirm: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/** «Вчера, 21:40». */
@Composable
fun whenText(at: Long, now: Long): String = stringResource(R.string.date_time, dateText(dayOf(at), dayOf(now)), timeText(at))

@Composable
fun BackupScreen(state: BackupState, copiedAt: Long?, copiedBytes: Long, now: Long, actions: BackupActions) {
    ScreenList {
        item("title") { ScreenTitle(stringResource(R.string.backup_title), Modifier.widthIn(max = ChaiSize.contentMax)) }
        item("last") { LastCopy(state, copiedAt, copiedBytes, now, actions) }
        state.previousAt?.let { at ->
            item("previous") {
                ChaiCard(Modifier.widthIn(max = ChaiSize.contentMax)) {
                    ChaiRow(
                        stringResource(R.string.backup_previous),
                        caption = stringResource(R.string.backup_previous_note, whenText(at, now)),
                        first = true,
                        onClick = actions.onPrevious,
                    )
                }
            }
        }
        item("footer") {
            Text(
                stringResource(R.string.backup_footer),
                style = ChaiType.caption,
                color = ChaiColors.inkSoft,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = ChaiSize.contentMax).fillMaxWidth().padding(ChaiSpace.s4),
            )
        }
    }
    val ask = state.ask
    val problem = state.problem
    if (ask != null) ChaiSheet(actions.onDismiss) { RestoreSheet(ask, actions) }
    else if (problem != null) ChaiSheet(actions.onDismiss) { ProblemSheet(problem, actions) }
}

@Composable
private fun LastCopy(state: BackupState, copiedAt: Long?, copiedBytes: Long, now: Long, actions: BackupActions) {
    val failed = state.saveError
    ChaiCard(Modifier.widthIn(max = ChaiSize.contentMax)) {
        val title = if (failed != null) R.string.backup_failed else R.string.backup_last
        Text(stringResource(title), style = ChaiType.card, color = ChaiColors.ink, modifier = Modifier.semantics { heading() })
        val context = LocalContext.current
        val line = when {
            failed == BackupFailed.Reason.NoSpace -> stringResource(R.string.backup_failed_space)
            failed != null -> stringResource(R.string.backup_failed_write)
            state.busy == BackupBusy.Reading -> stringResource(R.string.backup_reading)
            state.busy == BackupBusy.Restoring -> stringResource(R.string.backup_restoring)
            copiedAt == null -> stringResource(R.string.backup_never)
            else -> stringResource(R.string.dotted, whenText(copiedAt, now), Formatter.formatShortFileSize(context, copiedBytes))
        }
        // Что происходит, слышно и без экрана
        Text(line, style = ChaiType.body, color = ChaiColors.inkSoft, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Column(
            Modifier.fillMaxWidth().padding(top = ChaiSpace.s3),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1),
        ) {
            val idle = state.busy == null
            val save = when {
                state.busy == BackupBusy.Saving -> R.string.backup_saving
                failed != null -> R.string.backup_retry
                else -> R.string.backup_save
            }
            ChaiButton(stringResource(save), actions.onSave, Modifier.fillMaxWidth(), kind = ChaiButtonKind.Second, enabled = idle)
            ChaiButton(stringResource(R.string.backup_restore), actions.onRestore, kind = ChaiButtonKind.Text, enabled = idle)
        }
    }
}

@Composable
fun ColumnScope.RestoreSheet(ask: RestoreAsk, actions: BackupActions) {
    val teas = pluralStringResource(R.plurals.restore_teas, ask.teas, ask.teas)
    val brews = pluralStringResource(R.plurals.restore_brews, ask.brews, ask.brews)
    val text = buildList {
        add(stringResource(R.string.restore_inside, teas, brews))
        if (ask.replaces) add(stringResource(R.string.restore_replaces))
        if (ask.brewing) add(stringResource(R.string.restore_brewing))
    }.joinToString(" ")
    Picture(R.drawable.elephant_chest, R.string.elephant_chest, stringResource(R.string.restore_title), text)
    ChaiButton(stringResource(R.string.backup_restore), actions.onConfirm, Modifier.fillMaxWidth().padding(top = ChaiSpace.s4))
    ChaiButton(stringResource(R.string.cancel), actions.onDismiss, Modifier.align(Alignment.CenterHorizontally), kind = ChaiButtonKind.Text)
}

@Composable
fun ColumnScope.ProblemSheet(problem: BackupProblem, actions: BackupActions) {
    val (title, text) = when (problem) {
        BackupProblem.Bad -> R.string.bad_title to R.string.bad_text
        BackupProblem.Newer -> R.string.newer_title to R.string.newer_text
        BackupProblem.Unreadable -> R.string.unreadable_title to R.string.unreadable_text
        BackupProblem.NoSpace -> R.string.space_title to R.string.space_text
        BackupProblem.Failed -> R.string.failed_title to R.string.failed_text
    }
    // Башмак в сундуке только про чужой файл
    val picture = R.drawable.elephant_boot.takeIf { problem == BackupProblem.Bad || problem == BackupProblem.Newer }
    Picture(picture, R.string.elephant_boot, stringResource(title), stringResource(text))
    ChaiButton(stringResource(R.string.bad_other), actions.onRestore, Modifier.fillMaxWidth().padding(top = ChaiSpace.s4))
    ChaiButton(stringResource(R.string.close), actions.onDismiss, Modifier.align(Alignment.CenterHorizontally), kind = ChaiButtonKind.Text)
}

@Composable
private fun ColumnScope.Picture(picture: Int?, description: Int, title: String, text: String) {
    if (picture != null) Pet(picture, 220.dp, stringResource(description), Modifier.align(Alignment.CenterHorizontally))
    Text(
        title,
        style = ChaiType.title,
        color = ChaiColors.ink,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = ChaiSpace.s2).semantics { heading() },
    )
    Text(text, style = ChaiType.body, color = ChaiColors.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = ChaiSpace.s2))
}
