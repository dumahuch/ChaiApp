package app.chaiapp.feature.brew

import android.animation.ValueAnimator
import android.content.res.Resources
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import app.chaiapp.R
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.Tea
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.WaterStage
import app.chaiapp.core.tea.grams
import app.chaiapp.core.tea.infusions
import app.chaiapp.core.tea.left
import app.chaiapp.core.tea.seconds
import app.chaiapp.core.tea.volume
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiPaint
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.brewAt
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.Dock
import app.chaiapp.core.ui.DockAction
import app.chaiapp.core.ui.DockButtons
import app.chaiapp.core.ui.DockScreen
import app.chaiapp.core.ui.LeafSteps
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.LocalStill
import app.chaiapp.core.ui.Pet
import app.chaiapp.core.ui.ScenePet
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.StainRing
import app.chaiapp.core.ui.StateSheet
import app.chaiapp.core.ui.clockText
import app.chaiapp.core.ui.fog
import app.chaiapp.core.ui.gramsText
import app.chaiapp.core.ui.isLowWindow
import app.chaiapp.core.ui.label
import app.chaiapp.core.ui.secondsText
import app.chaiapp.core.ui.tourAnchor
import app.chaiapp.core.ui.vesselText
import app.chaiapp.core.ui.waterText
import kotlinx.coroutines.delay

class TimerActions(
    val onStart: () -> Unit = {},
    val onPause: () -> Unit = {},
    val onAdvance: () -> Unit = {},
    val onAdjust: (Int) -> Unit = {},
    val onSkip: () -> Unit = {},
    val onAnother: () -> Unit = {},
    val onFinish: () -> Unit = {},
)

/** «Пролив 3 из 9», «Промывка», «Лист отдыхает». Те же слова идут в уведомление. */
fun stepTitle(resources: Resources, session: BrewSession): String {
    val step = session.step
    return when (step.kind) {
        StepKind.Rinse ->
            if (session.steps.count { it.kind == StepKind.Rinse } > 1) resources.getString(R.string.rinse_number, step.index + 1) else resources.getString(R.string.rinse)
        StepKind.Rest -> resources.getString(R.string.leaf_rests)
        StepKind.Brew ->
            if (step.extra) resources.getString(R.string.timer_infusion, step.index + 1)
            else resources.getString(R.string.timer_infusion_of, step.index + 1, session.planned)
    }
}

/** Сколько секунд показать сейчас. Пересобирается раз в секунду, а не на каждый кадр. */
@Composable
private fun rememberSeconds(session: BrewSession, now: () -> Long): State<Int> {
    val seconds = remember(session) { mutableIntStateOf(secondsLeft(session.leftAt(now()), 0)) }
    if (session.running && !LocalInspectionMode.current && !LocalStill.current) {
        LaunchedEffect(session) {
            while (true) {
                val left = session.leftAt(now())
                seconds.intValue = secondsLeft(left, 0)
                if (left <= 0) break
                // До смены цифры, но не дольше четверти секунды: телефон мог задремать
                delay(((left - 1) % 1000 + 1).coerceAtMost(250))
            }
        }
    }
    return seconds
}

/** Время для круглой кнопки и карточки: «0:25» или «Готов». */
@Composable
fun sessionText(session: BrewSession, now: () -> Long): String {
    val seconds = rememberSeconds(session, now)
    return if (session.done) stringResource(R.string.timer_ready) else clockText(seconds.value)
}

/** Доля шага для следа и черепахи. Анимация в системе выключена: растёт раз в секунду. */
@Composable
private fun rememberPart(session: BrewSession, seconds: State<Int>, now: () -> Long): () -> Float {
    val part = remember(session) { mutableFloatStateOf(session.partAt(now())) }
    if (session.running && !LocalInspectionMode.current && !LocalStill.current) {
        if (ValueAnimator.areAnimatorsEnabled()) {
            LaunchedEffect(session) { while (true) withInfiniteAnimationFrameNanos { part.floatValue = session.partAt(now()) } }
        } else {
            LaunchedEffect(session, seconds.value) { part.floatValue = session.partAt(now()) }
        }
    }
    return { part.floatValue }
}

@Composable
fun TimerScreen(session: BrewSession, tea: Tea, now: () -> Long, actions: TimerActions) {
    val seconds = rememberSeconds(session, now)
    val part = rememberPart(session, seconds, now)
    val next = session.next
    val (mainText, onMain) = when {
        session.running -> R.string.timer_pause to actions.onPause
        !session.done -> (if (session.begun) R.string.timer_resume else R.string.timer_start) to actions.onStart
        next == null -> R.string.timer_rate to actions.onFinish
        next.kind == StepKind.Rest -> R.string.timer_let_rest to actions.onAdvance
        next.kind == StepKind.Brew -> R.string.timer_poured to actions.onAdvance
        else -> R.string.timer_next to actions.onAdvance
    }
    val main = stringResource(mainText)
    val brewing = session.step.kind == StepKind.Brew
    val second = buildList {
        add(DockAction(stringResource(R.string.timer_finish), actions.onFinish, Modifier.tourAnchor("finish", ChaiShape.sheetCorner)))
        if (!session.done) {
            add(DockAction(stringResource(R.string.timer_skip), if (next == null) actions.onFinish else actions.onSkip, Modifier.tourAnchor("skip", ChaiShape.sheetCorner)))
        } else if (next == null && brewing) {
            add(DockAction(stringResource(R.string.timer_another), actions.onAnother))
        }
    }
    val dock = Dock(DockAction(main, onMain, Modifier.tourAnchor("timer-main", ChaiShape.sheetCorner)), second)
    val rest = session.step.kind == StepKind.Rest && LocalPets.current
    val middle: @Composable (Dp) -> Unit = { room ->
        // Без черепахи отдыху листа хватает обычного кольца
        if (rest) RestScene(session, seconds, part) else RingScene(session, tea.type, seconds, part, main, room, onMain)
    }

    if (isLowWindow()) {
        // Телефон боком: слева кольцо, справа всё остальное
        Box(Modifier.fillMaxSize().fog(tea.type, calm = true)) {
            Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = ChaiSpace.s4), horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s4)) {
                // Брызги следа выходят за кольцо, им нужно место сверху и снизу
                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { middle(maxHeight / STAIN_OUT) }
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = ChaiSpace.s2), verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
                        Head(session, tea)
                        Steps(session, rest, actions.onAdjust)
                    }
                    DockButtons(dock, Modifier.padding(vertical = ChaiSpace.s2))
                }
            }
        }
        return
    }
    DockScreen(dock, tea.type, calm = true) { bottom ->
        BoxWithConstraints(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)).padding(bottom = bottom),
            contentAlignment = Alignment.TopCenter,
        ) {
            val room = maxHeight
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .widthIn(max = ChaiSize.content)
                    .heightIn(min = room)
                    .padding(horizontal = ChaiSpace.s4),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Head(session, tea)
                Box(Modifier.fillMaxWidth().padding(vertical = ChaiSpace.s6), contentAlignment = Alignment.Center) { middle(ChaiSize.ring) }
                Steps(session, rest, actions.onAdjust)
            }
        }
    }
}

@Composable
private fun Head(session: BrewSession, tea: Tea) {
    Column(Modifier.fillMaxWidth().padding(top = ChaiSpace.s2)) {
        Text(tea.name, style = ChaiType.title.copy(hyphens = Hyphens.Auto), color = ChaiColors.ink, modifier = Modifier.semantics { heading() })
        val vessel = vesselText(session.vessel, session.volume, session.ownVessel)
        Text(session.grams?.let { stringResource(R.string.dotted, vessel, gramsText(it)) } ?: vessel, style = ChaiType.caption, color = ChaiColors.inkSoft)
        Text(tip(session, tea), style = ChaiType.caption, color = ChaiColors.inkSoft)
    }
}

/** Одна подсказка к шагу: какая нужна вода или куда деть промывку. */
@Composable
private fun tip(session: BrewSession, tea: Tea): String {
    val kind = session.step.kind
    return when {
        kind == StepKind.Rest && session.done -> stringResource(R.string.timer_rest_over)
        kind == StepKind.Rest || kind == StepKind.Rinse && session.done ->
            stringResource(if (LocalPets.current) R.string.timer_toad else R.string.timer_toad_plain)
        else -> stringResource(R.string.water_tip, waterText(tea), stringResource(WaterStage.of(tea.tempMax).label))
    }
}

/** Рисунок следа крупнее самого кольца: за него выходят брызги. */
private const val STAIN_OUT = 1.208f

@Composable
private fun RingScene(session: BrewSession, type: TeaType, seconds: State<Int>, part: () -> Float, action: String, room: Dp, onClick: () -> Unit) {
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val low = isLowWindow()
    // Очень крупные буквы не помещаются внутри следа и легли бы на него: внутри остаётся одно время
    val outside = LocalDensity.current.fontScale > 1.5f
    val step = session.step
    val title = @Composable { Text(stepTitle(LocalResources.current, session), style = ChaiType.ring, color = ChaiColors.ink, textAlign = TextAlign.Center) }
    val note = @Composable {
        Text(
            if (session.done) stringResource(if (step.kind == StepKind.Rest) R.string.timer_rest_over else R.string.timer_pour_out) else step.note,
            style = ChaiType.ring,
            color = ChaiColors.ink,
            textAlign = TextAlign.Center,
            minLines = 1,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth - ChaiSpace.s4, minOf(ChaiSize.ring, room), if (low) room else window * 0.4f) * if (outside && low) 0.7f else 1f
        // Руки мокрые: нажимается всё кольцо
        Column(
            Modifier.clickable(interactionSource = null, indication = null, role = Role.Button, onClickLabel = action, onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (outside) Box(Modifier.padding(bottom = ChaiSpace.s4)) { title() }
            Box(Modifier.width(side).aspectRatio(1f).tourAnchor("ring", side), contentAlignment = Alignment.Center) {
                // Цвет следа тот же, что у пиалы этого пролива на карточке
                val brew = type.brewAt(if (step.kind == StepKind.Brew) step.index else 0, session.infusions)
                StainRing(brew, step.index + if (step.kind == StepKind.Brew) 3 else 1, Modifier.matchParentSize(), part)
                Column(Modifier.width(side * 0.74f), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!outside) title()
                    FitClock(clockText(seconds.value), side * if (outside) 0.6f else 0.74f)
                    if (!outside) note()
                }
            }
            if (outside && (session.done || step.note.isNotEmpty())) Box(Modifier.padding(top = ChaiSpace.s4)) { note() }
        }
    }
}

/** Цифры таймера. «10:00» шире, чем «0:25», и на узком экране сжимается, чтобы не задеть след. */
@Composable
private fun FitClock(text: String, room: Dp) {
    val style = ChaiType.timer
    val measurer = rememberTextMeasurer()
    val width = remember(text.length, style) { measurer.measure("0".repeat(text.length - 1) + ":", style, maxLines = 1, softWrap = false).size.width }
    val fit = with(LocalDensity.current) { (room.toPx() / width).coerceAtMost(1f) }
    Text(text, style = style.copy(fontSize = style.fontSize * fit, lineHeight = style.lineHeight * fit), color = ChaiColors.ink, maxLines = 1, softWrap = false)
}

/** Лист отдыхает: черепаха ползёт по подносу к пиале. Дошла, значит пора заливать. */
@Composable
private fun RestScene(session: BrewSession, seconds: State<Int>, part: () -> Float) {
    Column(Modifier.widthIn(max = ChaiSize.rest).fillMaxWidth().tourAnchor("rest"), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.leaf_rests), style = ChaiType.ring, color = ChaiColors.ink)
        Text(clockText(seconds.value), style = ChaiType.timer, color = ChaiColors.ink, maxLines = 1, softWrap = false)
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(ChaiSize.rest / ChaiSize.restWay)) {
            val wide = maxWidth
            val high = maxHeight
            Image(ImageBitmap.imageResource(R.drawable.tea_tray), null, Modifier.align(Alignment.BottomCenter).fillMaxWidth(), contentScale = ContentScale.FillWidth)
            Image(
                ImageBitmap.imageResource(R.drawable.tea_cup_side), null,
                Modifier.align(Alignment.BottomEnd).padding(end = wide * 0.09f, bottom = high * 0.25f).width(wide * 0.19f),
                contentScale = ContentScale.FillWidth,
            )
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset { IntOffset((wide * (0.02f + 0.32f * part())).roundToPx(), 0) }
                    .padding(bottom = high * 0.22f)
                    .drawBehind {
                        // Мягкая тень: черепаха стоит на подносе, а не висит над ним
                        val radius = size.width * 0.46f
                        val center = Offset(size.width / 2, size.height - radius * 0.08f)
                        scale(1f, 0.15f, center) {
                            drawRect(
                                Brush.radialGradient(listOf(ChaiPaint.underPet.copy(alpha = 0.5f), ChaiPaint.underPet.copy(alpha = 0f)), center, radius),
                                center - Offset(radius, radius),
                                Size(radius * 2, radius * 2),
                            )
                        }
                    },
            ) {
                Pet(R.drawable.pet_turtle, wide * 0.44f, stringResource(R.string.turtle), live = if (session.running) R.raw.turtle_live else null)
            }
        }
    }
}

/** Овал «−5 с | +5 с», листья и что дальше. */
@Composable
private fun Steps(session: BrewSession, rest: Boolean, onAdjust: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (isLowWindow()) ChaiSpace.s2 else ChaiSpace.s4)) {
        Row(
            // Чай готов, менять нечего. Место остаётся, чтобы экран не прыгал
            (if (session.done) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier)
                .height(IntrinsicSize.Min)
                .heightIn(min = ChaiSize.pill)
                .border(ChaiSize.hairline, ChaiColors.outline, ChaiShape.pill),
        ) {
            Shift(stringResource(R.string.timer_less), !session.done, Modifier.tourAnchor("less", ChaiShape.sheetCorner)) { onAdjust(-STEP_SECONDS) }
            Box(Modifier.width(ChaiSize.hairline).fillMaxHeight().background(ChaiColors.outline))
            Shift(stringResource(R.string.timer_more), !session.done, Modifier.tourAnchor("more", ChaiShape.sheetCorner)) { onAdjust(STEP_SECONDS) }
        }
        val current = if (session.step.kind == StepKind.Brew) session.step.index + (if (session.done) 1 else 0) else -1
        LeafSteps(current, session.infusions, stringResource(R.string.leaves_open, maxOf(0, current), session.infusions), Modifier.fillMaxWidth())
        Text(
            if (rest) stringResource(if (session.done) R.string.turtle_arrived else R.string.turtle_walks) else nextText(session),
            style = ChaiType.caption,
            color = ChaiColors.inkSoft,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Shift(text: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxHeight().heightIn(min = ChaiSize.pill).widthIn(min = ChaiSize.touch).clip(ChaiShape.pill).clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = ChaiSpace.s4),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = ChaiType.strong, color = ChaiColors.ink, maxLines = 1, softWrap = false) }
}

@Composable
private fun nextText(session: BrewSession): String {
    val next = session.next ?: return stringResource(if (session.done) R.string.timer_recipe_over else R.string.timer_last)
    val name = when (next.kind) {
        StepKind.Rinse -> stringResource(R.string.timer_next_rinse)
        StepKind.Rest -> stringResource(R.string.timer_next_rest)
        StepKind.Brew -> stringResource(R.string.timer_next_infusion, next.index + 1)
    }
    val text = stringResource(R.string.timer_next_step, name, secondsText(next.seconds))
    return if (next.note.isEmpty()) text else "$text, ${next.note.lowercase()}"
}

/** Уведомления закрыты: спрашиваем один раз, при первом «Старт». */
@Composable
fun RingSheet(onAllow: () -> Unit, onSkip: () -> Unit) = StateSheet(
    { ScenePet(R.drawable.pet_rooster, stringResource(R.string.rooster)) },
    stringResource(if (LocalPets.current) R.string.ring_title else R.string.ring_title_plain),
    stringResource(R.string.ring_text), stringResource(R.string.ring_allow), onAllow, stringResource(R.string.ring_skip), onSkip,
)

private const val STEP_SECONDS = 5

/** Чаепитие окончено: оценить сейчас или потом. «Назад» и касание мимо возвращают к таймеру. */
@Composable
fun FinishSheet(onRate: () -> Unit, onLater: () -> Unit) {
    SheetTitle(stringResource(R.string.finish_title))
    ChaiButton(stringResource(R.string.timer_rate), onRate, Modifier.fillMaxWidth(), ChaiButtonKind.Second)
    ChaiButton(stringResource(R.string.rate_later), onLater, Modifier.fillMaxWidth().padding(top = ChaiSpace.s3), ChaiButtonKind.Second)
}
