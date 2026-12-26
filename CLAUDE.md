# ChaiApp

## Проект
Дневник чаёв, Android 12 и новее, для всех, на русском и английском. Владелец Дима, не программист.

## Стек
- Kotlin, Jetpack Compose, Navigation, Room 3, одна Activity, своего сервера нет
- Версии: `gradle/libs.versions.toml`; Gradle: `gradle/wrapper/gradle-wrapper.properties`
- Пакет `app.chaiapp`, код: `app/src/main/java/app/chaiapp` (`core/` общее, `feature/` по функциям)

## Особые правила проекта
- Состояние работы и решения: только `claude/dev-plan.md` в проекте на claude.ai
- Вид только из дизайн-кода; значения заданы в `core/theme` (сторожит `DesignRulesTest`)
- Тексты только в `res/values` (английский) и `res/values-ru`
- Пробная сборка это отдельное приложение `app.chaiapp.stand` со своими данными, настоящее `app.chaiapp`
- База меняется только вместе с переносом данных; описания версий в `app/schemas`, их не править
- Ключ подписи пробных сборок: `signing/debug.keystore`, не удалять и не класть в git
- Ключ ИИ: не в коде, git, журналах и резервной копии; платный запрос не повторяется

## Инструменты проекта
- Навык mamkin-razrabotcik

## Сборка и запуск
- `build.bat`: тесты, снимки, сборка, проверка кода; итог в `results/` (`summary.txt`, `build.log`)
- `release.bat`: выпуск `results/ChaiApp-<версия>.apk` ключом из `ChaiApp-keys/` (в папке проекта, не в git; пароль у Димы)
- `emulator.bat`: проверка на эмуляторе (сборка, только если код новее готовой); итог в `results/emulator/report.txt`

## Карта документов
- `docs/data.md`: база, рецепт и поправки, остаток, фотографии
- `docs/shelf.md`: полка, карточка чая, форма, стенд
- `docs/theme.md`: тема, общие части, шрифты
- `docs/timer.md`: чаепитие: таймер, звонок в фоне, оценка, запись
- `docs/secure-ai.md`: ИИ: ключ, запросы, деньги, экраны
- `docs/settings.md`: настройки, копия и восстановление
- `docs/tour.md`: объяснение приложения
- `docs/bench.md`: стенд и тесты
