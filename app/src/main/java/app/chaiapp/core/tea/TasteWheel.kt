package app.chaiapp.core.tea

/**
 * Постоянный словарь вкусов и ароматов чая на основе колеса ITMA.
 * Девять семейств (по 6 базовых нот в каждом): на карточке живут точные слова,
 * а профиль на телефоне раскладывает их по семействам без ИИ.
 */
enum class TasteFamily(
    val notesRu: List<String>,
    val notesEn: List<String>,
    private val stems: List<String>,
) {
    Floral(
        notesRu = listOf("Орхидея", "Жасмин", "Османтус", "Роза", "Жимолость", "Лаванда"),
        notesEn = listOf("Orchid", "Jasmine", "Osmanthus", "Rose", "Honeysuckle", "Lavender"),
        stems = listOf(
            "цвет", "орхиде", "жасмин", "османтус", "роз", "жимолост", "лаванд", "сирен", "лип", "нектарин", "бутон",
            "floral", "flower", "orchid", "jasmine", "osmanthus", "rose", "honeysuckle", "lavender", "blossom", "lilac", "linden",
        ),
    ),
    Fruity(
        notesRu = listOf("Чернослив", "Курага", "Персик", "Цитрус", "Слива", "Ягоды"),
        notesEn = listOf("Prune", "Dried apricot", "Peach", "Citrus", "Plum", "Berry"),
        stems = listOf(
            "фрукт", "сухофрукт", "чернослив", "кураг", "абрикос", "персик", "цитрус", "лимон", "апельсин", "бергамот",
            "слив", "ягод", "малин", "смородин", "вишн", "изюм", "финик", "яблок", "груш", "манго", "ананас", "дыня",
            "fruit", "prune", "apricot", "peach", "citrus", "lemon", "orange", "bergamot", "plum", "berry", "cherry",
            "raisin", "date", "apple", "pear", "mango", "pineapple", "melon",
        ),
    ),
    Sweet(
        notesRu = listOf("Мёд", "Карамель", "Сливки", "Тростниковый сахар", "Ваниль", "Бисквит"),
        notesEn = listOf("Honey", "Caramel", "Cream", "Brown sugar", "Vanilla", "Biscuit"),
        stems = listOf(
            "слад", "мед", "мёд", "карамел", "сливк", "сливоч", "сахар", "ванил", "бисквит", "ирис", "паток", "сироп",
            "выпечк", "конфет", "крем", "печен",
            "sweet", "honey", "caramel", "cream", "butter", "sugar", "vanilla", "biscuit", "toffee", "molasses", "syrup", "pastry",
        ),
    ),
    Nutty(
        notesRu = listOf("Какао", "Грецкий орех", "Каштан", "Миндаль", "Солод", "Тост"),
        notesEn = listOf("Cocoa", "Walnut", "Chestnut", "Almond", "Malt", "Toast"),
        stems = listOf(
            "орех", "какао", "шоколад", "каштан", "миндал", "фундук", "арахис", "солод", "тост", "хлеб", "корк", "жарен",
            "прогрев", "семечк", "зерн", "кофе", "кедр",
            "nut", "cocoa", "chocolate", "walnut", "chestnut", "almond", "hazelnut", "peanut", "malt", "toast", "bread",
            "roast", "grain", "coffee",
        ),
    ),
    Woody(
        notesRu = listOf("Кора", "Влажное дерево", "Камфора", "Мокрая земля", "Лес", "Хвоя"),
        notesEn = listOf("Bark", "Wet wood", "Camphor", "Damp earth", "Forest floor", "Pine"),
        stems = listOf(
            "дерев", "древес", "кор", "камфор", "земл", "почв", "лес", "хво", "сосн", "мох", "мх", "дуб", "гумус",
            "подвал", "погреб", "прел", "сухолист", "торф", "опилк",
            "wood", "bark", "camphor", "earth", "soil", "forest", "pine", "moss", "oak", "humus", "cellar", "damp", "peat",
        ),
    ),
    Spicy(
        notesRu = listOf("Корица", "Имбирь", "Гвоздика", "Перец", "Бадьян", "Лакрица"),
        notesEn = listOf("Cinnamon", "Ginger", "Clove", "Pepper", "Star anise", "Licorice"),
        stems = listOf(
            "прян", "специ", "кориц", "имбир", "гвоздик", "перец", "перц", "бадьян", "анис", "лакриц", "мускат", "кардамон",
            "spic", "cinnamon", "ginger", "clove", "pepper", "anise", "licorice", "nutmeg", "cardamom",
        ),
    ),
    Smoky(
        notesRu = listOf("Костёр", "Дым", "Табак", "Кожа", "Уголь", "Зола"),
        notesEn = listOf("Campfire", "Smoke", "Tobacco", "Leather", "Charcoal", "Ash"),
        stems = listOf(
            "дым", "кост", "копч", "табак", "кож", "угол", "зол", "пепел", "смол",
            "smok", "campfire", "tobacco", "leather", "charcoal", "ash", "tar", "bonfire",
        ),
    ),
    Vegetal(
        notesRu = listOf("Свежая трава", "Сено", "Полынь", "Бамбук", "Горошек", "Мята"),
        notesEn = listOf("Fresh grass", "Hay", "Mugwort", "Bamboo", "Green pea", "Mint"),
        stems = listOf(
            "трав", "сен", "полын", "бамбук", "горош", "мята", "мятн", "зелен", "шпинат", "луг", "листь", "эвкалипт", "чабрец",
            "grass", "hay", "herb", "vegetal", "mugwort", "bamboo", "pea", "mint", "green", "spinach", "meadow", "thyme", "eucalyptus",
        ),
    ),
    Mineral(
        notesRu = listOf("Мокрый камень", "Скала", "Мел", "Водоросли", "Морская соль", "Умами"),
        notesEn = listOf("Wet stone", "Rock mineral", "Chalk", "Seaweed", "Sea salt", "Umami"),
        stems = listOf(
            "минерал", "камен", "камн", "скал", "мел", "гранит", "водоросл", "морск", "сол", "умам", "бульон", "нори", "металл",
            "mineral", "stone", "rock", "chalk", "granite", "seaweed", "marine", "salt", "umami", "broth", "nori", "petrichor",
        ),
    ),
    ;

    fun notes(language: String): List<String> = if (language == "Russian") notesRu else notesEn

    /** Подходит ли слово [word] к этому семейству. */
    fun matches(word: String): Boolean {
        val text = word.trim().lowercase()
        if (text.isEmpty()) return false
        val exact = notesRu + notesEn
        if (exact.any { it.equals(text, ignoreCase = true) }) return true
        val parts = text.split(SPLIT).filter { it.isNotEmpty() }
        return stems.any { stem -> parts.any { part -> part.startsWith(stem) || (stem.length >= 4 && part.contains(stem)) } }
    }

    private companion object {
        val SPLIT = Regex("""[\s\-/,.;:()]+""")
    }
}

/** Определить семейство для одной ноты; null: свободное слово вне словаря. */
fun tasteFamilyOf(word: String): TasteFamily? {
    val text = word.trim()
    if (text.isEmpty()) return null
    // Сначала точное совпадение, чтобы «тростниковый сахар» не уехал в соседнее семейство
    TasteFamily.entries.firstOrNull { family ->
        (family.notesRu + family.notesEn).any { it.equals(text, ignoreCase = true) }
    }?.let { return it }
    return TasteFamily.entries.firstOrNull { it.matches(text) }
}

/** Все семейства, которые встретились в списке нот чая. */
fun tasteFamiliesOf(words: List<String>): Set<TasteFamily> = words.mapNotNull(::tasteFamilyOf).toSet()

/** Список слов для системного промпта ИИ на выбранном языке. */
fun tasteVocabulary(language: String): String =
    TasteFamily.entries.joinToString("; ") { family -> family.notes(language).joinToString(", ") }
