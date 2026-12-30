package app.chaiapp.feature.tour

import android.content.res.Resources
import app.chaiapp.R
import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.BrewFull
import app.chaiapp.core.data.OwnVessel
import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.Tea
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.Tweak
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.VesselKind

/** Пример, на котором идёт объяснение. В базу не попадает, свои чаи не трогаются. */
class TourDemo(resources: Resources, val now: Long) {
    val teas: List<TeaFull>
    val brews: List<BrewFull>

    /** Чай, на карточке и таймере которого всё показывается. */
    val tea: TeaFull

    /** Тот же чай с поправкой граммов: видно строку «Вернуть». */
    val tuned: TeaFull

    /** Своя посуда для полки. */
    val vessels: List<OwnVessel> = listOf(
        OwnVessel(1, resources.getString(R.string.demo_vessel1), VesselKind.Gaiwan, true, 110),
        OwnVessel(2, resources.getString(R.string.demo_vessel2), VesselKind.Yixing, true, 130),
    )

    init {
        fun lines(id: Int) = resources.getString(id).split('\n')
        fun tea(id: Long, type: TeaType, name: Int, days: Int, count: Int, sum: Int): TeaFull {
            val s = type.scheme
            return TeaFull(
                Tea(
                    id = id, name = resources.getString(name), type = type, createdAt = now - 60 * DAY - id, lastBrewAt = now - days * DAY,
                    ratingCount = count, ratingSum = sum, tempMin = s.tempMin, tempMax = s.tempMax, rinses = s.rinses, rinseSec = s.rinseSec,
                    restSec = s.restSec, gongfu = s.gongfu, western = s.western, gongfuRatio = s.gongfuRatio, westernRatio = s.westernRatio,
                ),
            )
        }
        val first = tea(1, TeaType.Shu, R.string.demo_tea, 0, 11, 50)
        tea = first.copy(
            tea = first.tea.copy(
                gongfuNotes = lines(R.string.demo_tea_notes),
                taste = lines(R.string.demo_tea_taste),
                region = resources.getString(R.string.demo_tea_region),
                processing = resources.getString(R.string.demo_tea_processing),
                note = resources.getString(R.string.demo_tea_note),
            ),
            packs = listOf(
                Pack(
                    teaId = 1, grams = 100.0, left = 62.0, price = 21.0, currency = "€",
                    harvest = resources.getString(R.string.demo_harvest), shop = resources.getString(R.string.demo_shop),
                ),
            ),
        )
        tuned = tea.copy(tweaks = listOf(Tweak(1, Vessel.Gaiwan, Tweak.GRAMS, 7.0)))
        teas = listOf(
            tea,
            tea(2, TeaType.Oolong, R.string.demo_oolong, 1, 12, 53),
            tea(3, TeaType.Red, R.string.demo_red, 2, 7, 28),
            tea(4, TeaType.White, R.string.demo_white, 5, 9, 41),
        )
        fun brew(id: Long, of: Int, ago: Long, rating: Int, note: String = "") = BrewFull(
            Brew(
                id = id, teaId = teas[of].tea.id, at = now - ago, vessel = Vessel.Gaiwan, volume = 100, grams = 6.0,
                seconds = listOf(10, 10, 15, 20, 25), rating = rating, note = note,
            ),
            teas[of].tea,
        )
        brews = listOf(
            brew(1, 0, 2 * HOUR, 5, resources.getString(R.string.demo_record_note)),
            brew(2, 1, DAY, 4),
            brew(3, 2, DAY + 3 * HOUR, 3),
            brew(4, 3, 4 * DAY, 4),
            brew(5, 0, 9 * DAY, 4),
        )
    }

    private companion object {
        const val HOUR = 60 * 60 * 1000L
        const val DAY = 24 * HOUR
    }
}
