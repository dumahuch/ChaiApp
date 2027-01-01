package app.chaiapp.feature.stand

import app.chaiapp.core.data.Brew
import app.chaiapp.core.data.Pack
import app.chaiapp.core.data.Tea
import app.chaiapp.core.data.TeaFull
import app.chaiapp.core.data.TeaStatus
import app.chaiapp.core.tea.TeaType
import app.chaiapp.core.tea.Vessel

/** Примеры чаёв для стенда и снимков. В настоящее приложение не попадают. */
object Samples {
    private const val HOUR = 60 * 60 * 1000L
    private const val DAY = 24 * HOUR

    private fun tea(
        id: Long, now: Long, type: TeaType, name: String, region: String, processing: String, best: String,
        taste: List<String>, days: Int?, count: Int, sum: Int, packs: List<Pack>,
        notes: List<String> = emptyList(), note: String = "", vessel: Vessel = Vessel.Gaiwan, status: TeaStatus = TeaStatus.Shelf,
        palate: List<Int> = emptyList(),
    ): TeaFull {
        val s = type.scheme
        return TeaFull(
            Tea(
                id = id, name = name, type = type, status = status, createdAt = now - 60 * DAY - id, lastBrewAt = days?.let { now - it * DAY },
                ratingCount = count, ratingSum = sum, tempMin = s.tempMin, tempMax = s.tempMax, rinses = s.rinses, rinseSec = s.rinseSec,
                restSec = s.restSec, gongfu = s.gongfu, gongfuNotes = notes, western = s.western, gongfuRatio = s.gongfuRatio,
                westernRatio = s.westernRatio, taste = taste, region = region, processing = processing, bestVessel = best, note = note, vessel = vessel,
                palate = palate,
            ),
            packs.map { it.copy(teaId = id) },
        )
    }

    private fun pack(grams: Double, left: Double, price: Double, harvest: String, shop: String) =
        Pack(grams = grams, left = left, price = price, currency = "€", harvest = harvest, shop = shop)

    fun teas(now: Long): List<TeaFull> = listOf(
        tea(
            1, now, TeaType.Shu, "Шу «Мэнхай»", "Мэнхай, Юньнань", "Влажное скирдование", "Исинский чайник",
            listOf("Земля", "Какао", "Густота"), 0, 11, 50, listOf(pack(100.0, 62.0, 21.0, "Весна 2021", "Чайная лавка")),
            listOf("Земля", "Густота", "Какао", "Сладость", "Глубина"), "Густой, без постороннего запаха. Промывать обязательно.",
            palate = listOf(3, 3, 2, 1, 1, 1),
        ),
        tea(
            2, now, TeaType.Green, "Лун Цзин", "Ханчжоу, Чжэцзян", "Обжарка в котле", "Стеклянный стакан",
            listOf("Горошек", "Каштан"), 1, 12, 53, listOf(pack(100.0, 54.0, 15.0, "Весна 2026", "Чайная лавка")), vessel = Vessel.Western,
            palate = listOf(1, 2, 3, 1, 2, 1),
        ),
        tea(
            3, now, TeaType.Oolong, "Те Гуань Инь", "Аньси, Фуцзянь", "Слабое окисление", "Гайвань", listOf("Орхидея", "Сливки"), 2, 15, 63,
            listOf(pack(50.0, 6.0, 9.0, "Зима 2025", "Чайный клуб"), pack(50.0, 50.0, 11.0, "Зима 2026", "Чайный клуб")),
            listOf("Орхидея", "Сливки", "", "Сладость"),
            palate = listOf(2, 3, 2, 1, 1, 1),
        ),
        tea(
            4, now, TeaType.Red, "Дянь Хун", "Линьцан, Юньнань", "Полное окисление", "Гайвань",
            listOf("Мёд", "Сухофрукты"), 3, 7, 28, listOf(pack(100.0, 18.0, 10.0, "Осень 2025", "Чайный клуб")),
            palate = listOf(2, 3, 1, 1, 2, 1),
        ),
        tea(
            5, now, TeaType.Roasted, "Да Хун Пао", "Уишань, Фуцзянь", "Сильная обжарка", "Исинский чайник",
            listOf("Уголь", "Карамель"), 4, 21, 101, listOf(pack(150.0, 110.0, 48.0, "Весна 2024", "")), vessel = Vessel.Yixing,
            palate = listOf(3, 2, 1, 1, 2, 2),
        ),
        tea(
            6, now, TeaType.White, "Бай Му Дань", "Фудин, Фуцзянь", "Завяливание", "Гайвань",
            listOf("Цветы", "Сено"), 5, 9, 41, listOf(pack(100.0, 94.0, 11.0, "Весна 2025", "Чайный клуб")),
            palate = listOf(1, 2, 2, 1, 1, 1),
        ),
        tea(
            7, now, TeaType.Sheng, "Шен «Бин Дао»", "Бин Дао, Юньнань", "Прессованный блин", "Гайвань",
            listOf("Горчинка", "Холодок"), 14, 6, 25, listOf(pack(357.0, 220.0, 100.0, "Весна 2023", "Чайный клуб")),
            palate = listOf(2, 1, 1, 2, 3, 3),
        ),
        tea(
            8, now, TeaType.Gaba, "Алишань Габа", "Алишань, Тайвань", "", "", listOf("Ягоды"), 19, 4, 15,
            listOf(pack(50.0, 0.0, 12.0, "Зима 2025", "")), status = TeaStatus.Archive,
        ),
    )

    /** Сколько чаепитий видела жаба на стенде. */
    const val TOAD = 47

    /** Записи дневника: номер чая в списке [teas] и само чаепитие. */
    fun brews(now: Long): List<Pair<Int, Brew>> = listOf(
        0 to Brew(teaId = 1, at = now - 2 * HOUR, vessel = Vessel.Yixing, volume = 120, grams = 7.0, seconds = listOf(10, 10, 15, 20, 25), rating = 5, note = "Густой, какао с третьего пролива"),
        1 to Brew(teaId = 2, at = now - DAY, vessel = Vessel.Western, volume = 400, grams = 3.0, seconds = listOf(120), rating = 0, note = "Перелито в термос"),
        2 to Brew(teaId = 3, at = now - DAY - 3 * HOUR, vessel = Vessel.Gaiwan, volume = 100, grams = 6.0, seconds = listOf(15, 15, 0, 25, 35, 45), rating = 4),
        4 to Brew(teaId = 5, at = now - 4 * DAY, vessel = Vessel.Gaiwan, volume = 100, grams = 6.0, seconds = listOf(10, 15), rating = 0, auto = true),
        // Старше недели: видны в истории и на карточке
        0 to Brew(teaId = 1, at = now - 9 * DAY, vessel = Vessel.Gaiwan, volume = 100, grams = 6.0, seconds = listOf(10, 10, 15, 20, 25, 35, 45), rating = 4),
        3 to Brew(teaId = 4, at = now - 9 * DAY - HOUR, vessel = Vessel.Gaiwan, volume = 100, grams = 5.0, seconds = listOf(10, 10, 15), rating = 3),
        0 to Brew(teaId = 1, at = now - 40 * DAY, vessel = Vessel.Gaiwan, volume = 100, grams = 6.0, seconds = listOf(10, 10, 15, 20), rating = 5),
    )

    /** Много чаёв: появляется поиск, проверяются длинные имена и пустые карточки. */
    fun many(now: Long): List<TeaFull> = teas(now) + listOf(
        "Цзинь Цзюнь Мэй" to TeaType.Red, "Би Ло Чунь" to TeaType.Green, "Дун Дин" to TeaType.Oolong,
        "Шу Пу «Гунтин» императорский, блин 357 граммов" to TeaType.Shu, "Иван-чай с ромашкой" to TeaType.Herbal,
        "Цзюнь Шань Инь Чжэнь" to TeaType.Other, "Бай Хао Инь Чжэнь" to TeaType.White,
    ).mapIndexed { i, (name, type) -> tea(20L + i, now, type, name, "", "", "", emptyList(), null, 0, 0, emptyList()) }
}
