package app.chaiapp.feature.tour

import android.provider.Settings
import app.chaiapp.R
import kotlinx.coroutines.flow.filter

enum class TourChapter(val title: Int) {
    Shelf(R.string.tour_ch_shelf),
    New(R.string.tour_ch_new),
    Card(R.string.tour_ch_card),
    Keep(R.string.tour_ch_keep),
    Timer(R.string.tour_ch_timer),
    Diary(R.string.tour_ch_diary),
    Settings(R.string.tour_ch_settings),
}

/** Какой экран с примером стоит под подсказкой. */
enum class TourScene { Shelf, Vessels, Form, Ask, Check, Card, CardVessel, CardTuned, Timer, TimerRest, Rate, Diary, Record, History, Settings, Helper }

/**
 * Одна подсказка. [targets]: метки частей, которые окажутся в окне, сверху вниз.
 * [item]: до какой строки довести ленивый список. [pets]: подсказка про питомца, без них её нет.
 */
class TourStep(
    val chapter: TourChapter,
    val scene: TourScene,
    val title: Int,
    val text: Int,
    val targets: List<String>,
    val item: Int = 0,
    val pets: Boolean = false,
)

private fun step(chapter: TourChapter, scene: TourScene, title: Int, text: Int, vararg targets: String, item: Int = 0, pets: Boolean = false) =
    TourStep(chapter, scene, title, text, targets.toList(), item, pets)

/** Все подсказки по порядку. [pets]: включены ли питомцы: без них жабы и черепахи на экранах нет. */
fun tourSteps(pets: Boolean): List<TourStep> = with(TourChapter.entries) {
    val (shelf, new, card, keep, timer) = this
    val diary = TourChapter.Diary
    val settings = TourChapter.Settings
    // Без жабы неделя в дневнике стоит строкой выше
    val week = if (pets) 2 else 1
    listOf(
        step(shelf, TourScene.Shelf, R.string.tour_shelf1, R.string.tour_shelf1_text, "tea-1"),
        step(shelf, TourScene.Shelf, R.string.tour_shelf2, R.string.tour_shelf2_text, "filters"),
        step(shelf, TourScene.Vessels, R.string.tour_shelf4, R.string.tour_shelf4_text, "vessel-1", "vessel-2"),
        step(shelf, TourScene.Shelf, R.string.tour_shelf3, R.string.tour_shelf3_text, "go"),
        step(new, TourScene.Shelf, R.string.tour_new1, R.string.tour_new1_text, "add"),
        step(new, TourScene.Form, R.string.tour_new2, R.string.tour_new2_text, "form-name", "form-type"),
        step(new, TourScene.Ask, R.string.tour_photo, R.string.tour_photo_text, "ask-shots"),
        step(new, TourScene.Check, R.string.tour_check, R.string.tour_check_text, "check"),
        step(card, TourScene.Card, R.string.tour_card1, R.string.tour_card1_text, "card-name", "card-type", "card-taste"),
        step(card, TourScene.CardVessel, R.string.tour_card2, R.string.tour_card2_text, "sheet"),
        step(card, TourScene.CardTuned, R.string.tour_card3, R.string.tour_card3_text, "grams", "reset"),
        step(card, TourScene.Card, R.string.tour_card4, R.string.tour_card4_text, "stock"),
        step(card, TourScene.Card, R.string.tour_card5, R.string.tour_card5_text, "inf-rinse0", "inf-rest", "inf0", "inf1", "inf2"),
        step(card, TourScene.Card, R.string.tour_card6, R.string.tour_card6_text, "brew"),
        step(keep, TourScene.Card, R.string.tour_keep1, R.string.tour_keep1_text, "edit"),
        step(keep, TourScene.Card, R.string.tour_keep2, R.string.tour_keep2_text, "pack"),
        step(keep, TourScene.Card, R.string.tour_keep3, R.string.tour_keep3_text, "archive", "delete"),
        step(timer, TourScene.Timer, R.string.tour_timer1, R.string.tour_timer1_text, "ring"),
        step(timer, TourScene.Timer, R.string.tour_timer2, R.string.tour_timer2_text, "timer-main", "skip"),
        step(timer, TourScene.Timer, R.string.tour_timer3, R.string.tour_timer3_text, "less", "more"),
        step(timer, TourScene.TimerRest, R.string.tour_timer4, R.string.tour_timer4_text, "rest", pets = true),
        step(diary, TourScene.Rate, R.string.tour_diary1, R.string.tour_diary1_text, "rating"),
        step(diary, TourScene.Diary, R.string.tour_diary2, R.string.tour_diary2_text, "toad", item = 1, pets = true),
        step(diary, TourScene.Diary, R.string.tour_diary3, R.string.tour_diary3_text, "week", item = week),
        step(diary, TourScene.Record, R.string.tour_diary4, R.string.tour_diary4_text, "record", "again"),
        step(diary, TourScene.History, R.string.tour_diary5, R.string.tour_diary5_text, "month", item = 1),
        step(settings, TourScene.Diary, R.string.tour_set1, R.string.tour_set1_text, "settings"),
        step(settings, TourScene.Helper, R.string.tour_ai, R.string.tour_ai_text, "ai-money", item = 1),
        // Строки списка настроек: заголовок, ИИ-помощник, таймер, данные, общее, объяснение
        step(settings, TourScene.Settings, R.string.tour_set2, R.string.tour_set2_text, "sound", item = 2),
        step(settings, TourScene.Settings, R.string.tour_set3, R.string.tour_set3_text, "backup", item = 3),
        step(settings, TourScene.Settings, R.string.tour_icon, R.string.tour_icon_text, "icon", item = 4),
        step(settings, TourScene.Settings, R.string.tour_set4, R.string.tour_set4_text, "explain", item = 5),
    ).filter { pets || !it.pets }
}
