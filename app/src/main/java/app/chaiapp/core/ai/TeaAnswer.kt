package app.chaiapp.core.ai

import app.chaiapp.core.tea.NumbersFrom
import app.chaiapp.core.tea.PalateAxis
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.normalizePalate
import org.json.JSONException
import org.json.JSONObject

enum class Season { Spring, Summer, Autumn, Winter }

enum class AnswerVessel { Gaiwan, Yixing, Porcelain, Glass, Mug }

/** Карточка чая от ИИ, уже проверенная. Null или пусто: ИИ не нашёл, или число не прошло проверку. */
data class TeaAnswer(
    val name: String = "",
    val type: TeaType? = null,
    val region: String = "",
    val processing: String = "",
    val season: Season? = null,
    val year: Int? = null,
    val vessel: AnswerVessel? = null,
    val taste: List<String> = emptyList(),
    val palate: List<Int> = emptyList(),
    val waterMin: Int? = null,
    val waterMax: Int? = null,
    val rinses: Int? = null,
    val rinseSec: Int? = null,
    val restSec: Int? = null,
    val gongfu: List<Int> = emptyList(),
    val gongfuNotes: List<String> = emptyList(),
    val gongfuRatio: Double? = null,
    val western: List<Int> = emptyList(),
    val westernRatio: Double? = null,
    val from: NumbersFrom? = null,
    /** Точно такой чай ИИ не узнал. */
    val low: Boolean = false,
    /** Страница по ссылке прочитана и пригодилась. */
    val usedLink: Boolean = false,
) {
    /** Из такого ответа карточку не собрать. */
    val isUseless: Boolean get() = name.isEmpty() && (type == null || low)

    companion object {
        /**
         * Разобрать ответ и перепроверить каждое поле: схема сервиса это обещание, а не гарантия.
         * Не прошло одно поле, пустым остаётся только оно. Null: ответ не разобрать вовсе.
         */
        fun parse(text: String): TeaAnswer? = try {
            read(JSONObject(text))
        } catch (_: JSONException) {
            null
        }

        private fun read(o: JSONObject): TeaAnswer {
            val steps = o.optJSONArray("gongfu")
            val gongfu = steps?.let { list -> List(list.length()) { list.optJSONObject(it)?.whole("sec") } }.checked(3..600, 1..12)
            val water = o.whole("water_min_c", 40..100) to o.whole("water_max_c", 40..100)
            val waterFits = water.first == null || water.second == null || water.first!! <= water.second!!
            val rinses = o.whole("rinse_count", 0..2)
            val harvest = o.optJSONObject("harvest")
            val palateObj = o.optJSONObject("palate")
            val palate = if (palateObj == null) emptyList() else normalizePalate(PalateAxis.entries.map { palateObj.whole(it.key, 1..3) ?: 0 })
            return TeaAnswer(
                name = o.line("name", 60),
                type = types[o.optString("type")],
                region = o.line("region", 60),
                processing = o.line("processing", 60),
                season = Season.entries.firstOrNull { it.name.equals(harvest?.optString("season"), ignoreCase = true) },
                year = harvest?.whole("year", 1950..2100),
                vessel = vessels[o.optString("vessel")],
                taste = o.optJSONArray("taste")?.let { list -> List(list.length()) { clean(list.opt(it) as? String, 24) } }.orEmpty()
                    .map { it.replace(",", "") }.filter { it.isNotEmpty() }.distinct().take(5),
                palate = palate,
                waterMin = water.first.takeIf { waterFits },
                waterMax = water.second.takeIf { waterFits },
                rinses = rinses,
                rinseSec = o.whole("rinse_sec", 1..60).takeIf { (rinses ?: 0) > 0 },
                restSec = o.whole("rest_sec", 1..1800).takeIf { (rinses ?: 0) > 0 },
                gongfu = gongfu,
                gongfuNotes = if (gongfu.isEmpty()) emptyList() else List(gongfu.size) { clean(steps?.optJSONObject(it)?.opt("note") as? String, 40) }.dropLastWhile { it.isEmpty() },
                gongfuRatio = o.whole("gongfu_dg_per_100ml", 20..120)?.let { it / 10.0 },
                western = o.optJSONArray("western_sec")?.let { list -> List(list.length()) { whole(list.opt(it)) } }.checked(30..900, 1..5),
                westernRatio = o.whole("western_dg_per_100ml", 5..40)?.let { it / 10.0 },
                from = when (o.optString("brewing_from")) {
                    "package" -> NumbersFrom.Package
                    "page" -> NumbersFrom.Page
                    "knowledge" -> NumbersFrom.Knowledge
                    else -> null
                },
                low = o.optString("confidence") == "low",
                usedLink = (o.optJSONArray("sources")?.length() ?: 0) > 0,
            )
        }

        /** Все проливы в границах и не короче предыдущих (первый может быть длиннее второго), иначе ни одного. */
        private fun List<Int?>?.checked(range: IntRange, count: IntRange): List<Int> {
            val list = this?.filterNotNull().orEmpty()
            val ok = list.size == this?.size && list.size in count && list.all { it in range } && list.drop(1).zipWithNext().all { (a, b) -> a <= b }
            return if (ok) list else emptyList()
        }

        /** Только настоящее целое: «10-15», 12.5 и "10" не подходят. */
        private fun whole(value: Any?): Int? = when (value) {
            is Int -> value
            is Long -> value.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
            else -> null
        }

        private fun JSONObject.whole(name: String, range: IntRange? = null): Int? = whole(opt(name))?.takeIf { range == null || it in range }

        private fun JSONObject.line(name: String, max: Int): String = clean(opt(name) as? String, max)

        /** Одна строка без служебных знаков и иероглифов. */
        private fun clean(text: String?, max: Int): String {
            val line = text.orEmpty()
                .filterNot { it.isISOControl() || Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN || it == '<' || it == '>' }
                .replace(Regex("\\(\\s*\\)"), "").replace(Regex("\\s+"), " ").trim()
            return if (line.length <= max) line else line.take(max).substringBeforeLast(' ').trimEnd(',', ' ')
        }

        internal val types = mapOf(
            "green" to TeaType.Green, "white" to TeaType.White, "oolong" to TeaType.Oolong, "oolong_gaba" to TeaType.Gaba,
            "oolong_roasted" to TeaType.Roasted, "red" to TeaType.Red, "shu" to TeaType.Shu, "sheng" to TeaType.Sheng,
            "herbal" to TeaType.Herbal, "other" to TeaType.Other,
        )
        internal val vessels = mapOf(
            "gaiwan" to AnswerVessel.Gaiwan, "yixing" to AnswerVessel.Yixing, "porcelain_teapot" to AnswerVessel.Porcelain,
            "glass" to AnswerVessel.Glass, "mug" to AnswerVessel.Mug,
        )
    }
}
