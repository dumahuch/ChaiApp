package app.chaiapp.feature.tour

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import app.chaiapp.R
import app.chaiapp.core.data.AiPay
import app.chaiapp.core.data.AiPrefs
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.Prefs
import app.chaiapp.core.data.SortOrder
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.tea.NumbersFrom
import app.chaiapp.core.tea.seconds
import app.chaiapp.core.tea.vesselsFor
import app.chaiapp.core.tea.volume
import app.chaiapp.core.theme.ChaiColors
import app.chaiapp.core.theme.ChaiShape
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.ui.Dishes
import app.chaiapp.core.ui.LocalDishes
import app.chaiapp.core.ui.LocalPets
import app.chaiapp.core.ui.SheetBody
import app.chaiapp.core.ui.SheetHandle
import app.chaiapp.core.ui.VesselSheet
import app.chaiapp.core.ui.appLocale
import app.chaiapp.core.ui.isLowWindow
import app.chaiapp.core.ui.label
import app.chaiapp.core.ui.numberText
import app.chaiapp.core.ui.tourAnchor
import app.chaiapp.feature.ai.AiActions
import app.chaiapp.feature.ai.AiHelperScreen
import app.chaiapp.feature.ai.AiUi
import app.chaiapp.feature.ai.KeyState
import app.chaiapp.feature.ask.AskActions
import app.chaiapp.feature.ask.AskScreen
import app.chaiapp.feature.brew.BrewClock
import app.chaiapp.feature.brew.BrewSession
import app.chaiapp.feature.brew.Phase
import app.chaiapp.feature.brew.StepKind
import app.chaiapp.feature.brew.TimerActions
import app.chaiapp.feature.brew.TimerScreen
import app.chaiapp.feature.card.CardActions
import app.chaiapp.feature.card.CardScreen
import app.chaiapp.feature.diary.BrewActions
import app.chaiapp.feature.diary.BrewSheet
import app.chaiapp.feature.diary.HistoryScreen
import app.chaiapp.feature.diary.dayOf
import app.chaiapp.feature.form.AskData
import app.chaiapp.feature.form.Field
import app.chaiapp.feature.form.FormActions
import app.chaiapp.feature.form.FormScreen
import app.chaiapp.feature.form.FormState
import app.chaiapp.feature.home.HomeScreen
import app.chaiapp.feature.home.ShelfActions
import app.chaiapp.feature.home.ShelfFilter
import app.chaiapp.feature.home.ShelfSide
import app.chaiapp.feature.home.Tab
import app.chaiapp.feature.home.buildShelf
import app.chaiapp.feature.rate.RateActions
import app.chaiapp.feature.rate.RateScreen
import app.chaiapp.feature.rate.RateSubject
import app.chaiapp.feature.settings.SettingsActions
import app.chaiapp.feature.settings.SettingsScreen
import java.io.File
import java.time.YearMonth
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Настоящий экран приложения с примером вместо своих данных. Действия пустые: нажать тут нечего. */
@Composable
fun TourSceneScreen(scene: TourScene, demo: TourDemo) {
    // Своя посуда человека в пример не попадает
    val dishes = remember(demo, scene) { Dishes(if (scene == TourScene.Vessels) demo.vessels else emptyList()) }
    CompositionLocalProvider(LocalDishes provides dishes) { SceneScreen(scene, demo) }
}

@Composable
private fun SceneScreen(scene: TourScene, demo: TourDemo) {
    val resources = LocalResources.current
    val photo: (String) -> File = { File(it) }
    val now = demo.now
    when (scene) {
        TourScene.Shelf, TourScene.Vessels, TourScene.Diary -> {
            val ui = remember(demo) {
                buildShelf(demo.teas, emptyList(), SortOrder.Recent, ShelfFilter.All, "", resources.appLocale()) { resources.getString(it.label) }
            }
            HomeScreen(
                ui, "", photo, now, ShelfActions(),
                tab = if (scene == TourScene.Diary) Tab.Diary else Tab.Teas, onTab = {},
                brews = demo.brews, toad = DEMO_TOAD, side = if (scene == TourScene.Vessels) ShelfSide.Vessels else ShelfSide.Teas,
            )
        }
        TourScene.Form -> {
            val form = remember(demo) {
                FormState().with(Field.Name, demo.teas[2].tea.name).withType(demo.teas[2].tea.type) { numberText(it, resources.appLocale()) }
            }
            FormScreen(form, demo.tea.packs.first().currency, photo, false, null, {}, FormActions())
        }
        TourScene.Ask -> AskScreen(FormState(ask = AskData(waiting = true)), demoAi, photo, false, AskActions())
        TourScene.Check -> {
            val form = remember(demo) {
                FormState().with(Field.Name, demo.teas[2].tea.name).withType(demo.teas[2].tea.type) { numberText(it, resources.appLocale()) }.let {
                    it.copy(ai = it.values.keys, aiType = true, fromScheme = false, numbersFrom = NumbersFrom.Knowledge)
                }
            }
            FormScreen(form, demo.tea.packs.first().currency, photo, false, null, {}, FormActions())
        }
        TourScene.Helper -> AiHelperScreen(demoAi, AiActions())
        TourScene.Card, TourScene.CardTuned -> Card(if (scene == TourScene.CardTuned) demo.tuned else demo.tea, demo)
        TourScene.CardVessel -> {
            Card(demo.tea, demo)
            Sheet { VesselSheet(stringResource(R.string.vessel_title), vesselsFor(demo.tea.tea), demo.tea.tea.vessel) {} }
        }
        TourScene.Timer -> Timer(demo, rest = false)
        TourScene.TimerRest -> Timer(demo, rest = true)
        TourScene.Rate -> {
            val tea = demo.tea.tea
            RateScreen(RateSubject(tea.name, tea.type, 6.0, tea.vessel, tea.volume, 7), 4, "", true, RateActions())
        }
        TourScene.Record -> {
            val ui = remember(demo) {
                buildShelf(demo.teas, emptyList(), SortOrder.Recent, ShelfFilter.All, "", resources.appLocale()) { resources.getString(it.label) }
            }
            HomeScreen(ui, "", photo, now, ShelfActions(), tab = Tab.Diary, onTab = {}, brews = demo.brews, toad = DEMO_TOAD)
            Sheet { BrewSheet(demo.brews.first(), now, false, BrewActions()) }
        }
        TourScene.History -> HistoryScreen(demo.brews, YearMonth.from(dayOf(now)), null, now, photo, {}, {}, {}, {})
        TourScene.Settings -> SettingsScreen(Prefs(pets = LocalPets.current), null, SettingsActions(), ai = demoAi)
    }
}

@Composable
private fun Card(full: TeaFull, demo: TourDemo) = CardScreen(
    full, full.packs.first().currency, { File(it) }, demo.now, CardActions(),
    brews = demo.brews.filter { it.tea.id == full.tea.id }.map { it.brew },
)

/** Идущий таймер, остановленный на середине шага. */
@Composable
private fun Timer(demo: TourDemo, rest: Boolean) {
    val session = remember(demo, rest) {
        val ready = BrewSession.of(demo.tea, BrewClock())!!
        val at = ready.steps.indexOfFirst { if (rest) it.kind == StepKind.Rest else it.kind == StepKind.Brew && it.index == 2 }
        val total = ready.steps[at].seconds * 1000L
        val left = total * 3 / 5
        ready.copy(at = at, phase = Phase.Running, total = total, left = left, endAt = left, log = mapOf(0 to 10, 1 to 10))
    }
    TimerScreen(session, demo.tea.tea, { 0L }, TimerActions())
}

/**
 * Шторка на месте настоящей: настоящая живёт в своём окне, поверх которого подсказку не положить.
 */
@Composable
private fun Sheet(content: @Composable () -> Unit) {
    // В низком окне пример шторки стоит сбоку, чтобы рядом поместилась подсказка
    val side = if (isLowWindow()) Alignment.BottomStart else Alignment.BottomCenter
    Box(Modifier.fillMaxSize().background(ChaiColors.scrim), contentAlignment = side) {
        Column(
            Modifier
                .widthIn(max = ChaiSize.sheet)
                .fillMaxWidth()
                .tourAnchor("sheet", ChaiShape.sheetCorner)
                .background(ChaiColors.surface, ChaiShape.sheet)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SheetHandle()
            SheetBody { content() }
        }
    }
}

/** Подключённый ИИ с деньгами на счёте: так экраны выглядят целиком. */
private val demoAi = AiUi(KeyState(loading = false, tail = "4f2a"), AiPrefs(pay = AiPay.Before, balance = 4_100_000), "", 70_000)

private const val DEMO_TOAD = 47
