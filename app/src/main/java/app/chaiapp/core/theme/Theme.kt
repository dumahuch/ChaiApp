package app.chaiapp.core.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chaiapp.R
import app.chaiapp.core.tea.TeaType

/*
 * Значения из дизайн-кода (project/tokens.json). Это единственное место в приложении,
 * где заданы цвета, размеры текста и скругления. Проверка DesignRulesTest это стережёт.
 */

object ChaiColors {
    val ground = Color(0xFFF1F0EA)
    val groundDeep = Color(0xFFE8E7E0)
    val surface = Color(0xFFF6F5F0)
    val surfaceHigh = Color(0xFFFCFBF8)
    val ink = Color(0xFF2B2A27)
    val inkSoft = Color(0xFF5F5E57)
    val line = Color(0xFFDDD8CE)
    val outline = Color(0xFF857E72)
    val accent = Color(0xFFB8532F)
    val accentInk = Color(0xFF963F20)
    val onAccent = Color(0xFFFFFFFF)
    val danger = Color(0xFF9B1B30)
    val shadow = Color(0xFF3C3228)

    /** Только фон значка приложения и его кружка в настройках. */
    val iconGround = Color(0xFFF5E9D0)
}

/** Цвета одного типа чая: точка рядом со словом, подкраска карточки и настой в пиале. */
class TeaColors(val dot: Color, val tint: Color, val brew: Color)

private val teaColors = mapOf(
    TeaType.Red to TeaColors(Color(0xFFA8443D), Color(0xFFEDE0DB), Color(0xFF9A3B16)),
    TeaType.Green to TeaColors(Color(0xFF55804E), Color(0xFFE3E7DD), Color(0xFF857818)),
    TeaType.White to TeaColors(Color(0xFF7B8573), Color(0xFFE7E8E1), Color(0xFF8F6A1C)),
    TeaType.Oolong to TeaColors(Color(0xFF3F7D81), Color(0xFFE0E7E3), Color(0xFF857018)),
    TeaType.Gaba to TeaColors(Color(0xFF7D5A86), Color(0xFFE7E2E3), Color(0xFF94501C)),
    TeaType.Roasted to TeaColors(Color(0xFF96623A), Color(0xFFEAE3DA), Color(0xFF8A4416)),
    TeaType.Shu to TeaColors(Color(0xFF6E4F3D), Color(0xFFE6E1DB), Color(0xFF4E2417)),
    TeaType.Sheng to TeaColors(Color(0xFF73722B), Color(0xFFE6E5D8), Color(0xFF8C681A)),
    TeaType.Herbal to TeaColors(Color(0xFF95701A), Color(0xFFEAE5D6), Color(0xFF96660E)),
    TeaType.Other to TeaColors(ChaiColors.inkSoft, ChaiColors.surface, Color(0xFF9A3B16)),
)
val TeaType.colors: TeaColors get() = teaColors.getValue(this)

/** Краски рисунков остатка и пиалы. */
object ChaiPaint {
    val crumbDark = Color(0xFF4A3125)
    val crumbLight = Color(0xFF7A553F)
    val cakeEdge = Color(0xFF2E1C12)

    /** У шена излом и крошки зеленоватые. */
    val shengCrumbDark = Color(0xFF5A5530)
    val shengCrumbLight = Color(0xFF8C8A55)
    val shengEdge = Color(0xFF33301A)

    /** К нему светлеет настой от пролива к проливу. */
    val brewPale = Color(0xFFD3995E)
    val glint = Color(0x4DFFFFFF)

    /** Мягкая тень под черепахой на подносе. */
    val underPet = Color(0xFF422612)
}

object ChaiSpace {
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s5 = 20.dp
    val s6 = 24.dp
    val s8 = 32.dp
}

object ChaiSize {
    val touch = 48.dp
    val main = 56.dp
    val chip = 40.dp
    val icon = 24.dp
    val go = 64.dp
    val navBar = 84.dp
    val contentMax = 640.dp
    val sheetMax = 520.dp
    val rail = 96.dp

    /** От этой ширины разделы стоят слева, а не внизу. */
    val wideFrom = 600.dp

    /** Ниже этой высоты телефон лежит на боку. */
    val lowBelow = 480.dp
}

object ChaiShape {
    val field = RoundedCornerShape(14.dp)
    val card = RoundedCornerShape(22.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val pill = CircleShape
}

private val Serif = FontFamily(Font(R.font.source_serif_semibold, FontWeight.SemiBold))
private val Sans = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
)

private fun style(family: FontFamily, size: TextUnit, height: TextUnit, weight: FontWeight) =
    TextStyle(fontFamily = family, fontSize = size, lineHeight = height, fontWeight = weight)

/** Крупные буквы при увеличении шрифта растут слабее текста: иначе заголовок занимает весь экран. */
@Composable
private fun growingSlowly(family: FontFamily, size: Int, height: Int): TextStyle {
    val density = LocalDensity.current
    val factor = 1 + (density.fontScale - 1) * 0.4f
    return with(density) { style(family, (size * factor).dp.toSp(), (height * factor).dp.toSp(), FontWeight.SemiBold) }
}

object ChaiType {
    val display: TextStyle @Composable get() = growingSlowly(Serif, 32, 38)
    val title: TextStyle @Composable get() = growingSlowly(Serif, 24, 30)
    /** Числа в клетках месяца не растут вместе со шрифтом: иначе слипнутся. */
    val day: TextStyle
        @Composable get() = with(LocalDensity.current) { style(Sans, 16.dp.toSp(), 24.dp.toSp(), FontWeight.Normal) }

    val timer: TextStyle @Composable get() = growingSlowly(Sans, 72, 76).copy(fontFeatureSettings = "tnum")
    val card = style(Serif, 17.sp, 22.sp, FontWeight.SemiBold)
    val strong = style(Sans, 16.sp, 24.sp, FontWeight.SemiBold)
    val body = style(Sans, 16.sp, 24.sp, FontWeight.Normal)
    val label = style(Sans, 14.sp, 20.sp, FontWeight.SemiBold)
    val caption = style(Sans, 13.sp, 18.sp, FontWeight.Normal)
}

/** Две тени: карточка лежит, главная кнопка и сообщения парят. */
fun Modifier.cardShadow(shape: Shape = ChaiShape.card): Modifier = this
    .dropShadow(shape, Shadow(radius = 2.dp, color = ChaiColors.shadow, offset = DpOffset(0.dp, 1.dp), alpha = 0.06f))
    .dropShadow(shape, Shadow(radius = 24.dp, spread = (-14).dp, color = ChaiColors.shadow, offset = DpOffset(0.dp, 12.dp), alpha = 0.32f))

fun Modifier.floatShadow(shape: Shape = ChaiShape.pill): Modifier = this
    .dropShadow(shape, Shadow(radius = 4.dp, color = ChaiColors.shadow, offset = DpOffset(0.dp, 2.dp), alpha = 0.08f))
    .dropShadow(shape, Shadow(radius = 28.dp, spread = (-12).dp, color = ChaiColors.shadow, offset = DpOffset(0.dp, 16.dp), alpha = 0.42f))

/** Стандартным частям Material даём те же цвета и буквы, чтобы они не выбивались. */
@Composable
fun ChaiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = ChaiColors.ink,
            onPrimary = ChaiColors.surface,
            background = ChaiColors.ground,
            onBackground = ChaiColors.ink,
            surface = ChaiColors.surface,
            onSurface = ChaiColors.ink,
            onSurfaceVariant = ChaiColors.inkSoft,
            surfaceContainer = ChaiColors.surfaceHigh,
            outline = ChaiColors.outline,
            outlineVariant = ChaiColors.line,
            error = ChaiColors.danger,
        ),
        typography = Typography(
            bodyLarge = ChaiType.body,
            bodyMedium = ChaiType.body,
            bodySmall = ChaiType.caption,
            labelLarge = ChaiType.strong,
        ),
        content = content,
    )
}
