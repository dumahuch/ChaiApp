#!/usr/bin/env python3
"""Ряд оттенков и проверка контраста темы.

Построить ряд:   python3 palette.py scale --hue 45 --chroma 0.13 [--dark]
                 нейтральный ряд: --chroma 0.01
Проверить тему:  python3 palette.py check ТЕМА.css [--pair текст/фон] [--pair рамка/фон=3] [--all]
                 понимает переменные CSS (светлый и тёмный вид), Color(0x...) и
                 lightColorScheme/darkColorScheme в Kotlin.
Узнать цвет:     python3 palette.py show "#B4532A" "oklch(0.6 0.1 200)"

Пары находятся по именам: on-X на X; text, ink, foreground, heading на bg, surface,
card, background; focus, outline, border-control на них же (3:1). Остальные пары
назови сам ключом --pair: скрипт не знает, что на чём лежит на экране.
Код выхода: 0 всё прошло, 1 есть нарушения, 2 проверять нечего.
"""
import argparse, math, re, sys

# ---------- цвет ----------
def lin(c): return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
def gam(c): return 12.92 * c if c <= 0.0031308 else 1.055 * c ** (1 / 2.4) - 0.055

def oklab_to_lin(L, a, b):
    l, m, s = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3, (L - 0.1055613458 * a - 0.0638541728 * b) ** 3, (L - 0.0894841775 * a - 1.2914855480 * b) ** 3
    return (4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s)

def lin_to_oklab(r, g, b):
    c = lambda x: math.copysign(abs(x) ** (1 / 3), x)
    l = c(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
    m = c(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
    s = c(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
    return (0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s)

def oklch(L, C, H):
    """OKLCH -> (r, g, b) 0..1; насыщенность снижается, пока цвет не поместится в sRGB."""
    def rgb(c): return oklab_to_lin(L, c * math.cos(math.radians(H)), c * math.sin(math.radians(H)))
    ok = lambda v: all(-0.0005 <= x <= 1.0005 for x in v)
    if not ok(rgb(C)):
        lo, hi = 0.0, C
        for _ in range(24):
            mid = (lo + hi) / 2
            lo, hi = (mid, hi) if ok(rgb(mid)) else (lo, mid)
        C = lo
    return tuple(gam(min(1, max(0, x))) for x in rgb(C)), C

def to_oklch(rgb):
    L, a, b = lin_to_oklab(*map(lin, rgb[:3]))
    return L, math.hypot(a, b), math.degrees(math.atan2(b, a)) % 360

def hexs(rgb): return "#%02X%02X%02X" % tuple(round(x * 255) for x in rgb[:3])

def parse(s):
    """Строка CSS -> (r, g, b, a) 0..1 или None."""
    s = s.strip().lower()
    if s in ("white", "black"): return (1.0,) * 4 if s == "white" else (0.0, 0.0, 0.0, 1.0)
    m = re.fullmatch(r"#([0-9a-f]{3,8})", s)
    if m:
        h = m[1]
        if len(h) in (3, 4): h = "".join(c * 2 for c in h)
        if len(h) not in (6, 8): return None
        v = [int(h[i:i + 2], 16) / 255 for i in range(0, len(h), 2)]
        return tuple(v + [1.0]) if len(v) == 3 else tuple(v)
    m = re.fullmatch(r"(rgba?|hsla?|oklch|oklab)\(([^()]*)\)", s)
    if not m: return None
    p = [x for x in re.split(r"[\s,/]+", m[2].strip()) if x]
    def n(x, base=1.0):
        if x == "none": return 0.0
        if x.endswith("%"): return float(x[:-1]) / 100 * base
        return float(re.sub(r"(deg|turn|rad)$", "", x))
    try:
        a = n(p[3]) if len(p) > 3 else 1.0
        if m[1].startswith("rgb"): return tuple(n(x, 255) / 255 for x in p[:3]) + (a,)
        if m[1].startswith("hsl"):
            import colorsys
            return colorsys.hls_to_rgb((n(p[0]) % 360) / 360, n(p[2]) if "%" in p[2] else n(p[2]) / 100, n(p[1]) if "%" in p[1] else n(p[1]) / 100) + (a,)
        if m[1] == "oklch": return oklch(n(p[0]), n(p[1], 0.4), n(p[2]))[0] + (a,)
        L, A, B = n(p[0]), n(p[1], 0.4), n(p[2], 0.4)
        return oklch(L, math.hypot(A, B), math.degrees(math.atan2(B, A)))[0] + (a,)
    except (ValueError, IndexError): return None

def to_hex(s):
    c = parse(s)
    return hexs(c) if c else None

def lum(c): r, g, b = map(lin, c[:3]); return 0.2126 * r + 0.7152 * g + 0.0722 * b
def over(f, b): return tuple(f[i] * f[3] + b[i] * (1 - f[3]) for i in range(3)) + (1.0,)
def contrast(f, b):
    if f[3] < 1: f = over(f, b)
    x, y = sorted((lum(f), lum(b)), reverse=True)
    return (x + 0.05) / (y + 0.05)

DEUTAN = ((0.367322, 0.860646, -0.227968), (0.280085, 0.672501, 0.047413), (-0.011820, 0.042940, 0.968881))
def seen(c):
    """Как цвет видит человек, который не различает красный и зелёный (Machado, 2009)."""
    v = list(map(lin, c[:3]))
    return lin_to_oklab(*[min(1, max(0, sum(k * x for k, x in zip(r, v)))) for r in DEUTAN])

# ---------- темы ----------
def css_themes(t):
    t = re.sub(r"/\*.*?\*/", "", t, flags=re.S)
    themes, stack, buf = {"светлая": {}}, [], ""
    def put(decl):
        m = re.fullmatch(r"\s*--([\w-]+)\s*:\s*(.+?)\s*", decl, flags=re.S)
        if not m: return
        ctx = " ".join(stack).lower()
        ctx = re.sub(r":not\([^)]*\)", "", ctx)
        th = "тёмная" if "dark" in ctx else "светлая"
        d = re.fullmatch(r"light-dark\((.+)\)", m[2], flags=re.S)
        if d:
            depth = 0
            for i, ch in enumerate(d[1]):
                depth += (ch == "(") - (ch == ")")
                if ch == "," and not depth:
                    themes["светлая"][m[1]] = d[1][:i].strip(); themes.setdefault("тёмная", {})[m[1]] = d[1][i + 1:].strip(); return
        themes.setdefault(th, {})[m[1]] = m[2]
    for ch in t:
        if ch == "{": stack.append(buf.strip()); buf = ""
        elif ch in ";}":
            put(buf); buf = ""
            if ch == "}" and stack: stack.pop()
        else: buf += ch
    if "тёмная" in themes: themes["тёмная"] = {**themes["светлая"], **themes["тёмная"]}
    return themes

def kt_themes(t):
    t = re.sub(r"//[^\n]*|/\*.*?\*/", "", t, flags=re.S)
    col = lambda h: "#" + h[2:] + h[:2]
    vals = {m[1]: col(m[2]) for m in re.finditer(r"val\s+(\w+)\s*(?::\s*Color\s*)?=\s*Color\(\s*0x([0-9A-Fa-f]{8})", t)}
    out = {}
    for m in re.finditer(r"\b(light|dark)ColorScheme\(", t):
        depth, i = 1, m.end()
        while i < len(t) and depth: depth += (t[i] == "(") - (t[i] == ")"); i += 1
        d = {}
        for k, v in re.findall(r"(\w+)\s*=\s*(Color\(\s*0x[0-9A-Fa-f]{8}|\w+)", t[m.end():i]):
            h = re.search(r"0x([0-9A-Fa-f]{8})", v)
            d[k] = col(h[1]) if h else vals.get(v, v)
        out["светлая" if m[1] == "light" else "тёмная"] = d
    return out or ({"значения": vals} if vals else {})

def resolve(d):
    def get(v, n=0):
        m = re.fullmatch(r"var\(\s*--([\w-]+)\s*(?:,\s*(.+))?\)", v.strip(), flags=re.S)
        if m and n < 9: return get(d.get(m[1], m[2] or ""), n + 1)
        return parse(v)
    kebab = lambda k: re.sub(r"^(color|clr|md-sys-color)-", "", re.sub(r"(?<=[a-z0-9])([A-Z])", r"-\1", k).lower())
    return {kebab(k): c for k, v in d.items() if (c := get(v))}

BACK = re.compile(r"^(bg|background|surface|card|canvas|paper|page)(-|$)")
TEXT = re.compile(r"(^|-)(text|ink|foreground|fg|heading)(-|$)")
LINE = re.compile(r"(^|-)(focus|ring|outline|border-control|control-border|input-border)$")

def pairs(c):
    out = {}
    backs = [k for k in c if BACK.match(k) and not TEXT.search(k)]
    for k in c:
        if re.search(r"disabled|placeholder-off|decor", k): continue
        m = re.search(r"(?:^|-)on-(.+)$", k)
        if m:
            base = m[1][:-8] if m[1].endswith("-variant") and m[1] not in c else m[1]
            if base in c: out[(k, base)] = 4.5
        elif TEXT.search(k) and not BACK.match(k):
            for b in backs: out[(k, b)] = 4.5
        elif LINE.search(k):
            for b in backs: out[(k, b)] = 3.0
    return out

def check(a):
    t = open(a.file, encoding="utf-8", errors="replace").read()
    themes = kt_themes(t) if a.file.endswith(".kt") else css_themes(t)
    extra = {}
    for p in a.pair:
        m = re.fullmatch(r"([\w-]+)/([\w-]+)(?:=([\d.]+))?", p)
        if not m: sys.exit("пара задаётся как текст/фон или рамка/фон=3: " + p)
        extra[(m[1], m[2])] = float(m[3] or 4.5)
    bad = n = 0
    for name, d in themes.items():
        c = resolve(d)
        if not c: continue
        print("Тема: %s, цветов: %d" % (name, len(c)))
        todo = {**pairs(c), **extra}
        for (f, b), need in sorted(todo.items()):
            if f not in c or b not in c:
                print("  НЕТ ЦВЕТА  %s/%s" % (f, b)); bad += 1; continue
            n += 1; k = contrast(c[f], c[b]); fail = k < need; bad += fail
            if fail or a.all or (f, b) in extra:
                print("  %s %5.2f:1 (надо %g)  %s на %s  %s на %s" % ("ПЛОХО" if fail else "ок   ", math.floor(k * 100) / 100, need, f, b, hexs(c[f]), hexs(c[b])))
        st = [k for k in c if re.fullmatch(r"(danger|error|warning|warn|success|ok|info|accent|primary)", k)]
        for i, x in enumerate(st):
            for y in st[i + 1:]:
                if math.dist(seen(c[x]), seen(c[y])) < 0.1:
                    print("  СПРОСИ СЕБЯ: %s и %s сливаются у тех, кто не различает красный и зелёный; нужны слово или значок" % (x, y))
        unused = [k for k in c if not any(k in p for p in todo)]
        if unused: print("  Без пары (проверь сам, что на чём лежит): " + ", ".join(unused))
    if not n: print("Пар для проверки не найдено. Это ничего не доказывает: назови их ключом --pair."); return 2
    print("Пар проверено: %d, нарушений: %d" % (n, bad))
    return 1 if bad else 0

STEPS = {False: [0.99, 0.972, 0.95, 0.92, 0.885, 0.845, 0.78, 0.64, 0.56, 0.51, 0.45, 0.27],
         True: [0.165, 0.19, 0.225, 0.26, 0.295, 0.34, 0.42, 0.56, 0.72, 0.77, 0.80, 0.94]}
SHARE = [0.08, 0.14, 0.25, 0.38, 0.5, 0.6, 0.72, 0.88, 1, 1, 0.85, 0.4]
WORK = ["фон", "мягкая панель", "подложка", "наведение", "нажатие", "разделитель", "рамка", "рамка поля", "заливка", "заливка, наведение", "цветной текст", "основной текст"]

def scale(a):
    first = None
    print("%-3s %-28s %-8s %-9s %s" % ("№", "oklch", "sRGB", "к фону", "работа"))
    for i, (L, k, w) in enumerate(zip(STEPS[a.dark], SHARE, WORK), 1):
        want = a.chroma if a.chroma <= 0.03 else a.chroma * k
        rgb, C = oklch(L, want, a.hue); c = rgb + (1.0,); first = first or c
        cut = "  насыщенность срезана до границы экрана" if C < want - 0.002 else ""
        print("%-3d %-28s %-8s %5.2f:1   %s%s" % (i, "oklch(%.3f %.3f %g)" % (L, C, a.hue), hexs(c), contrast(c, first), w, cut))
        if i == 9:
            wb = contrast((1.0,) * 4, c), contrast(parse("#111111"), c)
            print("    текст на заливке: белый %.2f:1, почти чёрный %.2f:1" % wb)
    print("Это черновик: подправь ступени под продукт и проверь командой check.")
    return 0

def show(a):
    for s in a.colors:
        c = parse(s)
        if not c: print("%s: не понял" % s); continue
        print("%s  %s  oklch(%.3f %.3f %.0f)  с белым %.2f:1, с чёрным %.2f:1" % ((s, hexs(c)) + to_oklch(c) + (contrast((1.0,) * 4, c), contrast((0.0, 0.0, 0.0, 1.0), c))))
    return 0

def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sp = ap.add_subparsers(dest="cmd", required=True)
    p = sp.add_parser("scale"); p.add_argument("--hue", type=float, required=True); p.add_argument("--chroma", type=float, required=True); p.add_argument("--dark", action="store_true"); p.set_defaults(f=scale)
    p = sp.add_parser("check"); p.add_argument("file"); p.add_argument("--pair", action="append", default=[]); p.add_argument("--all", action="store_true"); p.set_defaults(f=check)
    p = sp.add_parser("show"); p.add_argument("colors", nargs="+"); p.set_defaults(f=show)
    a = ap.parse_args()
    return a.f(a)

if __name__ == "__main__":
    sys.exit(main())
