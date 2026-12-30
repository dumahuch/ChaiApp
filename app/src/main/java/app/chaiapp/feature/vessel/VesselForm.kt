package app.chaiapp.feature.vessel

import app.chaiapp.core.data.OwnVessel
import app.chaiapp.core.data.VesselPick
import app.chaiapp.core.data.isCutout
import app.chaiapp.core.tea.VOLUME_RANGE
import app.chaiapp.core.tea.VesselKind
import org.json.JSONObject

/** Страница своей посуды: новая или правка. [token]: под этим номером рисунок находит ещё не сохранённую посуду. */
data class VesselForm(
    val token: Long,
    val id: Long? = null,
    val name: String = "",
    val kind: VesselKind,
    val gongfu: Boolean = kind.gongfu,
    val volume: Int = kind.volume,
    val shot: String? = null,
    val art: String? = null,
    val pick: VesselPick = VesselPick.Ready,
    val touched: Boolean = false,
    /** Рисунок, которого ещё нет в базе: он оплачен, и терять его жалко. */
    val freshArt: Boolean = false,
) {
    val isNew: Boolean get() = id == null

    /** Своя картинка уже без фона: рисовать нечего. */
    val cutout: Boolean get() = shot?.let(::isCutout) == true

    /** Новая берёт от вида и способ с объёмом, если объём ещё не меняли. */
    fun withKind(next: VesselKind): VesselForm = copy(
        kind = next,
        gongfu = if (isNew) next.gongfu else gongfu,
        volume = if (isNew && volume == kind.volume) next.volume else volume,
        touched = true,
    )

    fun withVolume(ml: Int): VesselForm = copy(volume = ml.coerceIn(VOLUME_RANGE), touched = true)

    /** Новый снимок: прежний рисунок был не с него. */
    fun withShot(photo: String, canDraw: Boolean): VesselForm =
        copy(shot = photo, art = null, freshArt = false, pick = if (canDraw && !isCutout(photo)) VesselPick.Art else VesselPick.Shot, touched = true)

    fun withoutShot(): VesselForm = copy(shot = null, art = null, freshArt = false, pick = VesselPick.Ready, touched = true)

    fun withArt(drawn: String): VesselForm = copy(art = drawn, freshArt = true, pick = VesselPick.Art, touched = true)

    /** Из чего выбирать картинку, когда снимок есть. */
    fun picks(canDraw: Boolean): List<VesselPick> = VesselPick.entries.filter { it != VesselPick.Art || (!cutout && (canDraw || art != null)) }

    /** [fallback]: имя, если его не вписали. [drawing]: рисунок ещё придёт. */
    fun toVessel(fallback: String, drawing: Boolean): OwnVessel = OwnVessel(
        id = id ?: 0, name = name.trim().ifEmpty { fallback }, kind = kind, gongfu = gongfu, volume = volume, shot = shot, art = art,
        pick = if (pick == VesselPick.Art && art == null && !drawing) VesselPick.Ready else pick,
    )

    fun toJson(): String = JSONObject().apply {
        put("token", token)
        id?.let { put("id", it) }
        put("name", name)
        put("kind", kind.name)
        put("gongfu", gongfu)
        put("volume", volume)
        shot?.let { put("shot", it) }
        art?.let { put("art", it) }
        put("pick", pick.name)
        put("touched", touched)
        put("freshArt", freshArt)
    }.toString()

    companion object {
        const val NAME_MAX = 30

        fun edit(vessel: OwnVessel, token: Long) = VesselForm(
            token, vessel.id, vessel.name, vessel.kind, vessel.gongfu, vessel.volume, vessel.shot, vessel.art, vessel.pick,
        )

        fun fromJson(text: String): VesselForm? = runCatching {
            val json = JSONObject(text)
            VesselForm(
                token = json.getLong("token"),
                id = if (json.has("id")) json.getLong("id") else null,
                name = json.getString("name"),
                kind = VesselKind.valueOf(json.getString("kind")),
                gongfu = json.getBoolean("gongfu"),
                volume = json.getInt("volume"),
                shot = json.optString("shot").ifEmpty { null },
                art = json.optString("art").ifEmpty { null },
                pick = VesselPick.valueOf(json.getString("pick")),
                touched = json.getBoolean("touched"),
                freshArt = json.getBoolean("freshArt"),
            )
        }.getOrNull()
    }
}
