package app.chaiapp.core.ui

import android.animation.ValueAnimator
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.chaiapp.R
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.floatShadow
import kotlin.math.PI
import kotlin.math.sin

class NavItem(val label: String, @param:DrawableRes val icon: Int, val selected: Boolean, val onClick: () -> Unit)

/** Крупный шрифт или узкий экран: подписи не помещаются, остаются значки. */
private const val LABELS_MAX_FONT_SCALE = 1.5f

/** Нижняя панель с вырезом и круглой кнопкой посередине. [clock]: пока чай заваривают, на кнопке стоит его время. */
@Composable
fun ChaiNavBar(
    left: NavItem,
    right: NavItem,
    goLabel: String,
    onGo: () -> Unit,
    modifier: Modifier = Modifier,
    clock: (@Composable () -> String)? = null,
) {
    val labels = LocalDensity.current.fontScale <= LABELS_MAX_FONT_SCALE
    Box(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    // Вырез из дизайн-кода: половина ширины 57, глубина 40
                    val cx = size.width / 2f
                    val u = 1.dp.toPx()
                    val top = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(cx - 57 * u, 0f)
                        cubicTo(cx - 37 * u, 0f, cx - 33 * u, 40 * u, cx, 40 * u)
                        cubicTo(cx + 33 * u, 40 * u, cx + 37 * u, 0f, cx + 57 * u, 0f)
                        lineTo(size.width, 0f)
                    }
                    val fill = Path().apply {
                        addPath(top)
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(fill, ChaiColors.surfaceHigh)
                    drawPath(top, ChaiColors.line, style = Stroke(u))
                }
                .windowInsetsPadding(WindowInsets.navigationBars)
                .heightIn(min = ChaiSize.navBar),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = ChaiSpace.s3, vertical = ChaiSpace.s3),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            NavEntry(left, labels)
            NavEntry(right, labels)
        }
        // Нажимается и круг, и подпись под ним
        Column(
            Modifier
                .align(Alignment.TopCenter)
                // Кнопка выступает над панелью и не добавляет ей высоты, иначе под панелью остаётся щель
                .layout { measurable, constraints ->
                    val button = measurable.measure(constraints)
                    layout(button.width, 0) { button.place(0, -28.dp.roundToPx()) }
                }
                .width(96.dp)
                .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onGo)
                .semantics { contentDescription = goLabel },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GoButton(goLabel, labels, clock, steam = true)
        }
    }
}

/** На широком окне разделы стоят слева столбиком. */
@Composable
fun ChaiNavRail(
    left: NavItem,
    right: NavItem,
    goLabel: String,
    onGo: () -> Unit,
    modifier: Modifier = Modifier,
    clock: (@Composable () -> String)? = null,
) {
    val labels = LocalDensity.current.fontScale <= LABELS_MAX_FONT_SCALE
    Column(
        modifier
            .fillMaxHeight()
            .background(ChaiColors.surfaceHigh)
            .drawBehind { drawLine(ChaiColors.line, Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx()) }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
            .width(ChaiSize.rail)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(ChaiSpace.s5, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NavEntry(left, labels)
        Column(
            Modifier
                .width(ChaiSize.rail)
                .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onGo)
                .semantics { contentDescription = goLabel },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { GoButton(goLabel, labels, clock) }
        NavEntry(right, labels)
    }
}

@Composable
private fun GoButton(label: String, labels: Boolean, clock: (@Composable () -> String)?, steam: Boolean = false) {
    Box(
        Modifier
            .tourAnchor("go", ChaiSize.go)
            .then(if (steam && clock != null) Modifier.steam() else Modifier)
            .size(ChaiSize.go)
            .floatShadow()
            .background(ChaiColors.accent, ChaiShape.pill)
            .border(5.dp, ChaiColors.surfaceHigh, ChaiShape.pill),
        contentAlignment = Alignment.Center,
    ) {
        if (clock == null) {
            Icon(painterResource(R.drawable.ic_cup), null, Modifier.size(26.dp), tint = ChaiColors.onAccent)
        } else {
            // Кружок не растёт вместе со шрифтом, поэтому и буквы в нём растут чуть-чуть
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.1f))) {
                Text(clock(), style = ChaiType.label.copy(fontFeatureSettings = "tnum"), color = ChaiColors.onAccent, maxLines = 1, softWrap = false)
            }
        }
    }
    if (labels) {
        Text(
            label,
            style = ChaiType.caption,
            color = ChaiColors.ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = ChaiSpace.s1),
        )
    }
}

/** Пар над кнопкой: где-то настаивается чай. В столбике слева над ней подпись, там пара нет. Анимация в системе выключена, и пар стоит на месте. */
@Composable
private fun Modifier.steam(): Modifier {
    val still = LocalInspectionMode.current || !ValueAnimator.areAnimatorsEnabled()
    val time = if (still) null else rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing)))
    return drawBehind {
        val u = 1.dp.toPx()
        repeat(3) { i ->
            val wave = if (time == null) 0f else sin((time.value + i / 3f) * 2 * PI.toFloat())
            translate(center.x + (i * 10 - 20) * u, (-32 - 3 * wave) * u) {
                val curl = Path().apply {
                    moveTo(10 * u, 28 * u)
                    cubicTo(5 * u, 22 * u, 15 * u, 19 * u, 10 * u, 12 * u)
                    cubicTo(5 * u, 5 * u, 13 * u, 5 * u, 11 * u, 2 * u)
                }
                drawPath(curl, ChaiColors.outline, alpha = 0.37f + 0.18f * wave, style = Stroke(1.8f * u, cap = StrokeCap.Round))
            }
        }
    }
}

@Composable
private fun NavEntry(item: NavItem, labels: Boolean) {
    val color = if (item.selected) ChaiColors.ink else ChaiColors.inkSoft
    Column(
        Modifier
            .width(96.dp)
            .heightIn(min = ChaiSize.touch)
            .clip(ChaiShape.field)
            .clickable(role = Role.Tab, onClick = item.onClick)
            .semantics { contentDescription = item.label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(item.icon), contentDescription = null, tint = color, modifier = Modifier.size(ChaiSize.icon))
        if (labels) Text(item.label, style = ChaiType.caption, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
