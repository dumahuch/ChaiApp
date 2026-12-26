package app.chaiapp.feature.stand

import app.chaiapp.core.ai.AiResult
import app.chaiapp.core.ai.CARD_PROMPT_VERSION
import app.chaiapp.core.ai.CardRequest
import app.chaiapp.core.ai.TeaAnswer
import app.chaiapp.core.data.TeaRepository
import app.chaiapp.core.tea.TeaType
import app.chaiapp.feature.ai.AiDesk

/**
 * Контрольный набор: десять чаёв по три раза через настоящий сервис. Показывает, держит ли промпт
 * тип, границы и одинаковость чисел. Только в пробной сборке; деньги тратит настоящие (около 0,8 $).
 */
class ControlRun(private val desk: AiDesk, private val key: String, private val repository: TeaRepository) {
    private class Sample(val name: String, val type: TeaType)

    private val samples = listOf(
        Sample("Дянь Хун", TeaType.Red), Sample("Лун Цзин", TeaType.Green), Sample("Бай Му Дань", TeaType.White), Sample("Те Гуань Инь", TeaType.Oolong),
        Sample("Да Хун Пао", TeaType.Roasted), Sample("Габа Алишань", TeaType.Gaba), Sample("Шу пуэр Мэнхай 7572", TeaType.Shu),
        Sample("Шен пуэр Лао Бань Чжан", TeaType.Sheng), Sample("Иван-чай", TeaType.Herbal), Sample("Хо Шань Хуан Я", TeaType.Other),
    )

    /** @return отчёт словами, чтобы переслать. */
    suspend fun run(onStep: (Int, Int) -> Unit): String {
        val report = StringBuilder("ChaiApp, контрольный набор, промпт $CARD_PROMPT_VERSION, ${desk.service.id}\n")
        var cost = 0L
        var step = 0
        for (sample in samples) {
            report.append("\n${sample.name} (${sample.type})\n")
            val answers = ArrayList<TeaAnswer>()
            repeat(TIMES) {
                onStep(++step, samples.size * TIMES)
                val request = CardRequest(sample.name, null, "", null, null, "Russian")
                val guess = desk.service.guess(request)
                repository.chargeAi(guess)
                when (val result = desk.service.card(key, request)) {
                    is AiResult.Ok -> {
                        repository.chargeAi(result.cost - guess)
                        cost += result.cost
                        answers += result.value
                        report.append("  ${result.value.brief()}\n")
                    }
                    is AiResult.Failed -> {
                        result.cost?.let { repository.chargeAi(it - guess) }
                        report.append("  ОШИБКА ${result.reason}: ${result.detail}\n")
                    }
                }
            }
            if (answers.any { it.type != sample.type }) report.append("  ТИП НЕ ТОТ\n")
            if (answers.any { it.gongfu.isEmpty() && it.western.isEmpty() }) report.append("  НЕТ ПРОЛИВОВ\n")
            if (answers.map { listOf(it.gongfu, it.western, it.waterMin, it.waterMax) }.distinct().size > 1) report.append("  ЧИСЛА РАЗНЫЕ\n")
        }
        return report.append("\nПотрачено: %.3f $".format(cost / 1_000_000.0)).toString()
    }

    private fun TeaAnswer.brief() =
        "$type; $waterMin-$waterMax °C; промывок $rinses ($rinseSec/$restSec с); гунфу $gongfu, $gongfuRatio г; евро $western, $westernRatio г; $region; $processing; $taste; $vessel; $season $year; $from${if (low) "; не узнал" else ""}"

    private companion object {
        const val TIMES = 3
    }
}
