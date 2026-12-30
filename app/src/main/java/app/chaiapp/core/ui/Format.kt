package app.chaiapp.core.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.chaiapp.R
import app.chaiapp.core.data.Tea
import app.chaiapp.core.tea.NumbersFrom
import app.chaiapp.core.tea.TeaGroup
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.VesselKind
import app.chaiapp.core.tea.WaterStage
import app.chaiapp.core.tea.averageRating
import app.chaiapp.core.tea.grams
import app.chaiapp.core.tea.seconds
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Число без лишних нулей, с запятой или точкой по языку приложения. Цифры всегда 0–9: форма читает их обратно. */
fun numberText(value: Double, locale: Locale, digits: Int = 2): String =
    NumberFormat.getNumberInstance(if (DecimalFormatSymbols.getInstance(locale).zeroDigit == '0') locale else Locale.ENGLISH).apply {
        maximumFractionDigits = digits
        isGroupingUsed = false
        roundingMode = RoundingMode.HALF_UP
    }.format(value)

fun Resources.appLocale(): Locale = configuration.locales[0]

@Composable
fun numberText(value: Double, digits: Int = 2): String = numberText(value, androidx.compose.ui.platform.LocalResources.current.appLocale(), digits)

/** Доллары и центы без знака валюты. Округляется вниз: остаток не должен казаться больше, чем он есть. */
@Composable
fun moneyText(micro: Long): String = moneyText(micro, androidx.compose.ui.platform.LocalResources.current.appLocale())

fun moneyText(micro: Long, locale: Locale): String =
    NumberFormat.getNumberInstance(if (DecimalFormatSymbols.getInstance(locale).zeroDigit == '0') locale else Locale.ENGLISH).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
        isGroupingUsed = false
        roundingMode = RoundingMode.DOWN
    }.format(micro / 1_000_000.0)

@Composable
fun gramsText(value: Double): String = stringResource(R.string.grams, numberText(value))

@Composable
fun secondsText(seconds: Int): String = androidx.compose.ui.platform.LocalResources.current.secondsText(seconds)

fun Resources.secondsText(seconds: Int): String = when {
    seconds < 60 -> getString(R.string.seconds, seconds)
    seconds % 60 == 0 -> getString(R.string.minutes, seconds / 60)
    else -> getString(R.string.minutes_seconds, seconds / 60, seconds % 60)
}

/** Отсчёт: 0:25, 12:05. */
fun clockText(seconds: Int): String = "%d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)

/** Слово под пиалами. */
@get:StringRes
val Int.ratingWord: Int
    get() = when (this) {
        1 -> R.string.rating_1
        2 -> R.string.rating_2
        3 -> R.string.rating_3
        4 -> R.string.rating_4
        else -> R.string.rating_5
    }

/** «Гайвань 100 мл», а своя посуда по имени: «Селадон 110 мл». */
@Composable
fun vesselText(vessel: Vessel, volume: Int, own: Long? = null): String =
    stringResource(R.string.vessel_and_volume, vesselName(vessel, own), stringResource(R.string.millilitres, volume))

@Composable
fun waterText(tea: Tea): String =
    if (tea.tempMin == tea.tempMax) stringResource(R.string.degrees, tea.tempMax) else stringResource(R.string.degrees_range, tea.tempMin, tea.tempMax)

@Composable
fun ratingText(tea: Tea): String = tea.averageRating?.let { stringResource(R.string.rating_of_five, numberText(it, 1)) } ?: stringResource(R.string.rating_none)

/** Полных календарных дней с того момента: «вчера» это другой день, а не 24 часа. */
fun daysSince(at: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): Int =
    ChronoUnit.DAYS.between(Instant.ofEpochMilli(at).atZone(zone).toLocalDate(), Instant.ofEpochMilli(now).atZone(zone).toLocalDate()).toInt()

@Composable
fun agoText(at: Long?, now: Long): String {
    if (at == null) return stringResource(R.string.ago_new)
    val days = daysSince(at, now)
    return when {
        days <= 0 -> stringResource(R.string.ago_today)
        days == 1 -> stringResource(R.string.ago_yesterday)
        days < 31 -> pluralStringResource(R.plurals.ago_days, days, days)
        days < 365 -> (days / 30.5).toInt().let { pluralStringResource(R.plurals.ago_months, it, it) }
        else -> stringResource(R.string.ago_year)
    }
}

@get:StringRes
val TeaType.label: Int
    get() = when (this) {
        TeaType.Red -> R.string.type_red
        TeaType.Green -> R.string.type_green
        TeaType.White -> R.string.type_white
        TeaType.Oolong -> R.string.type_oolong
        TeaType.Gaba -> R.string.type_gaba
        TeaType.Roasted -> R.string.type_roasted
        TeaType.Shu -> R.string.type_shu
        TeaType.Sheng -> R.string.type_sheng
        TeaType.Herbal -> R.string.type_herbal
        TeaType.Other -> R.string.type_other
    }

@get:StringRes
val TeaType.about: Int
    get() = when (this) {
        TeaType.Red -> R.string.type_red_about
        TeaType.Green -> R.string.type_green_about
        TeaType.White -> R.string.type_white_about
        TeaType.Oolong -> R.string.type_oolong_about
        TeaType.Gaba -> R.string.type_gaba_about
        TeaType.Roasted -> R.string.type_roasted_about
        TeaType.Shu -> R.string.type_shu_about
        TeaType.Sheng -> R.string.type_sheng_about
        TeaType.Herbal -> R.string.type_herbal_about
        TeaType.Other -> R.string.type_other_about
    }

@get:StringRes
val TeaGroup.label: Int
    get() = when (this) {
        TeaGroup.Red -> R.string.group_red
        TeaGroup.Green -> R.string.group_green
        TeaGroup.White -> R.string.group_white
        TeaGroup.Oolong -> R.string.group_oolong
        TeaGroup.Puer -> R.string.group_puer
        TeaGroup.Herbal -> R.string.group_herbal
        TeaGroup.Other -> R.string.group_other
    }

@get:StringRes
val NumbersFrom.label: Int
    get() = when (this) {
        NumbersFrom.Package -> R.string.numbers_package
        NumbersFrom.Page -> R.string.numbers_page
        NumbersFrom.Knowledge -> R.string.numbers_knowledge
        NumbersFrom.Type -> R.string.numbers_type
    }


@get:StringRes
val Vessel.label: Int
    get() = when (this) {
        Vessel.Gaiwan -> R.string.vessel_gaiwan
        Vessel.Yixing -> R.string.vessel_yixing
        Vessel.Western -> R.string.vessel_western
        Vessel.PorcelainGongfu -> R.string.vessel_porcelain
        Vessel.GlassGongfu -> R.string.vessel_glass
        Vessel.MugGongfu -> R.string.vessel_mug
    }

@get:StringRes
val VesselKind.label: Int
    get() = when (this) {
        VesselKind.Gaiwan -> R.string.vessel_gaiwan
        VesselKind.Yixing -> R.string.vessel_yixing
        VesselKind.Porcelain -> R.string.vessel_porcelain
        VesselKind.Glass -> R.string.vessel_glass
        VesselKind.Mug -> R.string.vessel_mug
    }

@get:StringRes
val WaterStage.label: Int
    get() = when (this) {
        WaterStage.Shrimp -> R.string.water_shrimp
        WaterStage.Crab -> R.string.water_crab
        WaterStage.Fish -> R.string.water_fish
        WaterStage.Pearls -> R.string.water_pearls
        WaterStage.Torrent -> R.string.water_torrent
    }
