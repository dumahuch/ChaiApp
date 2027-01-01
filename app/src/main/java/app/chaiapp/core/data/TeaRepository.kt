package app.chaiapp.core.data

import android.content.Context
import androidx.room3.withWriteTransaction
import java.time.Instant
import java.time.ZoneId
import app.chaiapp.core.tea.Vessel
import app.chaiapp.core.tea.afterEdit
import app.chaiapp.core.tea.clean
import app.chaiapp.core.tea.consume
import app.chaiapp.core.tea.grams
import app.chaiapp.core.tea.gramsTweak
import app.chaiapp.core.tea.hasTime
import app.chaiapp.core.tea.hostOf
import app.chaiapp.core.tea.inOwn
import app.chaiapp.core.tea.inStandard
import app.chaiapp.core.tea.left
import app.chaiapp.core.tea.recipeSeconds
import app.chaiapp.core.tea.seconds
import app.chaiapp.core.tea.survivingTweaks
import app.chaiapp.core.tea.volume
import app.chaiapp.core.tea.withVolume
import app.chaiapp.core.tea.withoutOwn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class SortOrder { Recent, Name, Rating }

/** Звук конца шага. Первый стоит с самого начала. */
enum class TimerSound { Chime, Bowl, Drop }

/** Настройки и сведения о последней копии. */
data class Prefs(
    val sound: TimerSound = TimerSound.Chime,
    /** Звонить и тогда, когда телефон в беззвучном режиме. */
    val silent: Boolean = true,
    val pets: Boolean = true,
    val currency: String = TeaRepository.DEFAULT_CURRENCY,
    val copiedAt: Long? = null,
    val copiedBytes: Long = 0,
    /** На вопрос «показать, как тут всё устроено?» уже ответили. */
    val toured: Boolean = false,
    val historyKeep: HistoryKeep = HistoryKeep.Forever,
    val ai: AiPrefs = AiPrefs(),
) {
    companion object {
        fun of(settings: List<Setting>): Prefs {
            val saved = settings.associate { it.name to it.value }
            return Prefs(
                sound = TimerSound.entries.firstOrNull { it.name == saved[TeaRepository.SOUND] } ?: TimerSound.Chime,
                silent = saved[TeaRepository.SILENT] != "0",
                pets = saved[TeaRepository.PETS] != "0",
                currency = saved[TeaRepository.CURRENCY] ?: TeaRepository.DEFAULT_CURRENCY,
                copiedAt = saved[TeaRepository.COPIED_AT]?.toLongOrNull(),
                copiedBytes = saved[TeaRepository.COPIED_BYTES]?.toLongOrNull() ?: 0,
                toured = saved[TeaRepository.TOURED] == "1",
                historyKeep = HistoryKeep.entries.firstOrNull { it.name == saved[TeaRepository.HISTORY_KEEP] } ?: HistoryKeep.Forever,
                ai = AiPrefs.of(saved),
            )
        }
    }
}

/** Сколько времени хранить записи дневника; сами чаи на полке не удаляются. */
enum class HistoryKeep(val months: Int?) {
    Forever(null),
    Months6(6),
    Year1(12),
    Years2(24),
    ;

    fun cutoff(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? = months?.let {
        Instant.ofEpochMilli(now).atZone(zone).minusMonths(it.toLong()).toInstant().toEpochMilli()
    }
}

/** Всё, что уходит в резервную копию и возвращается из неё. */
data class Snapshot(
    val teas: List<Tea>,
    val packs: List<Pack>,
    val tweaks: List<Tweak>,
    val brews: List<Brew>,
    val vessels: List<OwnVessel>,
    val drafts: List<Draft>,
    val settings: List<Setting>,
) {
    /** Чаи, которые человек видит: удалённые остаются только ради дневника. */
    val shownTeas: Int get() = teas.count { it.status != TeaStatus.Gone }
    val isEmpty: Boolean get() = teas.isEmpty() && drafts.isEmpty() && vessels.isEmpty()
}

/** Все данные приложения. Каждое изменение идёт одной операцией базы: либо целиком, либо никак. */
class TeaRepository(private val db: ChaiDatabase, val photos: PhotoStore, private val now: () -> Long = System::currentTimeMillis) {
    private val dao = db.dao()

    val teas: Flow<List<TeaFull>> = dao.teas()
    val drafts: Flow<List<Draft>> = dao.drafts()
    val sort: Flow<SortOrder> = dao.setting(SORT).map { saved -> SortOrder.entries.firstOrNull { it.name == saved } ?: SortOrder.Recent }

    /** Имена прежних продавцов, последние первыми, каждый один раз. */
    val shops: Flow<List<String>> = dao.shops().map { list -> list.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() } }.distinctUntilChanged()
    val currency: Flow<String> = dao.setting(CURRENCY).map { it ?: DEFAULT_CURRENCY }

    val prefs: Flow<Prefs> = dao.settings().map(Prefs::of).distinctUntilChanged()

    suspend fun prefsNow(): Prefs = Prefs.of(dao.settingsNow())

    suspend fun setSound(sound: TimerSound) = dao.putSetting(Setting(SOUND, sound.name))

    suspend fun setSilent(on: Boolean) = dao.putSetting(Setting(SILENT, if (on) "1" else "0"))

    suspend fun setPets(on: Boolean) = dao.putSetting(Setting(PETS, if (on) "1" else "0"))

    suspend fun countBrews(): Int = dao.countBrews()

    suspend fun countBrewsBefore(keep: HistoryKeep): Int =
        keep.cutoff(now())?.let { dao.countBrewsBefore(it) } ?: 0

    suspend fun setHistoryKeep(keep: HistoryKeep): Int = db.withWriteTransaction {
        dao.putSetting(Setting(HISTORY_KEEP, keep.name))
        keep.cutoff(now())?.let { dao.deleteBrewsBefore(it) } ?: 0
    }

    suspend fun pruneHistory(): Int {
        val saved = dao.settingNow(HISTORY_KEEP)
        val keep = HistoryKeep.entries.firstOrNull { it.name == saved } ?: HistoryKeep.Forever
        val cutoff = keep.cutoff(now()) ?: return 0
        return dao.deleteBrewsBefore(cutoff)
    }

    /** Удалить всю историю чаепитий. Полка, остаток в пачках и счёт жабы не меняются. */
    suspend fun clearHistory(): Int = dao.deleteAllBrews()

    suspend fun setToured() = dao.putSetting(Setting(TOURED, "1"))

    /** Новые цены пойдут в этой валюте, прежние остаются в своей. */
    suspend fun setCurrency(currency: String) = dao.putSetting(Setting(CURRENCY, currency))

    /* ИИ и деньги */

    suspend fun setAiOn(on: Boolean) = dao.putSetting(Setting(AiPrefs.ON, if (on) "1" else "0"))

    suspend fun setAiDraw(on: Boolean) = dao.putSetting(Setting(AiPrefs.DRAW, if (on) "1" else "0"))

    /** Какую картинку выбрали в прошлый раз. */
    suspend fun setAiPicture(kind: PictureKind) = dao.putSetting(Setting(AiPrefs.PICTURE, kind.name))

    suspend fun setAiKeyBad(bad: Boolean) = dao.putSetting(Setting(AiPrefs.KEY_BAD, if (bad) "1" else "0"))

    /** Способ оплаты вместе с его числом: остатком или пределом. */
    suspend fun setAiPay(pay: AiPay, balance: Long? = null, limit: Int? = null) = db.withWriteTransaction {
        dao.putSetting(Setting(AiPrefs.PAY, pay.name))
        balance?.let { dao.putSetting(Setting(AiPrefs.BALANCE, it.toString())) }
        limit?.let { dao.putSetting(Setting(AiPrefs.LIMIT, it.toString())) }
    }

    /** Ключ удалён: остаток относился к его счёту. Траты месяца остаются. */
    suspend fun forgetAiPay() = db.withWriteTransaction {
        listOf(AiPrefs.PAY, AiPrefs.BALANCE, AiPrefs.KEY_BAD).forEach { dao.deleteSetting(it) }
    }

    /** Записать трату; меньше нуля: вернуть лишнее, когда пришёл точный счёт. */
    suspend fun chargeAi(cost: Long) = db.withWriteTransaction {
        if (cost == 0L) return@withWriteTransaction
        val ai = Prefs.of(dao.settingsNow()).ai
        val month = AiPrefs.monthOf(now())
        dao.putSetting(Setting(AiPrefs.SPENT, (ai.spentIn(month) + cost).coerceAtLeast(0).toString()))
        dao.putSetting(Setting(AiPrefs.SPENT_MONTH, month))
        if (ai.pay == AiPay.Before) dao.putSetting(Setting(AiPrefs.BALANCE, (ai.balance - cost).coerceAtLeast(0).toString()))
    }

    suspend fun setCopied(bytes: Long) = db.withWriteTransaction {
        dao.putSetting(Setting(COPIED_AT, now().toString()))
        dao.putSetting(Setting(COPIED_BYTES, bytes.toString()))
    }

    /* Резервная копия */

    /** Всё разом, одним согласованным слепком. */
    suspend fun snapshot(): Snapshot = db.withWriteTransaction {
        Snapshot(
            dao.allTeas(), dao.allPacks(), dao.allTweaks(), dao.allBrews(), dao.allVessels(), dao.allDrafts(),
            dao.settingsNow().filter { it.name in COPIED_SETTINGS },
        )
    }

    /** Заменить всё содержимым копии. Одна операция базы: либо целиком, либо всё остаётся как было. */
    suspend fun restore(snapshot: Snapshot) = db.withWriteTransaction {
        dao.deleteAllTeas()
        dao.deleteAllVessels()
        dao.deleteAllDrafts()
        // Начатое чаепитие ссылается на прежние номера чаёв
        dao.deleteSetting(SESSION)
        COPIED_SETTINGS.forEach { dao.deleteSetting(it) }
        snapshot.settings.filter { it.name in COPIED_SETTINGS }.forEach { dao.putSetting(it) }
        snapshot.vessels.forEach { dao.putVessel(it) }
        snapshot.teas.forEach { dao.insertTea(it) }
        dao.insertPacks(snapshot.packs)
        dao.putTweaks(snapshot.tweaks)
        snapshot.brews.forEach { dao.insertBrew(it) }
        snapshot.drafts.forEach { dao.putDraft(it) }
    }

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

    /* Своя посуда */

    /** Вся, вместе с удалённой: ту ещё называет дневник. Последняя, в которой заваривали, первой, новая тоже. */
    val vessels: Flow<List<OwnVessel>> = combine(dao.vessels(), dao.vesselUse()) { all, use ->
        val last = use.associate { it.id to it.at }
        all.sortedByDescending { last[it.id] ?: it.createdAt }
    }.distinctUntilChanged()

    suspend fun vessel(id: Long): OwnVessel? = dao.vessel(id)

    fun brewsIn(vessel: Long): Flow<List<BrewFull>> = dao.brewsIn(vessel)

    /** Новая (id = 0) или поправленная. Чаи, которые в ней заваривают, узнают о новом объёме и способе. */
    suspend fun saveVessel(vessel: OwnVessel): Long = db.withWriteTransaction {
        val old = dao.vessel(vessel.id)
        if (old == null) return@withWriteTransaction dao.putVessel(vessel.copy(id = 0, createdAt = now()))
        val new = vessel.copy(createdAt = old.createdAt, gone = old.gone)
        dao.putVessel(new)
        dao.allTeas().forEach { tea -> tea.afterEdit(old, new).let { if (it != tea) dao.updateTea(it) } }
        old.id
    }

    /** Картинка дорисовалась, когда экран посуды уже закрыт. [expected]: снимок, по которому рисовали. */
    suspend fun setVesselArt(id: Long, art: String, expected: String?): Boolean = db.withWriteTransaction {
        val vessel = dao.vessel(id)?.takeIf { it.shot == expected } ?: return@withWriteTransaction false
        dao.putVessel(vessel.copy(art = art))
        true
    }

    /** Убрать с полки. Чаи переходят на обычную посуду, дневник помнит, какая это была. */
    suspend fun deleteVessel(id: Long) = db.withWriteTransaction {
        val vessel = dao.vessel(id) ?: return@withWriteTransaction
        dao.putVessel(vessel.copy(gone = true))
        dao.allTeas().filter { it.ownVessel == id }.forEach { dao.updateTea(it.withoutOwn()) }
    }

    /** Заваривать этот чай в своей посуде. False: у чая нет времени для её способа. */
    suspend fun setOwnVessel(teaId: Long, id: Long): Boolean = db.withWriteTransaction {
        val tea = dao.tea(teaId)?.tea ?: return@withWriteTransaction false
        val own = dao.vessel(id)?.takeIf { !it.gone && tea.hasTime(it.gongfu) } ?: return@withWriteTransaction false
        dao.updateTea(tea.inOwn(own))
        true
    }

    /** Сколько воды наливали в такую посуду в последний раз: с этого начинает новый чай. */
    suspend fun usualVolumes(): Map<Vessel, Int> {
        val recent = dao.teas().first().map { it.tea }.sortedByDescending { it.lastBrewAt ?: it.createdAt }
        return Vessel.standard.mapNotNull { vessel -> recent.firstOrNull { it.vessel == vessel && it.ownVessel == null }?.let { vessel to it.volume } }.toMap()
    }

    /** Продавец с этого сайта, если отсюда уже покупали. */
    suspend fun shopAt(host: String): String? = dao.teas().first()
        .filter { full -> (full.tea.sources + full.packs.map { it.link }).any { hostOf(it) == host } }
        .mapNotNull { full -> full.packs.lastOrNull { it.shop.isNotBlank() } }
        .maxByOrNull { it.id }?.shop

    suspend fun setVessel(id: Long, vessel: Vessel) = change(id) { dao.updateTea(it.tea.inStandard(vessel)) }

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

    /** Сколько чаепитий видела жаба. */
    val toad: Flow<Int> = dao.setting(TOAD).map { it?.toIntOrNull() ?: 0 }

    /** Записать чаепитие: граммы уходят из остатка, жаба темнеет, начатое чаепитие больше не ждёт. Null: чая уже нет. */
    suspend fun recordBrew(brew: Brew): TeaFull? = db.withWriteTransaction {
        dao.deleteSetting(SESSION)
        val full = dao.tea(brew.teaId) ?: return@withWriteTransaction null
        var taken = 0.0
        if (brew.grams > 0 && full.packs.isNotEmpty()) {
            val after = consume(full.packs, brew.grams)
            taken = clean(full.left - after.sumOf { it.left })
            replacePacks(brew.teaId, after)
        }
        dao.insertBrew(brew.copy(taken = taken))
        dao.updateTea(full.tea.rated(0, brew.rating).copy(lastBrewAt = maxOf(brew.at, full.tea.lastBrewAt ?: 0)))
        addToToad(1)
        dao.tea(brew.teaId)
    }

    private suspend fun toadNow(): Int = dao.settingNow(TOAD)?.toIntOrNull() ?: 0

    private suspend fun addToToad(change: Int) = dao.putSetting(Setting(TOAD, maxOf(0, toadNow() + change).toString()))

    /** Что было до удаления записи: чтобы «Отменить» вернуло всё как было. */
    class DeletedBrew(
        val brew: Brew,
        /** Сколько граммов вернулось в остаток. */
        val returned: Double,
        val lastBrewAt: Long?,
        val packsBefore: List<Pack>,
        val packsAfter: List<Pack>,
        val toadStep: Int,
    )

    /** Удалить запись дневника: граммы возвращаются в остаток, оценка уходит из средней. Null: записи уже нет. */
    suspend fun deleteBrew(id: Long): DeletedBrew? = db.withWriteTransaction {
        val brew = dao.brew(id) ?: return@withWriteTransaction null
        dao.deleteBrew(id)
        val toadStep = minOf(1, toadNow())
        addToToad(-toadStep)
        val full = dao.tea(brew.teaId) ?: return@withWriteTransaction DeletedBrew(brew, 0.0, null, emptyList(), emptyList(), toadStep)
        var tea = full.tea.rated(brew.rating, 0)
        // Удалили самое свежее: «давно ли пили» считается по тем записям, что остались
        if ((tea.lastBrewAt ?: 0) <= brew.at) tea = tea.copy(lastBrewAt = dao.lastBrewAt(tea.id))
        dao.updateTea(tea)
        val last = full.packs.lastOrNull()
        val back = if (last == null) 0.0 else clean(brew.taken ?: brew.grams)
        var after = full.packs
        if (last != null && back > 0) {
            val left = clean(last.left + back)
            after = full.packs.dropLast(1) + last.copy(left = left, grams = maxOf(last.grams, left))
            replacePacks(brew.teaId, after)
        }
        DeletedBrew(brew, back, full.tea.lastBrewAt, full.packs, after, toadStep)
    }

    suspend fun restoreBrew(deleted: DeletedBrew) = db.withWriteTransaction {
        val brew = deleted.brew
        if (dao.brew(brew.id) != null) return@withWriteTransaction
        dao.insertBrew(brew)
        addToToad(deleted.toadStep)
        val full = dao.tea(brew.teaId) ?: return@withWriteTransaction
        dao.updateTea(full.tea.rated(0, brew.rating).copy(lastBrewAt = listOfNotNull(full.tea.lastBrewAt, deleted.lastBrewAt).maxOrNull()))
        if (deleted.returned > 0) {
            // Пачки с тех пор не трогали: ставим прежние. Трогали: просто снова списываем
            val untouched = full.packs.map { it.copy(id = 0) } == deleted.packsAfter.map { it.copy(id = 0) }
            replacePacks(brew.teaId, if (untouched) deleted.packsBefore else consume(full.packs, deleted.returned))
        }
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

    /** @return номер черновика. */
    suspend fun saveDraft(id: Long?, form: String): Long {
        val made = dao.putDraft(Draft(id = id ?: 0, savedAt = now(), form = form))
        return id ?: made
    }

    /** Поправить черновик, если он ещё есть. [change] отдаёт null: оставить как есть. */
    suspend fun changeDraft(id: Long, change: (String) -> String?): Boolean = db.withWriteTransaction {
        val draft = dao.draft(id) ?: return@withWriteTransaction false
        val next = change(draft.form) ?: return@withWriteTransaction false
        dao.putDraft(draft.copy(form = next))
        true
    }

    /** Картинка дорисовалась уже после того, как чай сохранили. Своё фото, поставленное за это время, не заменяем. */
    suspend fun setPhoto(teaId: Long, photo: String, expected: String?): Boolean = db.withWriteTransaction {
        val full = dao.tea(teaId) ?: return@withWriteTransaction false
        if (full.tea.photo != expected) return@withWriteTransaction false
        dao.updateTea(full.tea.copy(photo = photo))
        true
    }

    suspend fun deleteDraft(id: Long) = dao.deleteDraft(id)

    /** Снимки, оставшиеся от брошенных форм. */
    suspend fun cleanPhotos() {
        val inDrafts = dao.draftForms().flatMap(::draftPhotos)
        photos.clean((dao.photos() + inDrafts).toSet(), now())
    }

    /** Только для стенда: заменить всё содержимое примерами. */
    suspend fun replaceAll(teas: List<TeaFull>, brews: List<Pair<Int, Brew>>, toad: Int = brews.size) = db.withWriteTransaction {
        dao.putSetting(Setting(TOAD, toad.toString()))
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
        internal const val SORT = "sort"
        internal const val CURRENCY = "currency"
        internal const val SOUND = "timer_sound"
        internal const val SILENT = "timer_silent"
        internal const val PETS = "pets"
        internal const val HISTORY_KEEP = "history_keep"
        internal const val COPIED_AT = "copied_at"
        internal const val COPIED_BYTES = "copied_bytes"
        private const val SESSION = "session"
        private const val RING_ASKED = "ring_asked"
        internal const val TOURED = "toured"

        /** Сколько чаепитий видела жаба. Удаление всей истории этот счёт не меняет, удаление одной записи убавляет. */
        internal const val TOAD = "toad"
        const val DEFAULT_CURRENCY = "€"

        /** Эти настройки переезжают вместе с копией; остальное принадлежит этому телефону. */
        val COPIED_SETTINGS = setOf(SORT, CURRENCY, SOUND, SILENT, PETS, HISTORY_KEEP, TOAD)

        fun create(context: Context) = TeaRepository(ChaiDatabase.open(context), PhotoStore(context))
    }
}
