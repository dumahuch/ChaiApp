# Фото чаёв: принятая серия (22.12.2026)

Заменяет промпт v5 (ai-photo-prompt.md) как действующий вариант.

## Готовые кадры
Архив chaiapp-9.zip (у Димы, в проект картинки не загружены): 9 PNG, 2304×1728, 4:3.
white, longjing, oolong-green, oolong-roasted, red, sheng, shu, herbal, gaba.

- Сделаны в Nano Banana 3, после этого все сдвинуты скриптом на 110 px вниз (сверху туман, снизу убран пустой камень).
- shu: фон справа сверху (окно и стена) заменён туманом из кадра красного чая.
- sheng: взят исходный вариант с белыми почками. Правки в модели и перекраску скриптом Дима отклонил, больше не переделывать без его просьбы.

## В дизайн-коде (22.12.2026)
Дима прислал архив заново, внутри 9 исходных JPEG 2304×1728 без сдвига. Для карточек Claude обрезал их 16:10 от верхнего края до 960×600 и у шу закрыл окно туманом из кадра красного чая. Лежат в `components/TeaCard` дизайн-кода. Оригиналы есть у Димы в `D:\Загрузки\chaiapp-9.zip`.

## Обрезка в приложении
- Исходные JPEG: 16:10 от верхнего края. Сдвинутые PNG: 16:10 по центру. Все объекты целиком.
- Квадрат по центру: чуть режет левые рассыпные листики; если квадрат нужен, сдвинуть обрезку влево в коде.

## Что выяснилось про модель
Правки уже готового кадра (сдвинуть объекты, убрать почки) она почти не выполняет: расположение и детали остаются на месте.

---

# Промпты для Nano Banana 3

## Настройки
- Пропорции: **4:3**
- Разрешение: **2K**
- Thinking: medium (если модель путает форму чая, high)

## Порядок
1. Сделать эталон из вашего нового кадра (шаг 1).
2. Для каждого чая открыть **новый чат**, приложить эталон и вставить один промпт из шага 2. Не вести все чаи одной цепочкой: качество и стиль уплывают.
3. Проверить: нет окна и стен, низ пустой, чай узнаётся.

## Шаг 1. Эталон
Приложить ваш новый кадр и вставить:

```
Edit this photograph. Replace the window frame, the wall and everything behind the table with one continuous, very soft pale grey-white mist with faint outlines of distant hills, filling the whole width of the background. Move the whole arrangement (dish, loose leaves, cup and teapot) slightly up and make it a little larger, so that the lowest object ends about two thirds of the way down the frame and the bottom third is bare pale stone fading softly into haze. Keep the camera angle, the soft overcast light, the stone surface, the tea, the dish, the cup, the teapot and the sharp focus on the leaves and cup exactly as they are. Aspect ratio 4:3.
```

Этот же кадр идёт в приложение как **обжаренный улун**.

## Шаг 2. Остальные чаи

### Шу пуэр
```
Image 1 is the master shot of a photo series. Copy from it exactly: camera height and angle, lens, framing, the pale stone surface, the misty background, the soft overcast light, the sharpness and the film-like texture. Do not copy its tea, dish or teapot.

New subject in the same place: a round pressed shu pu-erh cake, dark chocolate-brown with tiny golden tips, lying flat directly on the stone, with one broken-off wedge showing the compressed layers and a few dark crumbs close beside it. Behind it on the right, the white cup in the same spot and in sharp focus, filled with clear deep red-brown tea, and a small reddish clay teapot slightly soft. The haze has a very faint warm umber tint. The bottom third stays bare stone. A real photograph, no text, no logos. Aspect ratio 4:3.
```

### Шэн пуэр
```
Image 1 is the master shot of a photo series. Copy from it exactly: camera height and angle, lens, framing, the pale stone surface, the misty background, the soft overcast light, the sharpness and the film-like texture. Do not copy its tea, dish or teapot.

New subject in the same place: a round pressed sheng pu-erh cake, olive-green and golden-brown with whole leaves and a few pale silvery buds, lying flat directly on the stone, with one broken-off wedge showing the loosely pressed leaves and a few leaves close beside it. Behind it on the right, the white cup in the same spot and in sharp focus, filled with clear pale golden-green tea, and a white porcelain gaiwan slightly soft. The haze has a very faint olive tint. The bottom third stays bare stone. A real photograph, no text, no logos. Aspect ratio 4:3.
```

### Красный чай
```
Image 1 is the master shot of a photo series. Copy from it exactly: camera height and angle, lens, framing, the pale stone surface, the misty background, the soft overcast light, the sharpness and the film-like texture. Do not copy its tea, dish or teapot.

New subject in the same place: a natural loose mound of long, thin, tightly twisted dark brown leaves with many bright golden tips, in a shallow white porcelain dish, a few leaves on the stone to its left at the same depth. Behind on the right, the white cup in the same spot and in sharp focus, filled with clear bright copper-red tea, and a small white porcelain teapot slightly soft. The haze has a very faint warm terracotta tint. The bottom third stays bare stone. A real photograph, no text, no logos. Aspect ratio 4:3.
```

### Улун зелёный (Тегуаньинь)
```
Image 1 is the master shot of a photo series. Copy from it exactly: camera height and angle, lens, framing, the pale stone surface, the misty background, the soft overcast light, the sharpness and the film-like texture. Do not copy its tea, dish or teapot.

New subject in the same place: a natural mound of tightly rolled dark jade-green oolong balls, each the size of a small bean, in a shallow white porcelain dish, a few balls on the stone to its left at the same depth. Behind on the right, the white cup in the same spot and in sharp focus, filled with clear pale golden-green tea, and a white porcelain gaiwan slightly soft. The haze has a very faint jade tint. The bottom third stays bare stone. A real photograph, no text, no logos. Aspect ratio 4:3.
```

### Зелёный чай (Лунцзин)
```
Image 1 is the master shot of a photo series. Copy from it exactly: camera height and angle, lens, framing, the pale stone surface, the misty background, the soft overcast light, the sharpness and the film-like texture. Do not copy its tea, dish or teapot.

New subject in the same place: a natural loose mound of flat, smooth, pointed, sword-shaped yellow-green Longjing leaves, in a shallow white porcelain dish, a few leaves lying flat on the stone to its left at the same depth. Behind on the right, a small clear glass cup in the same spot as the master's cup and in sharp focus, filled with clear pale yellow-green tea, and a small glass pitcher slightly soft. The haze has a very faint sage green tint. The bottom third stays bare stone. A real photograph, no text, no logos. Aspect ratio 4:3.
```

### Белый чай
```
Image 1 is the master shot of a photo series. Copy from it exactly: camera height and angle, lens, framing, the pale stone surface, the misty background, the soft overcast light, the sharpness and the film-like texture. Do not copy its tea, dish or teapot.

New subject in the same place: a light, airy mound of silvery downy buds mixed with soft pale-green leaves, in a shallow white porcelain dish, a few buds on the stone to its left at the same depth. Behind on the right, the white cup in the same spot and in sharp focus, filled with clear pale straw-coloured tea, and a white porcelain gaiwan slightly soft. The haze stays silver-grey with a hint of sand. The bottom third stays bare stone. A real photograph, no text, no logos. Aspect ratio 4:3.
```

### Габа-улун
```
Image 1 is the master shot of a photo series. Copy from it exactly: camera height and angle, lens, framing, the pale stone surface, the misty background, the soft overcast light, the sharpness and the film-like texture. Do not copy its tea, dish or teapot.

New subject in the same place: a natural mound of tightly rolled dark brown oolong balls with a faint purple-red tint, in a shallow grey-lilac ceramic dish, a few balls on the stone to its left at the same depth. Behind on the right, the white cup in the same spot and in sharp focus, filled with clear amber tea with a rosy hint, and a white porcelain gaiwan slightly soft. The haze has a very faint dusty mauve tint. The bottom third stays bare stone. A real photograph, no text, no logos. Aspect ratio 4:3.
```

### Травяной сбор
```
Image 1 is the master shot of a photo series. Copy from it exactly: camera height and angle, lens, framing, the pale stone surface, the misty background, the soft overcast light, the sharpness and the film-like texture. Do not copy its tea, dish or teapot.

New subject in the same place: a natural mound of a mixed dried herbal blend where each plant is recognisable: chamomile flower heads, orange calendula petals, crumpled mint and lemon balm leaves, pale linden blossoms with bracts, thin dried stems. It sits in a shallow white porcelain dish, a few pieces on the stone to its left at the same depth. Behind on the right, a small clear glass cup in the same spot as the master's cup and in sharp focus, filled with clear golden herbal infusion, and a small glass teapot slightly soft. The haze has a very faint meadow green tint. The bottom third stays bare stone. A real photograph, no text, no logos. Aspect ratio 4:3.
```
