package app.chaiapp

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation.NavHostController
import androidx.navigationevent.NavigationEvent
import app.chaiapp.core.tea.consume
import app.chaiapp.core.theme.ChaiMotion
import app.chaiapp.core.theme.ChaiSize
import app.chaiapp.core.theme.ChaiSpace
import app.chaiapp.core.ui.ChaiFade
import app.chaiapp.feature.home.Tab

internal const val HOME = "home"
internal const val CARD = "card/{id}?pack={pack}"
/** [vessel]: открыть, чтобы вписать время для этой своей посуды. */
internal const val FORM = "form?tea={tea}&draft={draft}&link={link}&vessel={vessel}"

/** Своя посуда: готовая или новая такого вида. [tea]: добавляют с карточки чая, [form]: из формы чая. */
internal const val VESSEL = "vessel?id={id}&kind={kind}&tea={tea}&form={form}"

/** Под этим именем форма чая получает номер добавленной посуды. */
internal const val NEW_VESSEL = "new_vessel"
internal const val TIMER = "timer"
internal const val RATE = "rate?brew={brew}"
internal const val STAND = "stand"
internal const val PROBE = "probe"
internal const val HISTORY = "history?day={day}"
internal const val PROFILE = "profile"
internal const val LOG = "log/{id}"
internal const val SETTINGS = "settings"
internal const val BACKUP = "backup"
internal const val HELLO = "hello"
internal const val TOUR = "tour?chapter={chapter}&first={first}"

/* Экраны ИИ: помощник, подключение, новый чай по фото. */
internal const val AI = "ai?topup={topup}"
internal const val CONNECT = "connect?only={only}&after={after}&link={link}"
internal const val ASK = "ask?draft={draft}&link={link}&camera={camera}"

/** Повреждённый черновик с полки. */
internal const val LOST = "lost?draft={draft}"
internal const val TAB = "tab"

/** Второе касание, пока экран уже меняется, ничего не открывает. */
internal fun NavHostController.open(route: String) {
    if (currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) != false) navigate(route)
}

internal fun NavHostController.close() {
    if (previousBackStackEntry != null) popBackStack()
}

/** Таймер в стопке экранов один: «назад» с него ведёт туда, где человек был до чая. */
internal fun NavHostController.toTimer() {
    if (currentDestination?.route == TIMER) return
    navigate(TIMER) {
        popUpTo(TIMER) { inclusive = true }
        launchSingleTop = true
    }
}

/** На главный экран, сразу на нужную вкладку. */
internal fun NavHostController.toHome(tab: Tab) {
    popBackStack(HOME, inclusive = false)
    getBackStackEntry(HOME).savedStateHandle[TAB] = tab.name
}

/** «Сегодня» и «вчера» считаются заново, когда человек вернулся в приложение. */
@Composable
internal fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleResumeEffect(Unit) {
        now = System.currentTimeMillis()
        onPauseOrDispose { }
    }
    return now
}

/** Вглубь страница въезжает справа, назад то же в обратную сторону. */
internal class Moves(private val shift: Int, private val gestureShift: (Int) -> Int) {
    val enter = ChaiFade.come + slideInHorizontally(tween(ChaiMotion.MOVE)) { shift }
    val exit = ChaiFade.out + slideOutHorizontally(tween(ChaiFade.OUT_MS)) { -shift }
    val popEnter = ChaiFade.come + slideInHorizontally(tween(ChaiMotion.MOVE)) { -shift }
    val popExit = ChaiFade.out + slideOutHorizontally(tween(ChaiFade.OUT_MS)) { shift }

    /** Жест «назад»: страница сжимается до 90 % и отходит за пальцем, под ней стоит прежний экран. Гаснет она уже в конце. */
    fun followFinger(edge: Int): ExitTransition =
        scaleOut(tween(ChaiMotion.MOVE), SHRINK) +
            slideOutHorizontally(tween(ChaiMotion.MOVE)) { width -> gestureShift(width) * if (edge == NavigationEvent.EDGE_RIGHT) -1 else 1 } +
            fadeOut(tween(ChaiFade.OUT_MS, ChaiMotion.MOVE - ChaiFade.OUT_MS, LinearEasing))

    /** Прежний экран под пальцем виден сразу. */
    val underFinger: EnterTransition = fadeIn(tween(ChaiMotion.MOVE), initialAlpha = 1f)
}

private const val SHRINK = 0.9f

/** Анимация в системе выключена: Android сам обнуляет время, и экраны сменяются сразу. */
@Composable
internal fun rememberMoves(): Moves = with(LocalDensity.current) {
    remember(this) { Moves(ChaiSize.slide.roundToPx()) { width -> maxOf(0, width / 20 - ChaiSpace.s2.roundToPx()) } }
}

/**
 * Пока экран меняется, касания до него не доходят: второе нажатие в те же доли секунды
 * иначе попадает уже в новый экран и, например, сразу ставит таймер на паузу.
 */
internal fun Modifier.calmWhileMoving(nav: NavHostController): Modifier = pointerInput(nav) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val state = nav.currentBackStackEntry?.lifecycle?.currentState ?: continue
            if (state < Lifecycle.State.RESUMED) event.changes.forEach { it.consume() }
        }
    }
}
