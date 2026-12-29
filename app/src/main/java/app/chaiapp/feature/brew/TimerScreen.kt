package app.chaiapp.feature.brew

import android.animation.ValueAnimator
import android.content.res.Resources
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.data.Tea
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.WaterStage
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiPaint
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.colors
import app.chaiapp.core.ui.ChaiButton
import app.chaiapp.core.ui.ChaiButtonKind
import app.chaiapp.core.ui.DockPair
import app.chaiapp.core.ui.DockScreen
import app.chaiapp.core.ui.LeafSteps
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.LocalStill
import app.chaiapp.core.ui.Pet
import app.chaiapp.core.ui.SheetTitle
import app.chaiapp.core.ui.SplitRow
import app.chaiapp.core.ui.StainRing
import app.chaiapp.core.ui.clockText
import app.chaiapp.core.ui.gramsText
import app.chaiapp.core.ui.isLowWindow
import app.chaiapp.core.ui.label
import app.chaiapp.core.ui.paper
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
    val pets = LocalPets.current

    val dock: @Composable () -> Unit = {
        DockPair(
            second = when {
                !session.done -> ({ ChaiButton(stringResource(R.string.timer_skip), if (next == null) actions.onFinish else actions.onSkip, Modifier.tourAnchor("skip", 28.dp), kind = ChaiButtonKind.Text) })
                next == null && session.step.kind == StepKind.Brew ->
                    ({ ChaiButton(stringResource(R.string.timer_another), actions.onAnother, kind = ChaiButtonKind.Text) })
                else -> null
            },
        ) { ChaiButton(main, onMain, it.tourAnchor("timer-main", 28.dp)) }
    }
    val middle: @Composable () -> Unit = {
        // Без черепахи отдыху листа хватает обычного кольца
        if (session.step.kind == StepKind.Rest && pets) RestScene(session, seconds, part) else RingScene(session, tea.type, seconds, part, main, onMain)
    }

    Box(Modifier.fillMaxSize().paper(tea.type.colors.tint)) {
        if (isLowWindow()) {
            // Телефон боком: слева кольцо, справа всё остальное
            Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = ChaiSpace.s4), horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s4)) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { middle() }
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Head(session, tea, actions.onFinish)
                        Steps(session, actions.onAdjust)
                    }
                    Box(Modifier.padding(vertical = ChaiSpace.s2)) { dock() }
                }
            }
        } else {
            DockScreen(dock = { dock() }) { bottom ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                        .wrapContentWidth(Alignment.CenterHorizontally)
                        .widthIn(max = ChaiSize.contentMax)
                        .padding(start = ChaiSpace.s4, end = ChaiSpace.s4, top = ChaiSpace.s3, bottom = bottom + ChaiSpace.s2),
                ) {
                    Head(session, tea, actions.onFinish)
                    middle()
                    Steps(session, actions.onAdjust)
                }
            }
        }
    }
}

@Composable
private fun Head(session: BrewSession, tea: Tea, onFinish: () -> Unit) {
    SplitRow(
        leftMin = 180.dp,
        left = {
            Text(tea.name, style = ChaiType.card, color = ChaiColors.ink, modifier = Modifier.semantics { heading() })
            val vessel = vesselText(session.vessel, session.volume)
            Text(
                session.grams?.let { stringResource(R.string.dotted, vessel, gramsText(it)) } ?: vessel,
                style = ChaiType.caption,
                color = ChaiColors.inkSoft,
            )
            Text(tip(session, tea), style = ChaiType.caption, color = ChaiColors.inkSoft)
        },
        right = { ChaiButton(stringResource(R.string.timer_finish), onFinish, kind = ChaiButtonKind.Text) },
    )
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

@Composable
private fun RingScene(session: BrewSession, type: TeaType, seconds: State<Int>, part: () -> Float, action: String, onClick: () -> Unit) {
    val low = isLowWindow()
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(start = ChaiSpace.s2, end = ChaiSpace.s2, top = if (low) 0.dp else ChaiSpace.s8),
        contentAlignment = Alignment.Center,
    ) {
        // Брызги следа выходят за кольцо, в низком окне им нужно место сверху и снизу
        val side = minOf(maxWidth, 300.dp, if (low) maxHeight / 1.2f else 300.dp)
        Box(
            Modifier
                .width(side)
                .aspectRatio(1f)
                .tourAnchor("ring", side)
                // Руки мокрые: нажимается всё кольцо
                .clickable(interactionSource = null, indication = null, role = Role.Button, onClickLabel = action, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            StainRing(type, session.step.index + if (session.step.kind == StepKind.Brew) 3 else 1, Modifier.matchParentSize(), part)
            // Внутрь кольца очень крупный шрифт не поместится
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) {
                Column(Modifier.width(side * 0.72f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stepTitle(LocalResources.current, session), style = ChaiType.label, color = ChaiColors.inkSoft, textAlign = TextAlign.Center)
                    // «10:00» шире, чем «0:25», и на узком экране задевает след
                    val time = LocalDensity.current
                    val fit = if (seconds.value >= 600) Density(time.density * 0.86f, 1f) else time
                    CompositionLocalProvider(LocalDensity provides fit) {
                        Text(clockText(seconds.value), style = ChaiType.timer, color = ChaiColors.ink, maxLines = 1, softWrap = false)
                    }
                    Text(
                        if (session.done) stringResource(R.string.timer_pour_out) else session.step.note,
                        style = ChaiType.caption,
                        color = ChaiColors.ink,
                        textAlign = TextAlign.Center,
                        minLines = 1,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

/** Лист отдыхает: черепаха ползёт к пиале. Дошла, значит пора заливать. */
@Composable
private fun RestScene(session: BrewSession, seconds: State<Int>, part: () -> Float) {
    val low = isLowWindow()
    Column(
        Modifier.fillMaxWidth().then(if (low) Modifier.verticalScroll(rememberScrollState()) else Modifier.padding(top = 40.dp)).tourAnchor("rest"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.leaf_rests), style = ChaiType.label, color = ChaiColors.inkSoft)
        Text(clockText(seconds.value), style = ChaiType.timer, color = ChaiColors.ink, maxLines = 1, softWrap = false)
        Text(
            stringResource(if (session.done) R.string.turtle_arrived else R.string.turtle_walks),
            style = ChaiType.caption,
            color = ChaiColors.ink,
            textAlign = TextAlign.Center,
        )
        BoxWithConstraints(Modifier.padding(top = if (low) ChaiSpace.s3 else 60.dp).fillMaxWidth().height(152.dp)) {
            Image(
                ImageBitmap.imageResource(R.drawable.tea_tray), null,
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(72.dp),
                contentScale = ContentScale.FillBounds,
            )
            Image(
                ImageBitmap.imageResource(R.drawable.tea_cup_side), null,
                Modifier.align(Alignment.BottomEnd).padding(end = ChaiSpace.s6, bottom = 48.dp).width(62.dp),
            )
            val path = maxWidth - 244.dp
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset { IntOffset((ChaiSpace.s6 + path * part()).roundToPx(), 0) }
                    .padding(bottom = 44.dp)
                    .drawBehind {
                        // Мягкая тень: черепаха стоит на подносе, а не висит над ним
                        val center = Offset(size.width / 2, size.height - 5.dp.toPx())
                        val radius = size.width * 0.46f
                        scale(1f, 9.dp.toPx() / radius, center) {
                            drawRect(
                                Brush.radialGradient(listOf(ChaiPaint.underPet.copy(alpha = 0.5f), ChaiPaint.underPet.copy(alpha = 0f)), center, radius),
                                center - Offset(radius, radius),
                                Size(radius * 2, radius * 2),
                            )
                        }
                    },
            ) {
                Pet(R.drawable.pet_turtle, 128.dp, stringResource(R.string.turtle), live = if (session.running) R.raw.turtle_live else null)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Steps(session: BrewSession, onAdjust: (Int) -> Unit) {
    val low = isLowWindow()
    FlowRow(
        Modifier
            .fillMaxWidth()
            .padding(vertical = if (low) ChaiSpace.s2 else ChaiSpace.s6)
            // Чай готов, менять нечего. Место остаётся, чтобы экран не прыгал
            .then(if (session.done) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier),
        horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s3, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2),
    ) {
        ChaiButton(stringResource(R.string.timer_less), { onAdjust(-STEP_SECONDS) }, Modifier.tourAnchor("less", 24.dp), kind = ChaiButtonKind.Second, enabled = !session.done)
        ChaiButton(stringResource(R.string.timer_more), { onAdjust(STEP_SECONDS) }, Modifier.tourAnchor("more", 24.dp), kind = ChaiButtonKind.Second, enabled = !session.done)
    }
    val current = if (session.step.kind == StepKind.Brew) session.step.index + (if (session.done) 1 else 0) else -1
    LeafSteps(current, session.infusions, stringResource(R.string.leaves_open, maxOf(0, current), session.infusions), Modifier.fillMaxWidth())
    Text(
        nextText(session),
        style = ChaiType.caption,
        color = ChaiColors.inkSoft,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = ChaiSpace.s6, vertical = ChaiSpace.s3),
    )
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
fun RingSheet(onAllow: () -> Unit, onSkip: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) {
        Pet(R.drawable.pet_rooster, 220.dp, stringResource(R.string.rooster))
        Text(
            stringResource(if (LocalPets.current) R.string.ring_title else R.string.ring_title_plain), style = ChaiType.title, color = ChaiColors.ink, textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(R.string.ring_text), style = ChaiType.body, color = ChaiColors.inkSoft, textAlign = TextAlign.Center)
        ChaiButton(stringResource(R.string.ring_allow), onAllow, Modifier.fillMaxWidth().padding(top = ChaiSpace.s2))
        ChaiButton(stringResource(R.string.ring_skip), onSkip, kind = ChaiButtonKind.Text)
    }
}

private const val STEP_SECONDS = 5

/** Чаепитие окончено: оценить сейчас или потом. «Назад» и касание мимо возвращают к таймеру. */
@Composable
fun FinishSheet(onRate: () -> Unit, onLater: () -> Unit) {
    SheetTitle(stringResource(R.string.finish_title))
    ChaiButton(stringResource(R.string.timer_rate), onRate, Modifier.fillMaxWidth(), ChaiButtonKind.Second)
    ChaiButton(stringResource(R.string.rate_later), onLater, Modifier.fillMaxWidth().padding(top = ChaiSpace.s3), ChaiButtonKind.Second)
}

