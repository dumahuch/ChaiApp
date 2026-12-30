package app.chaiapp.feature.settings

import android.text.format.Formatter
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.close
import app.chaiapp.core.data.BackupFailed
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.ui.CardPadding
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.ChaiCard
import app.chaiapp.core.ui.ChaiRow
import app.chaiapp.core.ui.Lead
import app.chaiapp.core.ui.RowsPadding
import app.chaiapp.core.ui.ScenePet
import app.chaiapp.core.ui.ScreenList
import app.chaiapp.core.ui.ScreenTitle
import app.chaiapp.core.ui.SheetHost
import app.chaiapp.core.ui.SideBySide
import app.chaiapp.core.ui.StateSheet
import app.chaiapp.feature.brew.brewing
import app.chaiapp.feature.diary.dateText
import app.chaiapp.feature.diary.dayOf
import app.chaiapp.feature.diary.timeText
import kotlinx.coroutines.cancel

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
        item("title") { ScreenTitle(stringResource(R.string.backup_title)) }
        item("last") { LastCopy(state, copiedAt, copiedBytes, now, actions) }
        item("footer") { Lead(stringResource(R.string.backup_footer)) }
    }
    val ask = state.ask
    val problem = state.problem
    SheetHost<Any>(ask ?: problem, actions.onDismiss) { shown ->
        if (shown is RestoreAsk) RestoreSheet(shown, actions) else if (shown is BackupProblem) ProblemSheet(shown, actions)
    }
}

@Composable
private fun LastCopy(state: BackupState, copiedAt: Long?, copiedBytes: Long, now: Long, actions: BackupActions) {
    val failed = state.saveError
    ChaiCard(padding = if (state.previousAt != null) RowsPadding else CardPadding) {
        val title = if (failed != null) R.string.backup_failed else R.string.backup_last
        Text(stringResource(title), style = ChaiType.card, color = if (failed != null) ChaiColors.danger else ChaiColors.ink, modifier = Modifier.semantics { heading() })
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
        Text(line, style = ChaiType.caption, color = ChaiColors.inkSoft, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        val idle = state.busy == null
        val save = when {
            state.busy == BackupBusy.Saving -> R.string.backup_saving
            failed != null -> R.string.backup_retry
            else -> R.string.backup_save
        }
        Box(Modifier.padding(top = ChaiSpace.s3, bottom = if (state.previousAt != null) ChaiSpace.s2 else 0.dp)) {
            SideBySide(
                ChaiSize.duoColumn,
                { ChaiButton(stringResource(save), actions.onSave, it, ChaiButtonKind.Second, idle) },
                { ChaiButton(stringResource(R.string.backup_restore), actions.onRestore, it, ChaiButtonKind.Second, idle) },
            )
        }
        state.previousAt?.let { at ->
            ChaiRow(
                stringResource(R.string.backup_previous),
                caption = stringResource(R.string.backup_previous_note, whenText(at, now)),
                onClick = actions.onPrevious,
            )
        }
    }
}

@Composable
fun RestoreSheet(ask: RestoreAsk, actions: BackupActions) {
    val teas = pluralStringResource(R.plurals.restore_teas, ask.teas, ask.teas)
    val brews = pluralStringResource(R.plurals.restore_brews, ask.brews, ask.brews)
    val text = buildList {
        add(stringResource(R.string.restore_inside, teas, brews))
        if (ask.replaces) add(stringResource(R.string.restore_replaces))
        if (ask.brewing) add(stringResource(R.string.restore_brewing))
    }.joinToString(" ")
    StateSheet(
        { ScenePet(R.drawable.elephant_chest, stringResource(R.string.elephant_chest)) }, stringResource(R.string.restore_title), text,
        stringResource(R.string.backup_restore), actions.onConfirm, stringResource(R.string.cancel), actions.onDismiss,
    )
}

@Composable
fun ProblemSheet(problem: BackupProblem, actions: BackupActions) {
    val (title, text) = when (problem) {
        BackupProblem.Bad -> R.string.bad_title to R.string.bad_text
        BackupProblem.Newer -> R.string.newer_title to R.string.newer_text
        BackupProblem.Unreadable -> R.string.unreadable_title to R.string.unreadable_text
        BackupProblem.NoSpace -> R.string.space_title to R.string.space_text
        BackupProblem.Failed -> R.string.failed_title to R.string.failed_text
    }
    // Башмак в сундуке только про чужой файл
    val boot: @Composable () -> Unit = { ScenePet(R.drawable.elephant_boot, stringResource(R.string.elephant_boot)) }
    StateSheet(
        boot.takeIf { problem == BackupProblem.Bad || problem == BackupProblem.Newer }, stringResource(title), stringResource(text),
        stringResource(R.string.bad_other), actions.onRestore, stringResource(R.string.close), actions.onDismiss,
    )
}
