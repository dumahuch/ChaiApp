package app.chaiapp.core.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.chaiapp.R
import app.chaiapp.close
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.isCutout
import app.chaiapp.core.tea.JarLevel
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.VesselKind
import app.chaiapp.core.tea.cakeStock
import app.chaiapp.core.tea.jarLevel
import app.chaiapp.core.tea.left
import app.chaiapp.core.tea.packTotal
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiPaint
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiType
import app.chaiapp.core.theme.colors
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext

/* Рисунки приложения. Каждый что-то сообщает: блин и чайница остаток, пиала крепость пролива. */

@DrawableRes
fun TeaType.readyPhoto(): Int? = when (this) {
    TeaType.Red -> R.drawable.photo_red
    TeaType.Green -> R.drawable.photo_green
    TeaType.White -> R.drawable.photo_white
    TeaType.Oolong -> R.drawable.photo_oolong
    TeaType.Gaba -> R.drawable.photo_gaba
    TeaType.Roasted -> R.drawable.photo_roasted
    TeaType.Shu -> R.drawable.photo_shu
    TeaType.Sheng -> R.drawable.photo_sheng
    TeaType.Herbal -> R.drawable.photo_herbal
    TeaType.Other -> null
}

/** Память снимков: список листается без повторного чтения с диска. */
private object PhotoCache : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

private fun loadPhoto(context: Context, own: File?, ready: Int?, width: Int): ImageBitmap? = runCatching {
    fun decode(options: BitmapFactory.Options) =
        if (own != null) BitmapFactory.decodeFile(own.path, options) else ready?.let { BitmapFactory.decodeResource(context.resources, it, options) }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    decode(bounds)
    val options = BitmapFactory.Options().apply {
        inScaled = false
        inSampleSize = 1
        while (bounds.outWidth / (inSampleSize * 2) >= width) inSampleSize *= 2
    }
    decode(options)?.asImageBitmap()
}.getOrNull()

/** Снимок чая: свой или готовый для типа. Пока грузится, видна подкраска типа. [widthPx]: насколько крупно показываем. */
@Composable
fun TeaPhoto(type: TeaType?, own: File?, widthPx: Int, modifier: Modifier = Modifier, description: String? = null, alignment: Alignment = Alignment.TopCenter) {
    val ready = type?.readyPhoto()
    Box(modifier.background(photoBack(type))) {
        if (own == null && ready == null) return@Box
        val context = LocalContext.current
        val key = "${own?.name ?: ready}/$widthPx"
        val still = LocalInspectionMode.current
        val photo by produceState(PhotoCache[key] ?: if (still) loadPhoto(context, own, ready, widthPx) else null, key) {
            if (PhotoCache[key] == null) {
                withContext(Dispatchers.IO) { loadPhoto(context, own, ready, widthPx) ?: loadPhoto(context, null, ready, widthPx) }
                    ?.let { PhotoCache.put(key, it) }
            }
            value = PhotoCache[key]
        }
        photo?.let { Image(it, description, Modifier.fillMaxSize(), alignment = alignment, contentScale = ContentScale.Crop) }
    }
}

/** Готовый рисунок вида посуды. */
@get:DrawableRes
val VesselKind.picture: Int
    get() = when (this) {
        VesselKind.Gaiwan -> R.drawable.vessel_art_gaiwan
        VesselKind.Yixing -> R.drawable.vessel_art_yixing
        VesselKind.Porcelain -> R.drawable.vessel_art_western
        VesselKind.Glass -> R.drawable.vessel_art_glass
        VesselKind.Mug -> R.drawable.vessel_art_mug
    }

/**
 * Рисунок посуды. Без фона он стоит как есть, а фото с фоном лежит в рамке. [own] null или не читается: готовый рисунок [ready].
 */
@Composable
fun VesselArt(own: File?, @DrawableRes ready: Int, size: Dp, description: String? = null) {
    val context = LocalContext.current
    val key = "vessel/${own?.name}"
    val still = LocalInspectionMode.current
    val picture by produceState(own?.let { PhotoCache[key] ?: if (still) loadPhoto(context, it, null, VESSEL_PX) else null }, key) {
        if (own != null && PhotoCache[key] == null) {
            withContext(Dispatchers.IO) { loadPhoto(context, own, null, VESSEL_PX) }?.let { PhotoCache.put(key, it) }
        }
        value = if (own == null) null else PhotoCache[key]
    }
    val shown = picture
    if (own == null || shown == null) {
        Image(ImageBitmap.imageResource(ready), description, Modifier.size(size))
    } else if (isCutout(own.name)) {
        Image(shown, description, Modifier.size(size))
    } else {
        Image(shown, description, Modifier.size(size).clip(if (size > ChaiSize.vessel) ChaiShape.field else ChaiShape.small), contentScale = ContentScale.Crop)
    }
}

/** Один размер на все места: крупнее 168 dp посуду не показывают. */
private const val VESSEL_PX = 480

/** Подкраска под фото. Тип ещё не выбран: просто светлое место. */
@Composable
private fun photoBack(type: TeaType?): Brush {
    val top = type?.colors?.calm ?: ChaiColors.surface
    val bottom = type?.colors?.tint ?: ChaiColors.groundDeep
    return remember(top, bottom) { Brush.verticalGradient(listOf(top, bottom)) }
}

/**
 * Пока ИИ рисует картинку чая, на её месте слонёнок с красками. [inset]: где его не заслонят
 * кнопки и карточки. Кто зовёт, сначала смотрит, включены ли питомцы.
 */
@Composable
fun PaintingElephant(inset: PaddingValues, modifier: Modifier = Modifier, description: String? = null) {
    Box(modifier) {
        Image(ImageBitmap.imageResource(R.drawable.elephant_paints), description, Modifier.fillMaxSize().padding(inset), contentScale = ContentScale.Fit)
    }
}

/** На широком окне от снимка видна полоса: берём ту, где чай и пиала. */
val WideAlignment: Alignment = BiasAlignment(0f, -0.2f)

/** В строке дневника видно сам чай, а не край стола. */
val RowAlignment: Alignment = BiasAlignment(-0.28f, 0.2f)

/** На полке: чай и пиала. */
val ShelfAlignment: Alignment = BiasAlignment(0f, -0.24f)

/** Насколько крупно читать снимок: строка, полоса на полке, страница чая. */
const val ROW_PX = 320
const val CELL_PX = 480
const val HERO_PX = 960

/** Остаток рисунком: у блина отломано выпитое, в чайнице виден уровень. */
@Composable
fun StockPicture(full: TeaFull) {
    if (!full.tea.type.cake) {
        val level = jarLevel(if (full.packTotal > 0) full.left / full.packTotal else 0.0)
        return JarPicture(level)
    }
    val cake = cakeStock(full.packs)
    if (cake == null) return Still(R.drawable.tea_cake_paper, Modifier.size(ChaiSize.stock))
    // Запас маленьким рядом, чуть заезжая на большой
    Row(horizontalArrangement = Arrangement.spacedBy(-ChaiSpace.s4), verticalAlignment = Alignment.Bottom) {
        if (cake.part >= UNTOUCHED) {
            Still(R.drawable.tea_cake_wrapped, Modifier.size(ChaiSize.stock))
        } else {
            CakePicture(cake.part.toFloat(), full.tea.type == TeaType.Sheng, ChaiSize.stock)
        }
        if (cake.spare) Still(R.drawable.tea_cake_wrapped, Modifier.size(ChaiSize.spare))
    }
}

/** Блин, от которого ещё не отламывали, лежит в обёртке. */
private const val UNTOUCHED = 0.999

@Composable
private fun Still(@DrawableRes picture: Int, modifier: Modifier) {
    Image(ImageBitmap.imageResource(picture), null, modifier)
}

/** Блин: отломано столько, сколько выпито. [part] от 0 до 1. */
@Composable
private fun CakePicture(part: Float, sheng: Boolean, size: Dp) {
    val cake = ImageBitmap.imageResource(if (sheng) R.drawable.tea_cake_sheng else R.drawable.tea_cake)
    Canvas(Modifier.size(size)) { drawCake(cake, part, sheng) }
}

private fun DrawScope.drawCake(cake: ImageBitmap, part: Float, sheng: Boolean) {
    val u = size.width / 100f
    fun image() = drawImage(cake, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
    if (part >= 0.985f) return image()
    // Излом неровный, но всегда один и тот же: иначе блин «дышал» бы при каждой перерисовке
    val jag = floatArrayOf(0f, 2.4f, -1.6f, 2.8f, -2.2f, 1.4f, -2.6f, 2f, -1.2f, 1.8f, 0f)
    val start = -1.183f
    val end = start - part * 2 * PI.toFloat()
    fun ray(angle: Float, side: Int) = jag.mapIndexed { i, q ->
        val r = i * 6.2f
        val n = q * side
        Offset((50 + r * cos(angle) - n * sin(angle)) * u, (50 + r * sin(angle) + n * cos(angle)) * u)
    }
    val a = ray(start, 1)
    val b = ray(end, -1)
    val piece = Path().apply {
        moveTo(a[0].x, a[0].y)
        a.drop(1).forEach { lineTo(it.x, it.y) }
        for (i in 0..40) {
            val q = start + (end - start) * i / 40
            lineTo((50 + 62 * cos(q)) * u, (50 + 62 * sin(q)) * u)
        }
        b.reversed().forEach { lineTo(it.x, it.y) }
        close()
    }
    clipPath(piece) {
        image()
        val edge = Path().apply {
            moveTo(a.last().x, a.last().y)
            a.reversed().drop(1).forEach { lineTo(it.x, it.y) }
            b.forEach { lineTo(it.x, it.y) }
        }
        clipPath(Path().apply { addOval(Rect(Offset(50 * u, 50 * u), 46 * u)) }) {
            drawPath(edge, if (sheng) ChaiPaint.shengEdge else ChaiPaint.cakeEdge, alpha = 0.55f, style = Stroke(3 * u))
        }
    }
    if (part < 0.95f) {
        for (i in 0 until 6) {
            val q = start + (1 - part) * 2 * PI.toFloat() * (0.15f + 0.7f * ((i * 37 % 60) / 60f))
            val r = 20f + i * 13 % 22
            val w = (1.4f + i % 3 * 0.6f) * u
            val h = (1f + i % 2 * 0.4f) * u
            val center = Offset((50 + r * cos(q)) * u, (50 + r * sin(q)) * u)
            val dark = if (sheng) ChaiPaint.shengCrumbDark else ChaiPaint.crumbDark
            val light = if (sheng) ChaiPaint.shengCrumbLight else ChaiPaint.crumbLight
            drawOval(if (i % 2 == 1) dark else light, center - Offset(w, h), Size(w * 2, h * 2))
        }
    }
}

/** Стеклянная чайница: уровень листа это остаток. */
@Composable
private fun JarPicture(level: JarLevel) {
    val picture = when (level) {
        JarLevel.Full -> R.drawable.jar_full
        JarLevel.Half -> R.drawable.jar_half
        JarLevel.Low -> R.drawable.jar_low
        JarLevel.Empty -> R.drawable.jar_empty
    }
    Box(Modifier.size(ChaiSize.stock), contentAlignment = Alignment.Center) { Still(picture, Modifier.fillMaxHeight().aspectRatio(360f / 562f)) }
}

/** Пиала трёх размеров: пролив и оценка на полке, оценка в дневнике, выбор оценки. */
enum class BowlSize(val side: Dp) { Small(ChaiSize.bowlSmall), Medium(ChaiSize.bowl), Large(ChaiSize.bowlLarge) }

/**
 * Чай в пиале. Без цифры это крепость пролива, с цифрой [text] оценка. [brew] null: пиала пустая.
 * [label]: что сказать вслух; рядом есть слова, и пиала молчит.
 */
@Composable
fun Bowl(brew: Color?, size: BowlSize = BowlSize.Small, text: String? = null, modifier: Modifier = Modifier, label: String? = null) {
    val cup = ImageBitmap.imageResource(R.drawable.tea_cup)
    Box(
        modifier.sizeIn(maxWidth = size.side, maxHeight = size.side).aspectRatio(1f).clearAndSetSemantics { if (label != null) contentDescription = label }.drawBehind {
            drawImage(cup, dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.Medium)
            if (brew == null) return@drawBehind
            val radius = this.size.width * 0.36f
            drawCircle(brew, radius, alpha = 0.92f)
            val glint = Size(radius * 0.52f, radius * 0.28f)
            val at = Offset(center.x - radius * 0.64f, center.y - radius * 0.76f)
            rotate(-30f, at + Offset(glint.width / 2, glint.height / 2)) { drawOval(ChaiPaint.glint, at, glint) }
        },
        contentAlignment = Alignment.Center,
    ) {
        if (text != null) {
            val style = when (size) {
                BowlSize.Small -> ChaiType.bowlSmall
                BowlSize.Medium -> ChaiType.bowl
                BowlSize.Large -> ChaiType.bowlLarge
            }
            Text(text, style = style, color = if (brew == null) ChaiColors.ink else ChaiColors.onAccent, maxLines = 1, softWrap = false)
        }
    }
}

private val stains = intArrayOf(R.drawable.stain_1, R.drawable.stain_2, R.drawable.stain_3, R.drawable.stain_4)

/**
 * След от кружки: заполняется по кругу цветом настоя. Четыре настоящих следа идут по очереди,
 * дальше с поворотом, поэтому у пролива с тем же [seed] след всегда один и тот же.
 * [part] читается при рисовании: плавный ход не пересобирает экран.
 */
@Composable
fun StainRing(brew: Color, seed: Int, modifier: Modifier = Modifier, part: () -> Float) {
    val stain = ImageBitmap.imageResource(stains[(seed - 1) % stains.size])
    val turn = (seed - 1) / stains.size * 137.5f
    val color = remember(brew) { ColorFilter.tint(brew) }
    Canvas(modifier) {
        // Брызги выходят за кольцо, поэтому рисунок крупнее места под него
        val side = size.minDimension * 1.208f
        val corner = Offset(center.x - side / 2, center.y - side / 2)
        val area = Rect(corner, Size(side, side))
        fun paint(alpha: Float, mask: DrawScope.() -> Unit = {}) = drawIntoCanvas { canvas ->
            canvas.saveLayer(area, Paint().apply { this.alpha = alpha })
            rotate(turn) {
                // Дважды: одного слоя не хватает на плотный настой
                repeat(2) {
                    drawImage(stain, dstOffset = IntOffset(corner.x.toInt(), corner.y.toInt()), dstSize = IntSize(side.toInt(), side.toInt()), colorFilter = color)
                }
            }
            mask()
            canvas.restore()
        }
        val p = part().coerceIn(0f, 1f)
        paint(0.15f)
        if (p >= 1f) {
            paint(1f)
        } else if (p > 0f) {
            paint(1f) {
                // Мокрая кромка: последние градусы тают
                val solid = ChaiColors.ink
                val none = solid.copy(alpha = 0f)
                val start = min(0.006f, p * 0.3f) * min(1f, (1 - p) * 12)
                val edge = p - min(0.02f, p * 0.5f)
                val sweep = Brush.sweepGradient(0f to none, start to solid, edge to solid, p to none, 1f to none, center = center)
                rotate(-90f) { drawRect(sweep, corner, area.size, blendMode = BlendMode.DstIn) }
            }
        }
    }
}

/**
 * Готовый мелкий след в неделе и месяце: тот же рисунок, что у [StainRing], но целиком и без
 * промежуточных холстов, потому что на экране их десятки.
 */
@Composable
fun Stain(type: TeaType, seed: Int, modifier: Modifier = Modifier) {
    val stain = ImageBitmap.imageResource(stains[(seed - 1) % stains.size])
    val turn = (seed - 1) / stains.size * 137.5f
    val color = remember(type) { ColorFilter.tint(type.colors.brew) }
    Canvas(modifier) {
        val side = (size.minDimension * 1.208f).toInt()
        val corner = IntOffset((center.x - side / 2f).toInt(), (center.y - side / 2f).toInt())
        rotate(turn) {
            // Трижды: тонкой линии на маленьком следе не видно
            repeat(3) { drawImage(stain, dstOffset = corner, dstSize = IntSize(side, side), colorFilter = color) }
        }
    }
}

/** Шаги чаепития листьями: впереди скрученные, сейчас раскрывается, позади раскрытые. [current] меньше нуля: проливы ещё впереди. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeafSteps(current: Int, count: Int, description: String, modifier: Modifier = Modifier) {
    FlowRow(
        modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(ChaiSpace.s1, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(ChaiSpace.s1),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val leaf = if (index < current) R.drawable.leaf_2 else if (index == current) R.drawable.leaf_1 else R.drawable.leaf_0
            Image(ImageBitmap.imageResource(leaf), null, Modifier.size(ChaiSize.leaf))
        }
    }
}

/** Питомцы включены в настройках. Выключенные не рисуются нигде, и слова о них меняются на простые. */
val LocalPets = staticCompositionLocalOf { true }

/** Питомец в сценке: на низком экране меньше, чтобы кнопки оставались видны. */
@Composable
fun ScenePet(@DrawableRes still: Int, description: String, @RawRes live: Int? = null) {
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val height = if (isLowWindow()) window * 0.28f else minOf(ChaiSize.petHigh, window * 0.3f)
    Box(Modifier.width(ChaiSize.pet).height(height), contentAlignment = Alignment.Center) { Pet(still, ChaiSize.pet, description, live = live, height = height) }
}

/** Питомец: рисунок не шире [width] и не выше [height]. */
@Composable
fun Pet(@DrawableRes still: Int, width: Dp, description: String, modifier: Modifier = Modifier, @RawRes live: Int? = null, height: Dp = Dp.Unspecified) {
    if (!LocalPets.current) return
    val image = ImageBitmap.imageResource(still)
    val ratio = image.width.toFloat() / image.height
    val side = if (height == Dp.Unspecified) width else minOf(width, height * ratio)
    val frame = modifier.width(side).aspectRatio(ratio)
    val moving = live != null && !LocalInspectionMode.current && !LocalStill.current && ValueAnimator.areAnimatorsEnabled()
    if (moving) LivePicture(live, still, description, frame) else Image(image, description, frame)
}

/** Живой рисунок. Пока он читается или не прочитался, на его месте обычный. */
@Composable
private fun LivePicture(@RawRes live: Int, @DrawableRes still: Int, description: String, modifier: Modifier) {
    val context = LocalContext.current
    val drawable by produceState<AnimatedImageDrawable?>(null, live) {
        value = withContext(Dispatchers.IO) {
            runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.resources, live)) as? AnimatedImageDrawable }.getOrNull()
        }
    }
    val ready = drawable
    if (ready == null) {
        Image(ImageBitmap.imageResource(still), description, modifier)
        return
    }
    var frame by remember { mutableIntStateOf(0) }
    DisposableEffect(ready) {
        val handler = Handler(Looper.getMainLooper())
        ready.callback = object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) {
                frame++
            }

            override fun scheduleDrawable(who: Drawable, what: Runnable, at: Long) {
                handler.postAtTime(what, who, at)
            }

            override fun unscheduleDrawable(who: Drawable, what: Runnable) = handler.removeCallbacks(what, who)
        }
        ready.start()
        onDispose {
            ready.stop()
            ready.callback = null
            handler.removeCallbacksAndMessages(ready)
        }
    }
    // Живой рисунок называется так же, как неподвижный: иначе программа чтения с экрана его не видит
    Canvas(modifier.semantics { contentDescription = description }) {
        // Чтение счётчика и есть подписка: новый кадр перерисовывает только этот рисунок
        if (frame >= 0) {
            ready.setBounds(0, 0, size.width.toInt(), size.height.toInt())
            drawIntoCanvas { ready.draw(it.nativeCanvas) }
        }
    }
}

/** Чайная жаба из глины: чем больше чаепитий, тем темнее. Полный загар к [TOAD_FULL]. */
@Composable
fun ToadPicture(count: Int, description: String, modifier: Modifier = Modifier) {
    val new = ImageBitmap.imageResource(R.drawable.pet_toad_new)
    val old = ImageBitmap.imageResource(R.drawable.pet_toad_old)
    Box(modifier.aspectRatio(new.width.toFloat() / new.height).semantics { contentDescription = description }) {
        Image(new, null, Modifier.fillMaxSize())
        Image(old, null, Modifier.fillMaxSize(), alpha = (count / TOAD_FULL.toFloat()).coerceIn(0f, 1f))
    }
}

const val TOAD_FULL = 105
