# Промпт для главной картинки чая: версия 4 (тёмная, архив)

Принятая версия для тёмной темы. Оставлена как запасная: если светлая версия (v5, файл `ai-photo-prompt.md`) не понравится, вернуться к этой.

Версия 4. Упаковка исправляется (мятая становится новой), но вписывается в сцену как настоящий предмет. Сам чай берётся с вашего фото: листья, блин, брикет, шарики. Прикрепить фото упаковки (обязательно) и, по желанию, фото самого чая. Подставить {TEA NAME}, {TEA TYPE}.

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
Put it near the package on a wooden tea tray or a small ceramic dish, with a few loose pieces on the table. Natural variation, fine detail, matte texture, no identical copies, no plastic look.

BREWED TEA
A small porcelain cup with tea of the correct colour for this type, a gaiwan or teapot beside it, a light wisp of steam.

STYLE
Believable photo, soft daylight from a window on the left, warm muted colours, shallow depth of field, a hint of film grain, 50–85 mm lens. Avoid the over-polished "AI advertising" look: no glow, no excessive contrast, no perfect symmetry, no dramatic rim light.

COMPOSITION
Landscape 4:3. Package on the left, tea and cup on the right. Keep the lower 30% a plain dark wooden table and the upper area calm and soft, because UI cards overlap there. Dark warm blurred background.

DO NOT add: hands, people, extra text, watermarks, invented logos, a second package.

Output: one image, 4:3, high resolution.
```
