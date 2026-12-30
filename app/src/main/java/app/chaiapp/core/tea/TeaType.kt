package app.chaiapp.core.tea

/** Обычная схема типа: подставляется в пустую форму, когда выбран тип. Время в секундах, граммы на 100 мл. */
class Scheme(
    val tempMin: Int,
    val tempMax: Int,
    val rinses: Int,
    val rinseSec: Int,
    val restSec: Int,
    val gongfu: List<Int>,
    val western: List<Int>,
    val gongfuRatio: Double,
    val westernRatio: Double,
)

/** Группы фильтра на полке: виды улуна и пуэра собраны вместе. */
enum class TeaGroup { Red, Green, White, Oolong, Puer, Herbal, Other }

/** [cake]: прессуют в блины, остаток рисуется блином, а не чайницей. */
enum class TeaType(val group: TeaGroup, val cake: Boolean, val scheme: Scheme) {
    Red(TeaGroup.Red, false, Scheme(90, 95, 1, 5, 0, listOf(10, 10, 15, 20, 30, 40, 60), listOf(180, 240), 5.0, 0.9)),
    Green(TeaGroup.Green, false, Scheme(75, 80, 0, 0, 0, listOf(15, 20, 25, 35, 45, 60), listOf(120, 150), 4.0, 0.8)),
    White(TeaGroup.White, false, Scheme(85, 90, 0, 0, 0, listOf(20, 25, 30, 40, 55, 75), listOf(180, 240), 5.0, 0.8)),
    Oolong(TeaGroup.Oolong, false, Scheme(90, 95, 1, 5, 0, listOf(15, 15, 20, 25, 35, 45, 60, 80), listOf(150, 180), 6.0, 1.0)),
    Gaba(TeaGroup.Oolong, false, Scheme(90, 95, 1, 5, 0, listOf(15, 20, 25, 35, 45, 60, 80), listOf(180, 240), 5.0, 0.9)),
    Roasted(TeaGroup.Oolong, false, Scheme(95, 100, 1, 5, 0, listOf(10, 15, 20, 25, 35, 45, 60, 80), listOf(150, 180), 6.0, 1.0)),
    Shu(TeaGroup.Puer, true, Scheme(95, 100, 1, 5, 30, listOf(10, 10, 15, 20, 25, 35, 45, 60, 80), listOf(120, 150), 6.0, 0.9)),
    Sheng(TeaGroup.Puer, true, Scheme(90, 95, 1, 5, 20, listOf(10, 10, 15, 20, 25, 30, 40, 50, 70), listOf(120, 150), 5.0, 0.8)),
    Herbal(TeaGroup.Herbal, false, Scheme(95, 100, 0, 0, 0, listOf(30, 40, 50, 60, 80), listOf(240, 300), 3.0, 0.8)),
    Other(TeaGroup.Other, false, Scheme(90, 95, 0, 0, 0, emptyList(), emptyList(), 5.0, 0.9)),
}

/**
 * По чему чай помнит граммы и время: посуда вместе со способом. [step]: на сколько миллилитров меняют объём кнопки «−» и «+».
 * Обычная посуда только в [standard]; остальные нужны своей посуде, в которой заваривают гунфу.
 */
enum class Vessel(val gongfu: Boolean, val step: Int, val defaultVolume: Int) {
    Gaiwan(true, 10, 100),
    Yixing(true, 10, 120),
    Western(false, 50, 400),
    PorcelainGongfu(true, 10, 150),
    GlassGongfu(true, 10, 150),
    MugGongfu(true, 10, 150);

    companion object {
        val standard = listOf(Gaiwan, Yixing, Western)
    }
}

/** Вид своей посуды: от него готовый рисунок, обычный способ и объём. */
enum class VesselKind(val gongfu: Boolean, val volume: Int) {
    Gaiwan(true, 100),
    Yixing(true, 120),
    Porcelain(false, 400),
    Glass(false, 400),
    Mug(false, 300);

    /** Граммы и время помнятся по виду: новая гайвань сразу берёт их от прежней. */
    fun memory(gongfu: Boolean): Vessel = when {
        !gongfu -> Vessel.Western
        this == Gaiwan -> Vessel.Gaiwan
        this == Yixing -> Vessel.Yixing
        this == Porcelain -> Vessel.PorcelainGongfu
        this == Glass -> Vessel.GlassGongfu
        else -> Vessel.MugGongfu
    }
}

/** Старинные имена кипятка: от мелких пузырьков до бурного кипения. */
enum class WaterStage {
    Shrimp, Crab, Fish, Pearls, Torrent;

    companion object {
        fun of(tempMax: Int) = when {
            tempMax <= 75 -> Shrimp
            tempMax <= 80 -> Crab
            tempMax <= 90 -> Fish
            tempMax <= 95 -> Pearls
            else -> Torrent
        }
    }
}

/** Откуда время, вода и граммы на карточке. */
enum class NumbersFrom { Package, Page, Knowledge, Type }
