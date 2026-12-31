# Промпт для главной картинки чая (ChatGPT / Gemini)

Версия 8 (светлая, «туман»). От версии 4 сохранено всё про упаковку и сам чай; заварка в кадре это чашка с настоем и гайвань, закрытая крышкой (чай уже готов). Изменены свет, поверхность, цвет и композиция: картинка светлая, спокойная, с низким контрастом, единой цветовой гаммой под тип чая и светлым низом, который плавно уходит в светлую карточку приложения. Прикрепить фото упаковки (обязательно) и, по желанию, фото самого чая. Подставить {TEA NAME}, {TEA TYPE}, {COLOUR FAMILY} (из таблицы ниже).

```
Create a natural, photorealistic still-life photograph for a tea-collection app, using the attached photo(s).

PHOTO 1 = the tea package (it may be crumpled, dirty or badly lit).
PHOTO 2 (optional) = the tea itself, in whatever form it comes: loose leaves, a pressed cake, a brick, rolled balls, a tea bag.

PACKAGE
Restore the package as it would look brand new, but photographed for real in this scene: same shape, colours, artwork, logos and text, character by character, nothing translated or invented. Remove creases, dents, stains, tears, tape and glare. Then integrate it physically into the scene so it does not look pasted in: the same light direction and colour temperature as the rest of the image, soft contact shadow under it, a natural reflection and tiny surface imperfections (slight paper texture, a faint soft edge), correct perspective and scale relative to the cup and table, the same depth of field and grain as everything else. It must look like a real object that was photographed together with the rest, not a clean cut-out and not a render.

THE TEA
{TEA NAME}, {TEA TYPE}. Show the tea in the form it really has:
- If photo 2 is attached, reproduce exactly that form, size, colour and texture, and show the same kind of tea in the image.
- If not, use the real form of this tea type: a pressed pu-erh cake or brick with a broken-off piece and crumbs; rolled dark-green balls for tieguanyin; long dark curled leaves for black tea; flat green leaves for longjing; white needles or flat cakes for white tea.
Put it near the package on a small ceramic dish or a light tea tray, with a few loose pieces on the table. Natural variation, fine detail, matte texture, no identical copies, no plastic look.

BREWED TEA
A small porcelain cup with tea of the correct colour for this type: it is the only place in the image where tea liquid shows. Beside it, a porcelain gaiwan, fully closed: the tea inside has just finished steeping and is ready. Its lid is one whole, unbroken round dome with a knob on top, sitting flat and centred inside the rim, level all the way round. No gap, no opening, no notch or cut-out in the lid, nothing of the inside visible, no leaves in or on the gaiwan. A faint, barely visible wisp of steam rises from the edge of the lid.

LIGHT AND MOOD
Quiet, calm and airy, like early morning in a mist. Soft diffused daylight from a window on the left, overcast sky, no direct sun, no hard shadows. High-key but not washed out: lifted shadows, the darkest tone in the whole image is a soft mid-dark, never pure black. Low contrast, gentle tonal transitions. The surface is a clean, light, matte material (pale stone, linen or light ash wood), not dark wood. The background is a very soft blur of pale haze, as if seen through a foggy window. No dark corners, no vignette.

COLOUR
One harmonious colour family for the whole image: {COLOUR FAMILY}. The tea, cup and package keep their true colours with good richness, not pastel and not washed out. The surface, background and shadows are tinted gently toward the same family. Never use a contrasting or complementary colour cast, no teal-and-orange look, no neon.

COMPOSITION
Landscape 4:3. Package on the left, tea and cup on the right, all inside the upper two thirds of the frame and placed so that a crop to a square or to a wide 16:10 band still keeps them. The lower third is an empty, calm, light surface that slowly fades into soft haze at the bottom edge, with no objects in it, because the image blends into a light UI card there. Camera slightly above the table (about 15 degrees), 85 mm lens, the same framing for every tea so the whole collection looks like one series.

STYLE
Believable photo, shallow depth of field, a hint of film grain. Avoid the over-polished "AI advertising" look: no glow, no bloom, no excessive saturation, no perfect symmetry, no dramatic rim light.

DO NOT add: hands, people, extra text, watermarks, invented logos, a second package.

Output: one image, 4:3, high resolution.
```

## Цветовая гамма по типу ({COLOUR FAMILY})
- Шу пуэр: warm umber and soft clay brown
- Шэн пуэр: olive and pale gold
- Красный: warm terracotta and soft brick
- Обжаренный улун: amber and soft caramel brown
- Улун: pale jade and soft teal-green
- Зелёный: soft sage and moss green
- Белый: silver-grey, pale sand, a hint of green
- Габа: dusty mauve and soft grey-violet
- Травяной: pale meadow green with warm straw tones

## Что изменилось по сравнению с v4
1. Свет: утренний рассеянный, без вечерней драмы.
2. Поверхность: светлая матовая вместо тёмного дерева.
3. Контраст: низкий, без чёрного, тени приподняты.
4. Цвет: одна родственная гамма под тип чая, без комплементарных оттенков.
5. Композиция: предметы в верхних двух третях, светлый пустой низ для перехода в карточку, одинаковая камера для всех чаёв.

## Картинка без упаковки
Выбрано «Только чай»: фото упаковки в запрос не идёт, раздела PACKAGE нет, чай слева, чашка справа, в запретах «any package, box, bag, tin, wrapper or label». Есть фото чая, рисуется по нему; нет, по обычному виду типа, а вместо строк про фото стоит «No photo is attached».

## Как это работает в приложении
Цвет карточки приложение берёт из готовой картинки (доминирующий тон), а не из таблицы по типам. Тогда карточка и фото совпадают, даже если ИИ немного отошёл от гаммы.

Что сравнивать при пробе: не остался ли тёмным низ кадра, нет ли чёрных теней, совпадает ли общий оттенок с типом чая, вписана ли упаковка (тень, свет, перспектива).

## Рисунок своей посуды
Отдельный промпт, текст только в коде: `vesselInstruction` в `core/ai/Prompts.kt`. В запросе снимок посуды и готовый рисунок того же вида как образец манеры (акварель, тонкий контур). Квадрат 1:1, PNG, `background: transparent`. Пустые поля приложение обрезает само. Придёт картинка с фоном: она встанет в рамке, как фото. На настоящем Gemini не проверено.

Предыдущая тёмная версия сохранена в `ai-photo-prompt-v4-dark.md`.
