#!/usr/bin/env python3
"""Показывает, какие шрифты, размеры, отступы, скругления и цвета использованы,
что почти одинаково и что встретилось один раз. Сколько нужно, решает человек.

Запуск:  python3 zoo_check.py ПУТЬ [ПУТЬ ...] [--theme ФАЙЛ] [--limit имя=число]
Файлы:   html css scss js jsx ts tsx vue svelte astro svg kt
--theme  файл темы: значения из него считаются законными, а число или цвет
         прямо в любом другом файле становится замечанием.
--limit  сколько принято в дизайн-коде проекта; своих пределов у скрипта нет.
Код выхода: 0 нарушений принятого нет, 1 значения мимо темы или больше принятого,
2 нечего проверять. Почти одинаковые и редкие значения на код выхода не влияют.
"""
import argparse, os, re, sys
from collections import defaultdict
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from palette import to_hex

KINDS = ["шрифты", "размеры текста", "толщины", "высота строки", "разрядка", "отступы", "скругления", "цвета"]
EXT = {".html", ".css", ".scss", ".js", ".jsx", ".ts", ".tsx", ".vue", ".svelte", ".astro", ".svg", ".kt"}
SKIP = {"node_modules", "build", "dist", "target", ".git", ".gradle", "test", "androidTest"}
GENERIC = {"inherit", "initial", "unset", "sans-serif", "serif", "monospace", "system-ui"}

def px(num, unit):
    v = float(num) * (16 if unit in ("rem", "em") else 1)
    return ("%g" % v)

TW_TEXT = {"xs": 12, "sm": 14, "base": 16, "lg": 18, "xl": 20, "2xl": 24, "3xl": 30, "4xl": 36, "5xl": 48, "6xl": 60}
TW_ROUND = {"xs": 2, "sm": 4, "": 4, "md": 6, "lg": 8, "xl": 12, "2xl": 16, "3xl": 24, "4xl": 32}
TW_WEIGHT = {"thin": 100, "extralight": 200, "light": 300, "normal": 400, "medium": 500, "semibold": 600, "bold": 700, "extrabold": 800, "black": 900}

def tailwind(text):
    """Классы Tailwind со стандартной шкалой."""
    out = []
    for q in re.finditer(r"class(?:Name)?\s*=\s*\{?\s*([\"'`])(.*?)\1", text, flags=re.S):
        for w in re.finditer(r"\S+", q[2]):
            c, at = w[0].split(":")[-1].lstrip("-"), q.start(2) + w.start()
            arb = re.fullmatch(r"([a-z-]+)-\[(\d*\.?\d+)(px|rem)\]", c)
            pre, val = (arb[1], px(arb[2], arb[3])) if arb else (None, None)
            sp = r"(?:[pm][trblxyse]?|gap(?:-[xy])?|space-[xy])"
            if pre == "text": out.append(("размеры текста", val, at))
            elif pre and re.fullmatch(sp, pre): out.append(("отступы", val, at))
            elif pre and pre.startswith("rounded"): out.append(("скругления", val, at))
            elif (m := re.fullmatch(r"text-(\w+)", c)) and m[1] in TW_TEXT: out.append(("размеры текста", str(TW_TEXT[m[1]]), at))
            elif (m := re.fullmatch(r"font-(\w+)", c)) and m[1] in TW_WEIGHT: out.append(("толщины", str(TW_WEIGHT[m[1]]), at))
            elif (m := re.fullmatch(sp + r"-(\d+(?:\.5)?)", c)) and float(m[1]) > 0: out.append(("отступы", px(float(m[1]) * 4, ""), at))
            elif (m := re.fullmatch(r"rounded(?:-(?:[trbl]{1,2}|[se]{1,2}))?(?:-(\w+))?", c)):
                k = m[1] or ""
                if k == "full": out.append(("скругления", "круглое", at))
                elif k in TW_ROUND: out.append(("скругления", str(TW_ROUND[k]), at))
            elif (m := re.fullmatch(r"(?:bg|text|border|from|to|via|fill|stroke|ring)-([a-z]+-\d{2,3})(?:/\d+)?", c)): out.append(("цвета", m[1], at))
    return out

def scan(text, kt):
    """Возвращает (вид, значение, позиция)."""
    out = []
    if kt:
        text = re.sub(r"//[^\n]*|/\*.*?\*/", lambda m: re.sub(r"[^\n]", " ", m.group()), text, flags=re.S)
        for m in re.finditer(r"(?:fontSize\s*=\s*)(\d+(?:\.\d+)?)\.sp", text): out.append(("размеры текста", px(m[1], ""), m.start()))
        for m in re.finditer(r"lineHeight\s*=\s*(\d+(?:\.\d+)?)\.sp", text): out.append(("высота строки", px(m[1], "") + "sp", m.start()))
        for m in re.finditer(r"FontWeight\.(\w+)|FontWeight\((\d+)\)", text): out.append(("толщины", m[1] or m[2], m.start()))
        for m in re.finditer(r"fontFamily\s*=\s*([\w.]+)", text): out.append(("шрифты", m[1], m.start()))
        for m in re.finditer(r"(?:padding|spacedBy|PaddingValues|Spacer)\s*\(([^()]*(?:\([^()]*\)[^()]*)*)\)", text):
            for n in re.finditer(r"(\d+(?:\.\d+)?)\.dp", m[1]): out.append(("отступы", px(n[1], ""), m.start()))
        for m in re.finditer(r"RoundedCornerShape\(([^()]*)\)", text):
            for n in re.finditer(r"(\d+(?:\.\d+)?)\.dp", m[1]): out.append(("скругления", px(n[1], ""), m.start()))
        for m in re.finditer(r"Color\(\s*0x([0-9A-Fa-f]{8})", text): out.append(("цвета", "#" + m[1].upper()[2:], m.start()))
        return out
    text = re.sub(r"/\*.*?\*/|<!--.*?-->", lambda m: re.sub(r"[^\n]", " ", m.group()), text, flags=re.S)
    # свойства CSS и их запись в JS (fontSize: 14)
    out += tailwind(text)
    prop = re.compile(r"(?<![\w-])(-{0,2}[a-zA-Z][\w-]*)\s*:\s*('[^'\n]*'|\"[^\"\n]*\"|[^;{}\n]+)")
    pos = 0
    while (m := prop.search(text, pos)):
        pos = m.end()
        # объект JS: fontSize: 14, padding: 8  -  значение кончается на запятой
        js = re.match(r"\s*-?\d+(\.\d+)?\s*,", text[m.start(2):m.end()])
        if js: pos = m.start(2) + js.end()
        name = re.sub(r"([A-Z])", lambda k: "-" + k[1].lower(), m[1]).lower()
        val = (js[0] if js else m[2]).strip().rstrip(",").strip()
        if name.startswith("--"):  # переменные темы
            name = ("font-size" if re.search(r"font-?size|text-(xs|sm|md|base|lg|xl|size)", name) else
                    "border-radius" if "radius" in name or "rounded" in name else
                    "gap" if re.search(r"space|spacing|gap", name) else name)
        nums = re.findall(r"(?<![\w.#-])(\d*\.?\d+)(px|rem|em|dp|sp)\b", val)
        if not nums and re.match(r"^['\"]?\d+(\.\d+)?['\"]?,?$", val) and (m[1] != name or name in ("padding", "margin", "gap")):
            nums = [(re.sub(r"[^\d.]", "", val), "px")]
        if name == "font-family":
            f = val.strip("'\" ,").split(",")[0].strip("'\" ")
            if f and f.lower() not in GENERIC and "var(" not in f: out.append(("шрифты", f, m.start()))
        elif name == "font-size":
            out += [("размеры текста", px(*n), m.start()) for n in nums[:1]]
        elif name == "font" and nums:
            out.append(("размеры текста", px(*nums[0]), m.start()))
            h = re.search(r"\d(?:px|rem|em)\s*/\s*(\d*\.?\d+)(px|rem|em|%)?", val)
            if h: out.append(("высота строки", "%g%s" % (float(h[1]), h[2] or ""), m.start()))
            f = re.search(r"\d(?:px|rem|em)(?:/\S+)?\s+['\"]?([^,'\"]+)", val)
            if f and f[1].strip().lower() not in GENERIC and "var(" not in f[1]: out.append(("шрифты", f[1].strip(), m.start()))
            w = re.search(r"\b([1-9]00|bold)\b", val)
            if w: out.append(("толщины", {"bold": "700"}.get(w[1], w[1]), m.start()))
        elif name == "font-weight":
            w = re.match(r"['\"]?(\d{3}|bold|normal)", val)
            if w: out.append(("толщины", {"bold": "700", "normal": "400"}.get(w[1], w[1]), m.start()))
        elif name == "line-height":
            h = re.match(r"['\"]?(\d*\.?\d+)(px|rem|em|%)?", val)
            if h: out.append(("высота строки", "%g%s" % (float(h[1]), h[2] or ""), m.start()))
        elif name == "letter-spacing":
            s = re.match(r"['\"]?(-?\d*\.?\d+)(px|rem|em)?", val)
            if s and float(s[1]): out.append(("разрядка", "%g%s" % (float(s[1]), s[2] or ""), m.start()))
        elif re.match(r"(padding|margin)(-\w+)*$|(row-|column-)?gap$", name):
            out += [("отступы", px(*n), m.start()) for n in nums if float(n[0]) > 0]
        elif name.startswith("border") and name.endswith("radius"):
            for n in nums:
                v = px(*n)
                out.append(("скругления", "круглое" if float(v) >= 99 else v, m.start()))
            if "50%" in val: out.append(("скругления", "круглое", m.start()))
    for m in re.finditer(r"\b(font-size|font-weight|font-family|rx)=[\"']([^\"']+)[\"']", text):  # SVG
        v = m[2].split(",")[0].strip()
        if m[1] == "font-family":
            if v.lower() not in GENERIC and "var(" not in v: out.append(("шрифты", v, m.start()))
        elif re.fullmatch(r"\d*\.?\d+(px)?", v):
            out.append(({"font-size": "размеры текста", "font-weight": "толщины", "rx": "скругления"}[m[1]], px(v.replace("px", ""), ""), m.start()))
    for m in re.finditer(r"#([0-9a-fA-F]{8}|[0-9a-fA-F]{6}|[0-9a-fA-F]{3,4})\b(?!\s*\{)", text):
        if text[max(0, m.start() - 6):m.start()].lower().endswith(("href=\"", "href='", "url(")): continue
        h = m[1].upper()
        if len(h) < 6: h = "".join(c * 2 for c in h)
        out.append(("цвета", "#" + h[:6], m.start()))
    for m in re.finditer(r"rgba?\(\s*(\d+)[\s,]+(\d+)[\s,]+(\d+)", text):
        out.append(("цвета", "#%02X%02X%02X" % tuple(min(255, int(x)) for x in m.groups()), m.start()))
    for m in re.finditer(r"\b(?:hsla?|oklch|oklab|hwb|lch|lab)\((?!\s*from)[^()]*\)", text):
        h = to_hex(m[0])
        if h: out.append(("цвета", h[:7].upper(), m.start()))
    return out

def near(kind, x, y):
    if kind not in ("размеры текста", "отступы", "скругления"): return False
    try: x, y = float(x), float(y)
    except ValueError: return False
    return x >= 6 and y - x <= max(1, x * 0.1)

def close(x, y):
    if not (x[0] == y[0] == "#"): return False
    return max(abs(int(x[i:i + 2], 16) - int(y[i:i + 2], 16)) for i in (1, 3, 5)) <= 8

def files(paths):
    for p in paths:
        if os.path.isfile(p): yield p
        for d, dirs, names in os.walk(p):
            dirs[:] = [x for x in dirs if x not in SKIP]
            for n in sorted(names):
                if os.path.splitext(n)[1] in EXT: yield os.path.join(d, n)

def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("paths", nargs="+"); ap.add_argument("--theme"); ap.add_argument("--limit", action="append", default=[])
    a = ap.parse_args()
    lim = {}
    for x in a.limit:
        k, _, v = x.partition("=")
        if k not in KINDS or not v.isdigit(): ap.error("предел задаётся как имя=число, имена: " + ", ".join(KINDS))
        lim[k] = int(v)
    theme = os.path.realpath(a.theme) if a.theme else None
    if theme and not os.path.isfile(theme): ap.error("нет файла темы: " + a.theme)
    found = defaultdict(lambda: defaultdict(list)); loose = []; count = 0
    todo = list(dict.fromkeys(os.path.realpath(f) for f in files(a.paths)))
    if theme and theme not in todo: todo.append(theme)
    for f in todo:
        text = open(f, encoding="utf-8", errors="replace").read(); count += 1
        for kind, val, pos in scan(text, f.endswith(".kt")):
            where = "%s:%d" % (os.path.relpath(f), text.count("\n", 0, pos) + 1)
            found[kind][val].append(where)
            if theme and f != theme: loose.append("%s  %s %s" % (where, kind, val))
    if not count: print("Нет файлов для проверки."); return 2
    if not found: print("Файлов: %d, но значений оформления не найдено. Проверка ничего не доказывает." % count); return 2
    bad = False
    def key(v):
        try: return (0, float(v), "")
        except ValueError: return (1, 0, v)
    print("Файлов: %d" % count)
    ask = []
    for k in KINDS:
        vals = sorted(found[k], key=key); n = len(vals); over = k in lim and n > lim[k]; bad |= over
        print("%-15s %2d%s: %s" % (k, n, " (принято %d%s)" % (lim[k], ", БОЛЬШЕ" if over else "") if k in lim else "",
              ", ".join("%s x%d" % (v, len(found[k][v])) for v in vals) or "-"))
        for x, y in zip(vals, vals[1:]):
            if near(k, x, y): ask.append("почти одинаковые %s: %s и %s  (%s; %s)" % (k, x, y, found[k][x][0], found[k][y][0]))
        if k == "цвета":
            for i, x in enumerate(vals):
                for y in vals[i + 1:]:
                    if close(x, y): ask.append("почти одинаковые цвета: %s и %s  (%s; %s)" % (x, y, found[k][x][0], found[k][y][0]))
        total = sum(len(w) for w in found[k].values())
        if n > 2 and total >= 3 * n:  # на малых объёмах редкость ничего не значит
            ask += ["один раз %s: %s  (%s)" % (k, v, found[k][v][0]) for v in vals if len(found[k][v]) == 1]
    if ask:
        print("Спроси себя, нужна ли разница (пара из светлого и тёмного вида не в счёт): %d" % len(ask))
        for l in ask[:30]: print("         " + l)
        if len(ask) > 30: print("         и ещё %d" % (len(ask) - 30))
    if loose:
        bad = True
        print("Мимо темы: %d" % len(loose))
        for l in loose[:20]: print("         " + l)
        if len(loose) > 20: print("         и ещё %d" % (len(loose) - 20))
    return 1 if bad else 0

if __name__ == "__main__":
    sys.exit(main())
