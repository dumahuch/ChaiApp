package app.chaiapp.feature.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Выпуск на GitHub: номер версии, адрес файла и его размер в байтах. */
data class Release(val version: String, val url: String, val size: Long)

sealed interface UpdateState {
    /** Ещё не спрашивали. */
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object Latest : UpdateState
    data object NoNet : UpdateState
    data class Found(val release: Release) : UpdateState
    /** [part]: сколько скачано, от 0 до 100. */
    data class Loading(val release: Release, val part: Int) : UpdateState
    data class Ready(val release: Release) : UpdateState
    data class Failed(val release: Release) : UpdateState

    val found: Release?
        get() = when (this) {
            is Found -> release
            is Loading -> release
            is Ready -> release
            is Failed -> release
            else -> null
        }
}

private const val LATEST = "https://api.github.com/repos/dumahuch/ChaiApp/releases/latest"

/** Файл берём только из выпусков своего репозитория. */
private const val FILES = "https://github.com/dumahuch/ChaiApp/releases/download/"
private const val MAX_SIZE = 200L * 1024 * 1024
private const val DAY_MS = 24L * 60 * 60 * 1000
private const val TIMEOUT_MS = 20_000

/** Номера вида 0.3 или 1.2.1 сравниваются по частям: 0.10 новее 0.9. */
fun isNewer(candidate: String, current: String): Boolean {
    val a = parts(candidate) ?: return false
    val b = parts(current) ?: return false
    for (i in 0 until maxOf(a.size, b.size)) {
        val diff = (a.getOrNull(i) ?: 0).compareTo(b.getOrNull(i) ?: 0)
        if (diff != 0) return diff > 0
    }
    return false
}

private fun parts(version: String): List<Int>? {
    val numbers = version.split('.').map { it.toIntOrNull() }
    return if (numbers.any { it == null }) null else numbers.filterNotNull()
}

/** Ответ GitHub о последнем выпуске. Null: годного файла в нём нет. */
fun releaseOf(answer: String): Release? = runCatching {
    val json = JSONObject(answer)
    val version = json.getString("tag_name").removePrefix("v")
    val assets = json.getJSONArray("assets")
    (0 until assets.length()).asSequence()
        .map { assets.getJSONObject(it) }
        .map { Release(version, it.getString("browser_download_url"), it.getLong("size")) }
        .firstOrNull { parts(version) != null && it.url.startsWith(FILES) && it.url.endsWith(".apk") && it.size in 1..MAX_SIZE }
}.getOrNull()

/** Откуда берутся выпуски. Проверки подставляют свой. */
interface ReleaseSource {
    /** Null: выпусков ещё нет. */
    fun latest(): String?

    fun load(url: String, into: File, progress: (Long) -> Unit)
}

object GitHubReleases : ReleaseSource {
    private fun open(address: String) = (URI(address).toURL().openConnection() as HttpURLConnection).apply {
        connectTimeout = TIMEOUT_MS
        readTimeout = TIMEOUT_MS
        setRequestProperty("User-Agent", "ChaiApp")
    }

    override fun latest(): String? {
        val connection = open(LATEST)
        try {
            if (connection.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    override fun load(url: String, into: File, progress: (Long) -> Unit) {
        val connection = open(url)
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            connection.inputStream.use { input ->
                into.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        done += read
                        if (done > MAX_SIZE) throw IOException("too big")
                        output.write(buffer, 0, read)
                        progress(done)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}

/** Скачанный файл и правда новая версия этого приложения. Подпись при установке сверяет сам Android. */
private fun isOurUpdate(context: Context, file: File): Boolean {
    val new = context.packageManager.getPackageArchiveInfo(file.path, 0) ?: return false
    val old = context.packageManager.getPackageInfo(context.packageName, 0)
    return new.packageName == context.packageName && new.longVersionCode > old.longVersionCode
}

/**
 * Обновление из выпусков на GitHub: одно на всё приложение. Раз в день само спрашивает, есть ли новая
 * версия; скачивает только по нажатию; ставит Android, и он спрашивает человека.
 */
class Updater(
    context: Context,
    private val scope: CoroutineScope,
    private val current: String,
    private val source: ReleaseSource = GitHubReleases,
    private val now: () -> Long = System::currentTimeMillis,
    private val suits: (Context, File) -> Boolean = ::isOurUpdate,
) {
    private val context = context.applicationContext
    private val saved = this.context.getSharedPreferences("update", Context.MODE_PRIVATE)
    private val folder = File(this.context.cacheDir, "update")

    private val mutable = MutableStateFlow(remembered())
    val state: StateFlow<UpdateState> = mutable

    private val sheet = MutableStateFlow(false)
    /** Открыта ли шторка обновления. */
    val open: StateFlow<Boolean> = sheet

    private val offered = MutableStateFlow(saved.getString("offered", null))
    val offeredVersion: StateFlow<String?> = offered

    /** Найденное раньше не забывается до следующего запуска. */
    private fun remembered(): UpdateState {
        val version = saved.getString("version", null)
        val url = saved.getString("url", null)
        if (version == null || url == null || !isNewer(version, current)) return UpdateState.Idle
        return UpdateState.Found(Release(version, url, saved.getLong("size", 0)))
    }

    fun checkDaily() {
        val since = now() - saved.getLong("checked", 0)
        if (since < 0 || since >= DAY_MS) check()
    }

    fun check() {
        val before = mutable.value
        if (before is UpdateState.Checking || before is UpdateState.Loading) return
        mutable.value = UpdateState.Checking
        scope.launch(Dispatchers.IO) {
            mutable.value = runCatching { source.latest() }.fold(
                onSuccess = { answer ->
                    saved.edit { putLong("checked", now()) }
                    val release = answer?.let(::releaseOf)?.takeIf { isNewer(it.version, current) }
                    remember(release)
                    when {
                        release == null -> UpdateState.Latest
                        // Уже скачанное заново не предлагаем скачивать
                        before is UpdateState.Ready && before.release == release -> before
                        else -> UpdateState.Found(release)
                    }
                },
                // Без связи известное раньше остаётся
                onFailure = { if (before.found != null) before else UpdateState.NoNet },
            )
        }
    }

    private fun remember(release: Release?) = saved.edit {
        if (release == null) {
            remove("version")
            remove("url")
            remove("size")
        } else {
            putString("version", release.version)
            putString("url", release.url)
            putLong("size", release.size)
        }
    }

    /** Нажали на строку в настройках: известное показать, иначе спросить. */
    fun tap() {
        if (mutable.value.found != null) show() else check()
    }

    fun show() {
        sheet.value = true
    }

    /** Закрыли шторку: об этой версии сами больше не напоминаем. */
    fun close() {
        sheet.value = false
        val version = mutable.value.found?.version ?: return
        offered.value = version
        saved.edit { putString("offered", version) }
    }

    private fun file(release: Release) = File(folder, "ChaiApp-${release.version}.apk")

    fun download() {
        val release = mutable.value.found ?: return
        if (mutable.value is UpdateState.Loading) return
        mutable.value = UpdateState.Loading(release, 0)
        scope.launch(Dispatchers.IO) {
            val ok = runCatching {
                folder.deleteRecursively()
                folder.mkdirs()
                val file = file(release)
                source.load(release.url, file) { done ->
                    mutable.value = UpdateState.Loading(release, (done * 100 / release.size.coerceAtLeast(1)).toInt().coerceIn(0, 100))
                }
                file.length() == release.size && suits(context, file)
            }.getOrDefault(false)
            if (!ok) folder.deleteRecursively()
            mutable.value = if (ok) UpdateState.Ready(release) else UpdateState.Failed(release)
        }
    }

    /** Системное окно установки. Разрешение «из этого источника» Android спросит сам. */
    fun install() {
        val release = (mutable.value as? UpdateState.Ready)?.release ?: return
        // Android мог очистить кэш: тогда качаем заново
        if (!file(release).exists()) {
            mutable.value = UpdateState.Found(release)
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file(release))
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure { mutable.value = UpdateState.Failed(release) }
    }
}
