package app.chaiapp.core.data

import android.content.Context
import androidx.room3.withWriteTransaction
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.clean
import app.chaiapp.core.tea.consume
import app.chaiapp.core.tea.grams
import app.chaiapp.core.tea.gramsTweak
import app.chaiapp.core.tea.left
import app.chaiapp.core.tea.recipeSeconds
import app.chaiapp.core.tea.seconds
import app.chaiapp.core.tea.survivingTweaks
import app.chaiapp.core.tea.volume
import app.chaiapp.core.tea.withVolume
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class SortOrder { Recent, Name, Rating }

/** Все данные приложения. Каждое изменение идёт одной операцией базы: либо целиком, либо никак. */
class TeaRepository(private val db: ChaiDatabase, val photos: PhotoStore, private val now: () -> Long = System::currentTimeMillis) {
    private val dao = db.dao()

    val teas: Flow<List<TeaFull>> = dao.teas()
    val drafts: Flow<List<Draft>> = dao.drafts()
    val sort: Flow<SortOrder> = dao.setting(SORT).map { saved -> SortOrder.entries.firstOrNull { it.name == saved } ?: SortOrder.Recent }
    val currency: Flow<String> = dao.setting(CURRENCY).map { it ?: DEFAULT_CURRENCY }

    fun watchTea(id: Long): Flow<TeaFull?> = dao.watchTea(id)
    fun brews(teaId: Long): Flow<List<Brew>> = dao.brews(teaId)
    suspend fun tea(id: Long): TeaFull? = dao.tea(id)

    suspend fun setSort(order: SortOrder) = dao.putSetting(Setting(SORT, order.name))

    /** Сохранить форму. [build] получает прежний чай (или null) и отдаёт новый вместе с пачками. */
    suspend fun saveTea(id: Long?, draftId: Long?, build: (TeaFull?, Long) -> Pair<Tea, List<Pack>>): Long = db.withWriteTransaction {
        val old = id?.let { dao.tea(it) }
        val (tea, packs) = build(old, now())
        val savedId = if (old == null) {
            dao.insertTea(tea.copy(id = 0))
        } else {
            dao.updateTea(tea.copy(id = old.tea.id))
            replaceTweaks(old.tea.id, survivingTweaks(old.tweaks, old.tea, tea))
            old.tea.id
        }
        replacePacks(savedId, packs)
        draftId?.let { dao.deleteDraft(it) }
        savedId
    }

    suspend fun setVessel(id: Long, vessel: Vessel) = change(id) { dao.updateTea(it.tea.copy(vessel = vessel)) }

    suspend fun setVolume(id: Long, volume: Int) = change(id) { dao.updateTea(it.tea.withVolume(volume)) }

    /** Кнопки «−» и «+»: считаем от того, что сейчас в базе, иначе быстрые нажатия теряются. */
    suspend fun stepVolume(id: Long, direction: Int) = change(id) {
        dao.updateTea(it.tea.withVolume(it.tea.volume + direction * it.tea.vessel.step))
    }

    suspend fun setGrams(id: Long, value: Double) = change(id) { putGrams(it, value) }

    suspend fun stepGrams(id: Long, direction: Int) = change(id) { tea ->
        tea.grams?.let { putGrams(tea, it + direction * 0.5) }
    }

    private suspend fun putGrams(full: TeaFull, value: Double) {
        val tweak = full.gramsTweak(value)
        if (tweak == null) dao.deleteTweak(full.tea.id, full.tea.vessel, Tweak.GRAMS) else dao.putTweaks(listOf(tweak))
    }

    /** Вернуть рецепт нынешней посуды. Отдаёт убранные поправки, чтобы это можно было отменить. */
    suspend fun resetTweaks(id: Long): List<Tweak> = db.withWriteTransaction {
        val full = dao.tea(id) ?: return@withWriteTransaction emptyList()
        val (gone, kept) = full.tweaks.partition { it.vessel == full.tea.vessel }
        replaceTweaks(id, kept)
        gone
    }

    suspend fun restoreTweaks(tweaks: List<Tweak>) = dao.putTweaks(tweaks)

    /** Новая пачка. Пустые старые уходят, архивный чай возвращается на полку. */
    suspend fun addPack(id: Long, pack: Pack) = change(id) { full ->
        val old = if (full.left <= 0) emptyList() else full.packs
        val grams = clean(pack.grams)
        replacePacks(id, old + pack.copy(grams = grams, left = grams))
        dao.setStatus(id, TeaStatus.Shelf)
    }

    suspend fun setStatus(id: Long, status: TeaStatus) = dao.setStatus(id, status)

    /* Чаепития */

    val diary: Flow<List<BrewFull>> = dao.diary()

    suspend fun brew(id: Long): Brew? = dao.brew(id)

    /** Записать чаепитие: граммы уходят из остатка, жаба темнеет, начатое чаепитие больше не ждёт. Null: чая уже нет. */
    suspend fun recordBrew(brew: Brew): TeaFull? = db.withWriteTransaction {
        dao.deleteSetting(SESSION)
        val full = dao.tea(brew.teaId) ?: return@withWriteTransaction null
        dao.insertBrew(brew)
        dao.updateTea(full.tea.rated(0, brew.rating).copy(lastBrewAt = maxOf(brew.at, full.tea.lastBrewAt ?: 0)))
        if (brew.grams > 0 && full.packs.isNotEmpty()) replacePacks(brew.teaId, consume(full.packs, brew.grams))
        dao.putSetting(Setting(TOAD, ((dao.settingNow(TOAD)?.toIntOrNull() ?: 0) + 1).toString()))
        dao.tea(brew.teaId)
    }

    /** Поставить или сменить оценку и заметку. Отдаёт прежнюю запись, чтобы это можно было отменить. */
    suspend fun rateBrew(id: Long, rating: Int, note: String): Brew? = db.withWriteTransaction {
        val old = dao.brew(id) ?: return@withWriteTransaction null
        dao.updateBrew(old.copy(rating = rating, note = note.trim()))
        dao.tea(old.teaId)?.let { dao.updateTea(it.tea.rated(old.rating, rating)) }
        old
    }

    private fun Tea.rated(old: Int, new: Int) = copy(
        ratingCount = ratingCount + (if (new > 0) 1 else 0) - (if (old > 0) 1 else 0),
        ratingSum = ratingSum + new - old,
    )

    /** Прежняя поправка ко времени шага; [value] null: её не было. */
    class OldTweak(val value: Double?)

    /** Запомнить своё время шага для этой посуды. Null: время то же, что и было, или такого шага в рецепте уже нет. */
    suspend fun tweakSeconds(id: Long, vessel: Vessel, step: String, seconds: Int): OldTweak? = db.withWriteTransaction {
        val full = dao.tea(id)?.let { it.copy(tea = it.tea.copy(vessel = vessel)) } ?: return@withWriteTransaction null
        val recipe = full.tea.recipeSeconds(step)
        if (recipe == null || full.seconds(step) == seconds) return@withWriteTransaction null
        val old = full.tweaks.firstOrNull { it.vessel == vessel && it.step == step }?.value
        restoreTweak(id, vessel, step, if (seconds == recipe) null else seconds.toDouble())
        OldTweak(old)
    }

    suspend fun restoreTweak(id: Long, vessel: Vessel, step: String, value: Double?) {
        if (value == null) dao.deleteTweak(id, vessel, step) else dao.putTweaks(listOf(Tweak(id, vessel, step, value)))
    }

    /** Начатое чаепитие: переживает выгрузку приложения. */
    suspend fun brewSession(): String? = dao.settingNow(SESSION)

    suspend fun saveBrewSession(text: String?) = if (text == null) dao.deleteSetting(SESSION) else dao.putSetting(Setting(SESSION, text))

    /** Про закрытые уведомления спрашиваем один раз. */
    suspend fun ringAsked(): Boolean = dao.settingNow(RING_ASKED) != null

    suspend fun setRingAsked() = dao.putSetting(Setting(RING_ASKED, "1"))

    suspend fun draft(id: Long): Draft? = dao.draft(id)

    suspend fun saveDraft(id: Long?, form: String) {
        dao.putDraft(Draft(id = id ?: 0, savedAt = now(), form = form))
    }

    suspend fun deleteDraft(id: Long) = dao.deleteDraft(id)

    /** Снимки, оставшиеся от брошенных форм. */
    suspend fun cleanPhotos() {
        val inDrafts = dao.draftForms().mapNotNull { Regex(""""photo":"([^"]+)"""").find(it)?.groupValues?.get(1) }
        photos.clean((dao.photos() + inDrafts).toSet(), now())
    }

    /** Только для стенда: заменить всё содержимое примерами. */
    suspend fun replaceAll(teas: List<TeaFull>, brews: List<Pair<Int, Brew>>) = db.withWriteTransaction {
        dao.deleteAllTeas()
        dao.deleteAllDrafts()
        val ids = teas.map { full ->
            val id = dao.insertTea(full.tea.copy(id = 0))
            replacePacks(id, full.packs)
            id
        }
        brews.forEach { (index, brew) -> dao.insertBrew(brew.copy(id = 0, teaId = ids[index])) }
    }

    private suspend fun change(id: Long, block: suspend (TeaFull) -> Unit) = db.withWriteTransaction { dao.tea(id)?.let { block(it) } ?: Unit }

    private suspend fun replacePacks(teaId: Long, packs: List<Pack>) {
        dao.deletePacks(teaId)
        dao.insertPacks(packs.map { it.copy(id = 0, teaId = teaId) })
    }

    private suspend fun replaceTweaks(teaId: Long, tweaks: List<Tweak>) {
        dao.deleteTweaks(teaId)
        dao.putTweaks(tweaks)
    }

    companion object {
        private const val SORT = "sort"
        private const val CURRENCY = "currency"
        private const val SESSION = "session"
        private const val RING_ASKED = "ring_asked"

        /** Сколько чаепитий видела жаба. Удаление всей истории этот счёт не меняет. */
        private const val TOAD = "toad"
        const val DEFAULT_CURRENCY = "€"

        fun create(context: Context) = TeaRepository(ChaiDatabase.open(context), PhotoStore(context))
    }
}
