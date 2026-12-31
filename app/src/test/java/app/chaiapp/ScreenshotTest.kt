package app.chaiapp

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import app.chaiapp.core.data.BackupFailed
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.data.Draft
import app.chaiapp.core.data.OwnVessel
import app.chaiapp.core.data.Prefs
import app.chaiapp.core.data.SortOrder
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TimerSound
import app.chaiapp.core.data.Tweak
import app.chaiapp.core.data.VesselPick
import app.chaiapp.core.data.toJson
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.VesselKind
import app.chaiapp.core.tea.inOwn
import app.chaiapp.core.tea.seconds
import app.chaiapp.core.tea.vesselsFor
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.theme.ChaiTheme
import app.chaiapp.core.ui.Bowl
import app.chaiapp.core.ui.KindSheet
import app.chaiapp.core.ui.LocalDishes
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.SheetBody
import app.chaiapp.core.ui.SheetHandle
import app.chaiapp.core.ui.StockPicture
import app.chaiapp.core.ui.VesselSheet
import app.chaiapp.core.ui.fog
import app.chaiapp.core.ui.numberText
import app.chaiapp.feature.brew.BrewClock
import app.chaiapp.feature.brew.BrewSession
import app.chaiapp.feature.brew.FinishSheet
import app.chaiapp.feature.brew.Phase
import app.chaiapp.feature.brew.RingSheet
import app.chaiapp.feature.brew.StepKind
import app.chaiapp.feature.brew.TimerActions
import app.chaiapp.feature.brew.TimerScreen
import app.chaiapp.feature.brew.TimerState
import app.chaiapp.feature.card.CardActions
import app.chaiapp.feature.card.CardScreen
import app.chaiapp.feature.card.PackSheet
import app.chaiapp.feature.diary.BrewActions
import app.chaiapp.feature.diary.BrewSheet
import app.chaiapp.feature.diary.HistoryScreen
import app.chaiapp.feature.diary.LogScreen
import app.chaiapp.feature.diary.dayOf
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormActions
import app.chaiapp.feature.form.FormAi
import app.chaiapp.feature.form.FormScreen
import app.chaiapp.feature.form.FormState
import app.chaiapp.feature.form.LeaveSheet
import app.chaiapp.feature.form.TypeSheet
import app.chaiapp.feature.home.HomeScreen
import app.chaiapp.feature.home.QuickSheet
import app.chaiapp.feature.home.ShelfActions
import app.chaiapp.feature.home.ShelfFilter
import app.chaiapp.feature.home.ShelfSide
import app.chaiapp.feature.home.ShelfUi
import app.chaiapp.feature.home.Tab
import app.chaiapp.feature.home.buildShelf
import app.chaiapp.feature.probe.ProbeContent
import app.chaiapp.feature.rate.RateActions
import app.chaiapp.feature.rate.RateScreen
import app.chaiapp.feature.rate.RateSubject
import app.chaiapp.feature.settings.AppIcon
import app.chaiapp.feature.settings.BackupActions
import app.chaiapp.feature.settings.BackupProblem
import app.chaiapp.feature.settings.BackupScreen
import app.chaiapp.feature.settings.BackupState
import app.chaiapp.feature.settings.CurrencySheet
import app.chaiapp.feature.settings.IconSheet
import app.chaiapp.feature.settings.ProblemSheet
import app.chaiapp.feature.settings.RestoreAsk
import app.chaiapp.feature.settings.RestoreSheet
import app.chaiapp.feature.settings.SettingsActions
import app.chaiapp.feature.settings.SettingsScreen
import app.chaiapp.feature.settings.SoundSheet
import app.chaiapp.feature.settings.TourSheet
import app.chaiapp.feature.update.Release
import app.chaiapp.feature.update.UpdateSheet
import app.chaiapp.feature.update.UpdateState
import app.chaiapp.feature.stand.Samples
import app.chaiapp.feature.tour.TourOffer
import app.chaiapp.feature.vessel.DeleteVesselSheet
import app.chaiapp.feature.vessel.LeaveVesselSheet
import app.chaiapp.feature.vessel.VesselActions
import app.chaiapp.feature.vessel.VesselForm
import app.chaiapp.feature.vessel.VesselScreen
import app.chaiapp.feature.vessel.VesselWork
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Снимки на разных окнах и размерах шрифта. Файлы: app/build/screenshots.
 * Только снимки идут на Android 16: на 17 в Robolectric снимок бывает пустым или от прошлого кадра
 * (robolectric#11392, roborazzi#912). Остальные тесты идут на 17. Починят: убрать [Config] здесь и в TourShots.
 */
@Config(sdk = [36])
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class Shots {
    protected val DAY = 24 * 60 * 60 * 1000L

    protected val windows = mapOf(
        "narrow" to "w320dp-h640dp-420dpi",
        "phone" to "w412dp-h915dp-420dpi",
        "square" to "w673dp-h720dp-420dpi",
        "wide" to "w915dp-h412dp-land-420dpi",
    )

    protected val now = 1_798_000_000_000

    /** Часы на снимках одни и те же на любом компьютере. */
    @Before
    fun sameClockEverywhere() = TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))

    private val attempts = 8

    protected fun shoot(name: String, english: Boolean = true, on: Set<String> = windows.keys, content: @Composable () -> Unit) {
        for (language in listOf("ru", "en")) {
            for ((window, qualifiers) in windows) {
                for (scale in listOf(1.0f, 1.3f, 2.0f)) {
                    if (window !in on) continue
                    if (QUICK && (language != "ru" || window != "phone" || scale != 1.0f)) continue
                    // Английский и крупный шрифт на всех окнах ни к чему: хватает телефона и узкого
                    if (language == "en" && (!english || window !in listOf("phone", "narrow") || scale > 1.3f)) continue
                    RuntimeEnvironment.setQualifiers("$language-$qualifiers")
                    RuntimeEnvironment.setFontScale(scale)
                    take("$name-$window-$language-$scale") {
                        Box(Modifier.fillMaxSize().fog()) { content() }
                    }
                }
            }
        }
    }

    /** Высокое окно: видно и то, что на телефоне ниже сгиба. */
    protected fun shootLong(name: String, content: @Composable () -> Unit) {
        for (scale in listOf(1.0f, 2.0f)) {
            if (QUICK && scale != 1.0f) continue
            RuntimeEnvironment.setQualifiers("ru-w412dp-h2600dp-420dpi")
            RuntimeEnvironment.setFontScale(scale)
            take("long-$name-$scale", content)
        }
    }

    private fun take(name: String, content: @Composable () -> Unit) {
        val file = File("build/screenshots/$name.png")
        // Пустой снимок ничего не проверяет: если он всё же вышел, снимаем ещё раз и в конце падаем
        for (attempt in 1..attempts) {
            captureRoboImage(file) {
                // Снимок делается сразу: картинки читаются без очереди, кот стоит на месте
                CompositionLocalProvider(LocalInspectionMode provides true) { ChaiTheme(content) }
            }
            val corner = BitmapFactory.decodeFile(file.path).getPixel(5, 5)
            if (corner ushr 24 == 255) {
                Golden.check(name, file)
                return
            }
            println("$name: пустой снимок, попытка $attempt")
            System.gc()
            System.runFinalization()
            Thread.sleep(500L * attempt)
        }
        fail("$name: снимок пустой")
    }

    protected fun shelf(teas: List<TeaFull>, drafts: List<Draft> = emptyList(), filter: ShelfFilter = ShelfFilter.All, query: String = "") =
        buildShelf(teas, drafts, SortOrder.Recent, filter, query, Locale.forLanguageTag("ru")) { it.name }

    @Composable
    protected fun Home(ui: ShelfUi, tab: Tab = Tab.Teas, brews: List<BrewFull> = emptyList(), clock: String? = null, toad: Int = 0, side: ShelfSide = ShelfSide.Teas) =
        HomeScreen(ui, ui.query, { File(it) }, now, ShelfActions(), tab, {}, brews, clock?.let { { it } }, toad, side)

    /** Своя посуда для снимков: рисунок, фото в рамке и та, которую ещё рисуют. */
    protected val dishes = listOf(
        OwnVessel(1, "Белый чайник", VesselKind.Porcelain, true, 150, pick = VesselPick.Art, shot = "shot-white.jpg", art = "white.webp"),
        OwnVessel(2, "Селадон", VesselKind.Gaiwan, true, 110, pick = VesselPick.Art, art = "celadon.webp"),
        OwnVessel(3, "Зимняя кружка с длинным именем", VesselKind.Mug, false, 350, pick = VesselPick.Art, art = "winter.webp"),
        OwnVessel(4, "Стеклянный", VesselKind.Glass, false, 300, pick = VesselPick.Shot, shot = "shot-glass.jpg"),
        OwnVessel(5, "Новый", VesselKind.Yixing, true, 120, pick = VesselPick.Art, shot = "shot-white.jpg"),
    )
    protected val pictures = { name: String -> File("src/test/pictures", name) }

    @Composable
    protected fun Dishes(content: @Composable () -> Unit) = CompositionLocalProvider(LocalDishes provides app.chaiapp.core.ui.Dishes(dishes, drawing = setOf(5L), photo = pictures), content = content)

    /** Записи стенда так, как их отдаёт база. */
    protected fun diaryOf(teas: List<TeaFull>): List<BrewFull> =
        Samples.brews(now).mapIndexed { i, (tea, brew) -> BrewFull(brew.copy(id = i + 1L), teas[tea].tea) }

    @Composable
    protected fun Card(full: TeaFull, clock: String? = null, brews: List<Brew> = emptyList(), drawing: Boolean = false) =
        CardScreen(full, "€", { File(it) }, now, CardActions(), clock?.let { { it } }, brews = brews, drawing = drawing)

    @Composable
    protected fun Form(form: FormState) = FormScreen(form, "€", { File(it) }, false, null, {}, FormActions(), shops = listOf("Чайная лавка", "Moychay", "Yunnan Sourcing"))

    /** Шторка живёт в отдельном окне, поэтому на снимке стоит её содержимое на том же фоне. */
    @Composable
    protected fun Sheet(content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().background(ChaiColors.surface)) {
        SheetBody {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { SheetHandle() }
            content()
        }
    }

    protected val format = { value: Double -> numberText(value, Locale.forLanguageTag("ru")) }
}

/** Быстрый просмотр: по одному снимку на экран, `./gradlew testDebugUnitTest -Pquick`. */
private val QUICK = System.getProperty("shots.quick") == "true"

class ShelfShots : Shots() {
    @Test
    fun home() = shoot("home") { Home(shelf(Samples.teas(now))) }

    @Test
    fun homeMany() = shoot("home-many", english = false) {
        val draft = FormState().with(Field.Name, "Лао Ча Тоу").withType(TeaType.Shu, format)
        Home(shelf(Samples.many(now), listOf(Draft(1, now, draft.toJson()), Draft(2, now, "битый"))))
    }

    @Test
    fun homeVessels() = shoot("home-vessels") { Dishes { Home(shelf(Samples.teas(now)), side = ShelfSide.Vessels) } }

    @Test
    fun homeVesselsEmpty() = shoot("home-vessels-empty") { Home(shelf(Samples.teas(now)), side = ShelfSide.Vessels) }

    @Test
    fun homeEmpty() = shoot("home-empty") { Home(shelf(emptyList())) }

    @Test
    fun homeNotFound() = shoot("home-notfound", english = false) { Home(shelf(Samples.many(now), query = "матча")) }

    @Test
    fun homeArchive() = shoot("home-archive", english = false) { Home(shelf(Samples.teas(now), filter = ShelfFilter.Archive)) }

    @Test
    fun diaryEmpty() = shoot("diary-empty", english = false) { Home(shelf(Samples.teas(now)), Tab.Diary) }
}

class TimerShots : Shots() {
    /** Часы стоят: на снимке всегда одно и то же мгновение. */
    private val clock = object : BrewClock() {
        override fun elapsed() = 1_000_000L
        override fun wall() = now
    }
    private val teas = Samples.teas(now)

    /** Дойти до шага [at] и остановиться, когда прошла [part] его времени. */
    private fun session(full: TeaFull, at: Int, part: Float = 0f, phase: Phase = Phase.Running): BrewSession {
        val opened = BrewSession.of(full, clock)!!
        val total = opened.steps[at].seconds * 1000L
        val left = if (phase == Phase.Done) 0 else (total * (1 - part)).toLong()
        val log = opened.steps.take(at).filter { it.kind == StepKind.Brew }.associate { it.index to it.seconds }
        return opened.copy(at = at, phase = phase, total = total, left = left, endAt = clock.elapsed() + left, log = log)
    }

    @Composable
    private fun Timer(full: TeaFull, session: BrewSession) = TimerScreen(session, full.tea, clock::elapsed, TimerActions())

    @Test
    fun timer() = shoot("timer") { Timer(teas[0], session(teas[0], 4, 0.6f)) }

    @Test
    fun timerDone() = shoot("timer-done", english = false, on = setOf("phone", "narrow")) { Timer(teas[3], session(teas[3], 2, phase = Phase.Done)) }

    @Test
    fun timerLast() = shoot("timer-last", english = false, on = setOf("phone", "wide")) { Timer(teas[1], session(teas[1], 1, phase = Phase.Done)) }

    @Test
    fun timerStart() = shoot("timer-start", english = false, on = setOf("phone")) { Timer(teas[5], session(teas[5], 0, phase = Phase.Waiting)) }

    @Test
    fun timerRest() = shoot("timer-rest") { Timer(teas[0], session(teas[0], 1, 0.55f)) }

    @Test
    fun timerLongNumbers() = shoot("timer-long", english = false, on = setOf("phone", "narrow")) {
        Timer(teas[1], session(teas[1], 0).let { it.copy(total = 1_200_000, left = 754_000, endAt = clock.elapsed() + 754_000) })
    }
}

class DiaryShots : Shots() {
    private val teas = Samples.teas(now)

    private fun subject(old: Brew? = null) = RateSubject("Шу «Мэнхай»", TeaType.Shu, 6.0, Vessel.Gaiwan, 100, 7, old)

    @Test
    fun rate() = shoot("rate") { RateScreen(subject(), 0, "", false, RateActions()) }

    @Test
    fun rateChosen() = shoot("rate-chosen", english = false, on = setOf("phone", "wide")) {
        RateScreen(subject(Samples.brews(now)[0].second), 4, "Густой, какао с третьего пролива", true, RateActions())
    }

    @Test
    fun diary() = shoot("diary") { Home(shelf(teas), Tab.Diary, diaryOf(teas), clock = "0:12", toad = Samples.TOAD) }

    @Test
    fun diaryLong() = shootLong("diary") { Home(shelf(teas), Tab.Diary, diaryOf(teas), toad = 120) }

    /** Записи были, но не на этой неделе: вместо кота жаба. */
    @Test
    fun diaryQuietWeek() = shoot("diary-quiet", english = false, on = setOf("phone")) {
        Home(shelf(teas), Tab.Diary, diaryOf(teas).filter { it.brew.at < now - 8 * DAY }, toad = 3)
    }

    @Composable
    private fun History(selected: LocalDate?) =
        HistoryScreen(diaryOf(teas), YearMonth.from(dayOf(now)), selected, now, { File(it) }, {}, {}, {}, {})

    @Test
    fun history() = shoot("history") { History(dayOf(now - DAY)) }

    @Test
    fun historyLong() = shootLong("history") { History(dayOf(now - 9 * DAY)) }

    @Test
    fun log() = shoot("log", on = setOf("phone", "narrow", "wide")) {
        LogScreen(teas[0].tea, diaryOf(teas).filter { it.brew.teaId == teas[0].tea.id }.map { it.brew }, false, now, {}, {}, {})
    }

    @Test
    fun sheetBrew() = shoot("sheet-brew", on = setOf("phone", "narrow", "wide")) {
        Sheet { BrewSheet(diaryOf(teas)[0], now, false, BrewActions()) }
    }

    @Test
    fun sheetBrewAuto() = shoot("sheet-brew-auto", english = false, on = setOf("phone")) {
        Sheet { BrewSheet(diaryOf(teas)[3], now, true, BrewActions()) }
    }

    @Test
    fun cardWhileBrewing() = shoot("card-brewing", english = false, on = setOf("phone", "narrow")) { Card(teas[0], "0:12") }

    @Test
    fun sheetRing() = shoot("sheet-ring", on = setOf("phone", "narrow", "wide")) { Sheet { RingSheet({}, {}) } }

    @Test
    fun sheetFinish() = shoot("sheet-finish", on = setOf("phone", "narrow", "wide")) { Sheet { FinishSheet({}, {}) } }
}

class CardShots : Shots() {
    @Test
    fun card() = shoot("card") { Card(Samples.teas(now)[0]) }

    @Test
    fun painting() = shoot("card-painting", english = false) { Card(Samples.teas(now)[0], drawing = true) }

    /** Все рисунки остатка разом: блин в обёртке, начатый с запасом, шен, выпитый, чайница по уровням. */
    @Test
    fun stock() {
        val teas = Samples.teas(now)
        fun of(index: Int, vararg left: Double) = teas[index].let { full -> full.copy(packs = left.map { full.packs[0].copy(grams = 100.0, left = it) }) }
        val all = listOf(of(0, 100.0), of(0, 62.0), of(0, 62.0, 100.0), of(6, 40.0), of(0, 0.0), of(3, 90.0), of(3, 55.0), of(3, 9.0), of(3, 0.0))
        shoot("stock", english = false, on = setOf("phone")) {
            Column(Modifier.padding(ChaiSpace.s4), verticalArrangement = Arrangement.spacedBy(ChaiSpace.s2)) { all.forEach { StockPicture(it) } }
        }
    }

    @Test
    fun longWithDiary() {
        val teas = Samples.teas(now)
        val brews = diaryOf(teas).filter { it.brew.teaId == teas[0].tea.id }.map { it.brew }
        shootLong("card-diary") { Card(teas[0], brews = brews) }
    }

    /** Карточка целиком: с поправками, с двумя пачками, на исходе и закончившаяся. */
    @Test
    fun long() {
        val teas = Samples.teas(now)
        val tuned = teas[0].copy(tweaks = listOf(Tweak(1, Vessel.Gaiwan, Tweak.GRAMS, 7.0), Tweak(1, Vessel.Gaiwan, Tweak.brew(2), 20.0)))
        for ((name, full) in listOf("shu" to tuned, "oolong" to teas[2], "low" to teas[3], "gone" to teas[7])) shootLong("card-$name") { Card(full) }
    }
}

class VesselShots : Shots() {
    private val white = VesselForm.edit(dishes[0], 1)
    private val brews = Samples.teas(now).let { teas -> diaryOf(teas).filter { it.tea.id == teas[0].tea.id } }

    @Composable
    private fun Page(form: VesselForm, work: VesselWork = VesselWork(), canDraw: Boolean = true, brews: List<BrewFull> = emptyList()) =
        VesselScreen(form, pictures, work, canDraw, 38_000, brews, 1, VesselActions())

    @Test
    fun new() = shoot("vessel-new") { Page(VesselForm(1, kind = VesselKind.Gaiwan)) }

    @Test
    fun edit() = shoot("vessel") { Page(white, brews = brews) }

    @Test
    fun long() {
        shootLong("vessel") { Page(white, brews = brews) }
        shootLong("vessel-offer") { Page(white.copy(art = null)) }
        shootLong("vessel-failed") { Page(white.copy(art = null), VesselWork(failed = true)) }
        shootLong("vessel-photo") { Page(VesselForm.edit(dishes[3], 1), canDraw = false) }
        shootLong("vessel-cutout") { Page(VesselForm(1, kind = VesselKind.Gaiwan).withShot("celadon.webp", true)) }
    }

    @Test
    fun drawing() = shoot("vessel-drawing", english = false) { Page(white.copy(art = null), VesselWork(drawing = true)) }

    /** Своя посуда на карточке, а чай кончается: рядом с остатком страница магазина. */
    @Test
    fun card() = shoot("card-own", english = false, on = setOf("phone", "narrow")) {
        val low = Samples.teas(now)[3].let { full -> full.copy(tea = full.tea.inOwn(dishes[0]), packs = full.packs.map { it.copy(link = "https://chai-klub.example/dyan-hun") }) }
        Dishes { Card(low) }
    }
}

class FormShots : Shots() {
    /** После ИИ: пока рисуется картинка, на её месте слонёнок, под посудой совет. */
    @Test
    fun painting() = shoot("form-painting", on = setOf("phone", "narrow", "wide")) {
        val filled = FormState().withType(TeaType.Red, format).with(Field.Name, "Дянь Хун").with(Field.BestVessel, "Гайвань")
        FormScreen(filled.copy(ai = setOf(Field.BestVessel)), "€", { File(it) }, false, null, {}, FormActions(), FormAi(connected = true, draws = true, drawing = true))
    }

    @Test
    fun advised() = shootLong("form-advised") {
        val filled = FormState().withType(TeaType.Red, format).with(Field.BestVessel, "Исинский чайник")
        Form(filled.copy(ai = setOf(Field.BestVessel)))
    }

    @Test
    fun long() {
        val wrong = FormState.edit(Samples.teas(now)[0], format).with(Field.Gongfu, "10, 9000").with(Field.TempMin, "99").checkedAll()
        for ((name, form) in listOf("new" to FormState(), "error" to wrong)) shootLong("form-$name") { Form(form) }
    }

    @Test
    fun form() = shoot("form") { Form(FormState().withType(TeaType.Red, format)) }

    @Test
    fun probe() = shoot("probe", english = false) {
        ProbeContent(TimerState.Done(lateMillis = 180, screenWasOn = false), {})
    }
}

class SheetShots : Shots() {
    @Test
    fun sheetType() = shoot("sheet-type", english = false, on = setOf("phone", "narrow")) { Sheet { TypeSheet(TeaType.Oolong) {} } }

    @Test
    fun sheetVessel() = shoot("sheet-vessel", english = false, on = setOf("phone", "narrow")) { Sheet { VesselSheet("В чём завариваем?", Vessel.standard, Vessel.Yixing) {} } }

    @Test
    fun sheetVesselOwn() = shoot("sheet-vessel-own", on = setOf("phone", "narrow", "wide")) {
        Dishes { Sheet { VesselSheet("В чём завариваем?", vesselsFor(Samples.teas(now)[0].tea.copy(western = emptyList())), Vessel.Gaiwan, 2) {} } }
    }

    @Test
    fun sheetKind() = shoot("sheet-kind", english = false, on = setOf("phone", "narrow")) { Sheet { KindSheet("Что добавляем?", null) {} } }

    @Test
    fun sheetVesselDelete() = shoot("sheet-vessel-delete", on = setOf("phone", "narrow")) { Sheet { DeleteVesselSheet("Селадон", 3, {}, {}) } }

    @Test
    fun sheetVesselLeave() = shoot("sheet-vessel-leave", on = setOf("phone", "narrow")) { Sheet { LeaveVesselSheet(true, {}, {}) } }

    @Test
    fun sheetPack() = shoot("sheet-pack", english = false, on = setOf("phone", "narrow")) { Sheet { PackSheet(Samples.teas(now)[0].packs.last().copy(shop = ""), "€", listOf("Чайная лавка", "Moychay", "Yunnan Sourcing"), "") {} } }

    @Test
    fun sheetQuick() = shoot("sheet-quick", english = false, on = setOf("phone", "narrow")) { Sheet { QuickSheet(shelf(Samples.teas(now)).recent, now, {}, {}, {}) } }

    @Test
    fun sheetLeave() = shoot("sheet-leave", english = false, on = setOf("phone", "narrow")) { Sheet { LeaveSheet(false, false, {}, {}, {}) } }
}

class SettingsShots : Shots() {
    private val prefs = Prefs(currency = "₽", copiedAt = now - DAY, copiedBytes = 12_400_000)

    @Test
    fun settings() = shoot("settings") { SettingsScreen(prefs, "Вчера", SettingsActions()) }

    @Test
    fun settingsLong() = shootLong("settings") { SettingsScreen(prefs.copy(silent = false, pets = false), null, SettingsActions(onStand = {})) }

    @Test
    fun settingsUpdate() = shootLong("settings-update") {
        SettingsScreen(prefs, "Вчера", SettingsActions(), update = UpdateState.Found(newRelease), version = "0.3")
    }

    @Test
    fun updateFound() = shoot("sheet-update", on = setOf("phone", "narrow")) { Sheet { UpdateSheet(UpdateState.Found(newRelease), {}, {}, {}) } }

    @Test
    fun updateLoading() = shoot("sheet-update-loading", on = setOf("phone")) { Sheet { UpdateSheet(UpdateState.Loading(newRelease, 40), {}, {}, {}) } }

    @Test
    fun updateReady() = shoot("sheet-update-ready", on = setOf("phone", "narrow")) { Sheet { UpdateSheet(UpdateState.Ready(newRelease), {}, {}, {}) } }

    @Test
    fun updateFailed() = shoot("sheet-update-failed", on = setOf("phone", "narrow")) { Sheet { UpdateSheet(UpdateState.Failed(newRelease), {}, {}, {}) } }

    private val newRelease = Release("0.4", "", 16_500_000)

    @Test
    fun sound() = shoot("sheet-sound", on = setOf("phone", "narrow", "wide")) { Sheet { SoundSheet(TimerSound.Bowl) {} } }

    @Test
    fun currency() = shoot("sheet-currency", on = setOf("phone", "narrow")) { Sheet { CurrencySheet("€") {} } }

    @Test
    fun icon() = shoot("sheet-icon") { Sheet { IconSheet(AppIcon.Cat) {} } }

    @Test
    fun backup() = shoot("backup") {
        BackupScreen(BackupState(previousAt = now - DAY), now - DAY, 12_400_000, now, BackupActions())
    }

    @Test
    fun backupNone() = shoot("backup-none", english = false, on = setOf("phone")) { BackupScreen(BackupState(), null, 0, now, BackupActions()) }

    @Test
    fun backupFailed() = shoot("backup-failed", on = setOf("phone", "narrow")) {
        BackupScreen(BackupState(saveError = BackupFailed.Reason.NoSpace), null, 0, now, BackupActions())
    }

    @Test
    fun restore() = shoot("sheet-restore") { Sheet { RestoreSheet(RestoreAsk(21, 134, replaces = true, brewing = true), BackupActions()) } }

    @Test
    fun badFile() = shoot("sheet-bad-file", on = setOf("phone", "narrow", "wide")) { Sheet { ProblemSheet(BackupProblem.Bad, BackupActions()) } }

    @Test
    fun noPets() = shoot("no-pets", english = false, on = setOf("phone")) {
        CompositionLocalProvider(LocalPets provides false) { Home(shelf(Samples.teas(now)), Tab.Diary, toad = 5) }
    }
}


class TourOfferShots : Shots() {
    @Test
    fun hello() = shoot("tour-hello") { TourOffer({}, {}) }

    @Test
    fun pick() = shoot("tour-pick", english = false) { Sheet { TourSheet {} } }

    @Test
    fun settings() = shootLong("tour-settings") { SettingsScreen(Prefs(), null, SettingsActions()) }
}
