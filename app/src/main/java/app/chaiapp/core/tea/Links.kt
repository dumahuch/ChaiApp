package app.chaiapp.core.tea

/** Адрес страницы магазина: «shop.com/tea» становится https. Пустая строка: ссылки нет. Null: это не адрес. */
fun linkOf(text: String): String? {
    val typed = text.trim()
    if (typed.isEmpty()) return ""
    val full = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(typed) && !Regex("^[^/:]+\\.[^/:]+:\\d+").containsMatchIn(typed)) typed else "https://$typed"
    val ok = full.length <= MAX_LINK && Regex("^https://[^\\s./@:]+(\\.[^\\s./@:]+)+(/\\S*|\\?\\S*)?$", RegexOption.IGNORE_CASE).matches(full)
    return if (ok) full else null
}

/** «https://shop.com/tea» это shop.com. */
fun hostOf(link: String): String = link.removePrefix("https://").substringBefore('/').substringBefore('?').lowercase().removePrefix("www.")

/**
 * Адрес из текста, которым поделилось другое приложение или который лежит в буфере. Рядом с ним бывает
 * что угодно (название товара, реклама): берётся только первый адрес сайта, остальное отбрасывается.
 */
fun linkIn(text: String?): String? {
    val source = text?.take(MAX_SHARED) ?: return null
    val found = Regex("https?://\\S+", RegexOption.IGNORE_CASE).find(source)?.value
        // Адрес могли скопировать и без https, тогда в тексте нет ничего другого
        ?: source.trim().takeIf { Regex("^[^\\s:/@]+\\.\\p{L}{2,}(/\\S*)?$").matches(it) }
        ?: return null
    val clean = found.replace(Regex("^http://", RegexOption.IGNORE_CASE), "https://").trimEnd('.', ',', ';', '!', ')', ']', '>', '»', '"', '\'')
    return linkOf(clean)?.takeIf { it.isNotEmpty() }
}

private const val MAX_LINK = 1000
private const val MAX_SHARED = 10_000
