package app.chaiapp.core.theme

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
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
import kotlin.math.max
import kotlin.math.min

/*
 * Значения из дизайн-кода (project/tokens.json). Это единственное место в приложении,
 * где заданы цвета, размеры текста, скругления и размеры частей. Проверка DesignRulesTest это стережёт.
 */

object ChaiColors {
    val ground = Color(0xFFF1F5F3)
    val groundDeep = Color(0xFFDFE8E4)
    val surface = Color(0xFFF9FBFA)
    val ink = Color(0xFF1E2A28)
    val inkSoft = Color(0xFF53605C)
    val line = Color(0x1F1E2A28)
    val outline = Color(0xFF6C7974)
    val accent = Color(0xFF632D1E)
    val accentInk = Color(0xFF7C3B27)
    val onAccent = Color(0xFFFFFFFF)
    val danger = Color(0xFF9B1B30)

    /** Затемнение под шторкой. */
    val scrim = Color(0x661E2A28)

    /** Только фон значка приложения и его кружка в настройках. */
    val iconGround = Color(0xFFF5E9D0)
}

/** Цвета одного типа чая. [tint]: карточка на полке, строка дневника, фон его страниц. [brew]: настой первого пролива. */
class TeaColors(val tint: Color, val brew: Color) {
    /** Лист на странице чая: три части surface, одна часть tint. */
    val leaf: Color = lerp(ChaiColors.surface, tint, 0.25f)

    /** Низ фона на страницах этого чая. */
    val deep: Color = lerp(ChaiColors.groundDeep, tint, 0.4f)

    /** Середина спокойного фона: таймер. */
    val calm: Color = lerp(ChaiColors.surface, tint, 0.3f)
}

private val teaColors = mapOf(
    TeaType.Red to TeaColors(Color(0xFFEBD9D4), Color(0xFF9A3B16)),
    TeaType.Green to TeaColors(Color(0xFFDCE6D8), Color(0xFF6E6614)),
    TeaType.White to TeaColors(Color(0xFFE5E8DE), Color(0xFF7F5D14)),
    TeaType.Oolong to TeaColors(Color(0xFFD7E4E2), Color(0xFF75630F)),
    TeaType.Gaba to TeaColors(Color(0xFFE3DBE2), Color(0xFF8A4818)),
    TeaType.Roasted to TeaColors(Color(0xFFEADFD3), Color(0xFF8A4416)),
    TeaType.Shu to TeaColors(Color(0xFFE3DCD7), Color(0xFF4E2417)),
    TeaType.Sheng to TeaColors(Color(0xFFE2E4D0), Color(0xFF7A5A12)),
    TeaType.Herbal to TeaColors(Color(0xFFECE4CD), Color(0xFF85590A)),
    TeaType.Other to TeaColors(Color(0xFFE4E8E5), Color(0xFF7A5230)),
)
val TeaType.colors: TeaColors get() = teaColors.getValue(this)

/** Настой пролива [index] из [count]: от brew к brewPale. Одно правило и для пиалы, и для следа на таймере. */
fun TeaType.brewAt(index: Int, count: Int): Color =
    lerp(colors.brew, ChaiPaint.brewPale, min(1f, 0.78f * index / max(6, count - 1)))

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
    val glint = Color(0x40FFFFFF)

    /** Мягкая тень под черепахой на подносе. */
    val underPet = Color(0xFF422612)
}

object ChaiSpace {
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s6 = 24.dp
    val s8 = 32.dp
}

/** Размер каждой картинки, круга и кнопки. Число без имени на экране это ошибка. */
object ChaiSize {
    val touch = 48.dp
    val main = 56.dp

    /** Видимая высота овала. Нажимается всё равно [touch]. */
    val pill = 40.dp
    val icon = 24.dp
    val iconSmall = 20.dp
    val hairline = 1.dp
    val stroke = 2.dp

    /** Нижняя панель: высота, круглая кнопка, насколько она выступает, раздел, вырез. */
    val navBar = 84.dp
    val go = 64.dp
    val goRise = 28.dp
    val rail = 96.dp
    val notchHalf = 57.dp
    val notchDeep = 40.dp

    /** Запас под концом списка: панель, круглая кнопка и воздух. */
    val underNav = 140.dp

    val leaf = 28.dp
    val bowlSmall = 36.dp
    val bowl = 44.dp
    val bowlLarge = 56.dp

    /** Место под одну пиалу на экране оценки. */
    val rateCell = 64.dp
    val vesselSmall = 32.dp
    val vessel = 40.dp

    /** Посуда на полке и вверху своей страницы. */
    val vesselLarge = 96.dp
    val vesselHero = 168.dp
    val stainDay = 44.dp
    val stock = 56.dp
    val spare = 36.dp
    val iconPick = 64.dp
    val iconRow = 32.dp

    /** Овал с числом в строке не уже этого. */
    val stepper = 124.dp

    /** Два овала или два поля встают рядом, если каждому хватает этой ширины (растёт со шрифтом). */
    val pairColumn = 132.dp
    val fieldColumn = 124.dp
    val shotColumn = 110.dp
    val duoColumn = 130.dp

    val ring = 300.dp
    val profileRing = 240.dp
    val profileArc = 8.dp
    val profileDot = 10.dp
    val profileAxis = 20.dp
    val rest = 360.dp
    val restWay = 196.dp

    val photoHero = 290.dp
    val photoHeroLow = 190.dp
    val photoBig = 200.dp
    val photoSmall = 112.dp
    val photoRow = 112.dp

    /** Где в строке дневника начинается текст поверх растаявшего фото. */
    val photoRowText = 100.dp
    val row = 88.dp

    /** Сколько места нужно тексту записи, чтобы оценка стояла рядом, а не под ним. */
    val rowText = 96.dp
    val shotSlot = 148.dp

    /** Насколько ниже верха экрана начинается первый лист поверх фото; при форме выше стоит кнопка «Своё фото». */
    val overPhoto = 172.dp
    val overPhotoLow = 96.dp
    val overPhotoForm = 128.dp
    val overPhotoFormLow = 72.dp

    val pet = 220.dp
    val petHigh = 200.dp
    val petToad = 150.dp
    val petMoney = 116.dp
    val petLens = 68.dp

    val switchWidth = 52.dp
    val switchHeight = 32.dp
    val switchOn = 22.dp
    val switchOff = 16.dp

    val head = 64.dp
    val content = 640.dp
    val sheet = 520.dp
    val dock = 440.dp

    /** Карточка на полке не уже этого: на телефоне и на широком окне. */
    val shelfCell = 132.dp
    val shelfCellWide = 168.dp

    /** Сообщение не закрывает кнопки: над панелью или одной кнопкой, над двумя рядами, в низком окне. */
    val snack = 120.dp
    val snackTwo = 176.dp
    val snackLow = 76.dp

    /** На сколько страница въезжает сбоку. */
    val slide = 30.dp

    /** От этой ширины разделы стоят слева, а не внизу. */
    val wideFrom = 600.dp

    /** Ниже этой высоты телефон лежит на боку. */
    val lowBelow = 480.dp
}

/** Объяснение поверх экрана: отступы окна, хвостик, пределы, с которых подсказка плотнее. */
object ChaiTour {
    val pad = 8.dp
    val gap = 16.dp
    val gapTight = 12.dp
    val margin = 12.dp
    val marginTight = 8.dp
    val edge = 4.dp
    val frame = 3.dp
    val tailHalf = 10.dp
    val tailLong = 9.dp
    val tailInset = 28.dp
    val keepMin = 56.dp
    val keepMax = 130.dp
    val cornerMin = 18.dp
    val almostRound = 6.dp
    val tightBelow = 660.dp
    val narrowBelow = 360.dp
    val roundBelow = 120.dp
    val sideMin = 260.dp
    val sideWidth = 360.dp
    val tipMin = 180.dp

    /** Сколько места под подсказку просить у прокрутки. */
    val room = 260.dp
}

object ChaiShape {
    val field = RoundedCornerShape(14.dp)

    /** Мелкое фото посуды в строке. */
    val small = RoundedCornerShape(8.dp)
    val card = RoundedCornerShape(20.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val pill = CircleShape

    /** Те же скругления числом: для окна подсказки в объяснении. */
    val fieldCorner = 14.dp
    val cardCorner = 20.dp
    val sheetCorner = 28.dp
}

/** Сколько длится движение, мс: нажатие и выбор; шторка и смена экрана. */
object ChaiMotion {
    const val TAP = 150
    const val MOVE = 250
}

private val Serif = FontFamily(Font(R.font.alegreya_semibold, FontWeight.SemiBold))
private val Sans = FontFamily(
    Font(R.font.commissioner_regular, FontWeight.Normal),
    Font(R.font.commissioner_semibold, FontWeight.SemiBold),
)

/** Цифры прописные: в тексте Alegreya по умолчанию строчные, они прыгают по высоте. */
private const val LINING = "lnum"
private const val EVEN = "lnum, tnum"

private fun style(family: FontFamily, size: TextUnit, height: TextUnit, weight: FontWeight) =
    TextStyle(fontFamily = family, fontSize = size, lineHeight = height, fontWeight = weight, fontFeatureSettings = LINING)

/** Крупные буквы при увеличении шрифта растут слабее текста: иначе заголовок занимает весь экран. */
@Composable
private fun growingSlowly(size: Int, height: Int): TextStyle {
    val density = LocalDensity.current
    val factor = 1 + (density.fontScale - 1) * 0.4f
    return with(density) { style(Serif, (size * factor).dp.toSp(), (height * factor).dp.toSp(), FontWeight.SemiBold) }
}

/** Буквы внутри рисунка: не растут, иначе выйдут за него. */
@Composable
private fun fixed(family: FontFamily, size: Int, height: Int, weight: FontWeight) =
    with(LocalDensity.current) { style(family, size.dp.toSp(), height.dp.toSp(), weight) }

object ChaiType {
    val timer: TextStyle @Composable get() = growingSlowly(88, 92).copy(fontFeatureSettings = EVEN)
    val display: TextStyle @Composable get() = growingSlowly(34, 40)
    val title: TextStyle @Composable get() = growingSlowly(26, 32)
    val card: TextStyle @Composable get() = growingSlowly(19, 24)

    /** Слова внутри следа на таймере растут как заголовок. */
    val ring: TextStyle
        @Composable get() = growingSlowly(16, 24).copy(fontFamily = Sans, fontWeight = FontWeight.Normal)

    /** Числа в клетках месяца не растут вместе со шрифтом: иначе слипнутся. */
    val day: TextStyle @Composable get() = fixed(Sans, 16, 24, FontWeight.Normal).copy(fontFeatureSettings = EVEN)

    /** Время в круглой кнопке. */
    val go: TextStyle @Composable get() = fixed(Sans, 16, 24, FontWeight.SemiBold).copy(fontFeatureSettings = EVEN)

    /** Оценка в пиале трёх размеров. */
    val bowlSmall: TextStyle @Composable get() = fixed(Serif, 16, 16, FontWeight.SemiBold)
    val bowl: TextStyle @Composable get() = fixed(Serif, 19, 19, FontWeight.SemiBold)
    val bowlLarge: TextStyle @Composable get() = fixed(Serif, 26, 26, FontWeight.SemiBold)

    val strong = style(Sans, 16.sp, 24.sp, FontWeight.SemiBold)
    val body = style(Sans, 16.sp, 24.sp, FontWeight.Normal)
    val label = style(Sans, 14.sp, 20.sp, FontWeight.SemiBold)
    val caption = style(Sans, 14.sp, 20.sp, FontWeight.Normal)
}

/** Две тени: карточка лежит на тумане, главная кнопка и сообщения парят. */
fun Modifier.cardShadow(shape: Shape = ChaiShape.card): Modifier = this
    .dropShadow(shape, Shadow(radius = 2.dp, color = ChaiColors.ink, offset = DpOffset(0.dp, 1.dp), alpha = 0.05f))
    .dropShadow(shape, Shadow(radius = 24.dp, spread = (-16).dp, color = ChaiColors.ink, offset = DpOffset(0.dp, 12.dp), alpha = 0.45f))

fun Modifier.floatShadow(shape: Shape = ChaiShape.pill): Modifier = this
    .dropShadow(shape, Shadow(radius = 4.dp, color = ChaiColors.ink, offset = DpOffset(0.dp, 2.dp), alpha = 0.08f))
    .dropShadow(shape, Shadow(radius = 22.dp, spread = (-10).dp, color = ChaiColors.ink, offset = DpOffset(0.dp, 14.dp), alpha = 0.5f))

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
            surfaceContainer = ChaiColors.surface,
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
    ) {
        // У края прокрутки ничего не тянется, как желе: список просто останавливается
        CompositionLocalProvider(LocalOverscrollFactory provides null, content = content)
    }
}
