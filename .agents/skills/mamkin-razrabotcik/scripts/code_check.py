#!/usr/bin/env python3
"""Опись кода: длинные файлы и функции, список элементов и окон, имена под вопросом.

Запуск:  python3 code_check.py ПАПКА [--design docs/DESIGN.md] [--all]
Файлы:   kt js jsx ts tsx vue svelte astro cs rs py
--design  показать элементы, которых нет в дизайн-коде проекта.
Поиск идёт по тексту, а не разбором языка: это вопросы к тебе, а не приговор.
Код выхода: 0 описано, 2 кода не найдено. Сборку по нему не останавливай.
"""
import argparse, os, re, sys
from collections import Counter, defaultdict

EXT = {".kt", ".js", ".jsx", ".ts", ".tsx", ".vue", ".svelte", ".astro", ".cs", ".rs", ".py"}
SKIP = {"node_modules", "build", "dist", "target", ".git", ".gradle", "bin", "obj", "venv", ".venv", "__pycache__", ".next"}
KINDS = ["Screen", "Page", "Dialog", "Sheet", "Window", "Card", "Row", "Item", "Button", "Field", "Input", "Chip", "Bar", "Header", "Title", "Panel", "List", "Grid", "Chart", "Icon", "Menu", "Tab", "Tabs", "Badge", "Banner", "Message", "State", "Layout", "Theme", "Preview", "Switch", "Slider", "Picker", "Image", "Text", "Section", "Form", "Table", "Widget", "App"]
VAGUE = re.compile(r"(Manager|Helper|Helpers|Utils?|Handler|Processor|Stuff|Misc|Common|New|Old|Final|Temp|V?\d+)$")
FANCY = re.compile(r"(Magic|Awesome|Super|Ultra|Glow|Dream|Hero|Fancy|Aura|Misty|Cosmic|Smart|Modern|Beautiful)")
SAME = {"Window": "Dialog", "Modal": "Dialog", "Popup": "Dialog", "Page": "Screen", "View": "Screen", "Item": "Row", "Tile": "Card", "Box": "Card", "Panel": "Card", "Btn": "Button", "Input": "Field", "TextBox": "Field", "Header": "Title"}

def files(root):
    for d, dirs, names in os.walk(root):
        dirs[:] = sorted(x for x in dirs if x not in SKIP)
        for n in sorted(names):
            if os.path.splitext(n)[1] in EXT and not re.search(r"\.(min|d|config)\.", n): yield os.path.join(d, n)

def elements(path, t):
    """Имена элементов интерфейса: (имя, позиция)."""
    e = os.path.splitext(path)[1]
    if e == ".kt":
        for m in re.finditer(r"@Composable(?:\([^)]*\))?((?:\s*@\w+(?:\([^)]*\))?)*)\s*(?:\w+\s+)*?fun\s+(?:<[^>]+>\s*)?(?:\w+\.)?([A-Z]\w*)", t):
            if "@Preview" not in m[1] and "@Preview" not in t[max(0, m.start() - 120):m.start()].split("}")[-1]: yield m[2], m.start()
    elif e in (".jsx", ".tsx"):
        for m in re.finditer(r"(?:function\s+|(?:const|let)\s+|class\s+)([A-Z][a-z]\w*)\s*(?:[:=(<]|extends)", t): yield m[1], m.start()
    elif e in (".vue", ".svelte", ".astro"): yield os.path.splitext(os.path.basename(path))[0], 0
    elif e == ".cs":
        for m in re.finditer(r"class\s+(\w+)\s*:\s*(?:\w+\.)*(?:Window|Page|UserControl|Form|ContentDialog)\b", t): yield m[1], m.start()

def long_functions(t, ext, limit):
    if ext in (".py", ".vue", ".svelte", ".astro"): return
    for m in re.finditer(r"(?m)^[ \t]*(?:[\w@<>\[\],.? ]+\s)?(?:fun|function|fn)\s+(?:<[^>]+>\s*)?([\w.]+)[^;{=]*\{|^[ \t]*(?:export\s+)?const\s+(\w+)\s*=\s*(?:async\s*)?\([^)]*\)[^={;]*=>\s*\{", t):
        depth, i = 1, m.end()
        while i < len(t) and depth: depth += (t[i] == "{") - (t[i] == "}"); i += 1
        n = t.count("\n", m.start(), i) + 1
        if n > limit: yield m[1] or m[2], n, t.count("\n", 0, m.start()) + 1

def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("root"); ap.add_argument("--design"); ap.add_argument("--all", action="store_true")
    a = ap.parse_args()
    texts = {f: open(f, encoding="utf-8", errors="replace").read() for f in files(a.root)}
    if not texts: print("Кода не найдено. Проверка ничего не доказывает."); return 2
    rel = lambda f: os.path.relpath(f, a.root)
    sizes = sorted(((t.count("\n") + 1, f) for f, t in texts.items()), reverse=True)
    print("Файлов: %d, строк: %d" % (len(texts), sum(n for n, _ in sizes)))
    big = [(n, f) for n, f in sizes if n > 300]
    for n, f in big: print("  %s %4d строк  %s" % ("ДЕЛИТЬ?    " if n > 500 else "присмотрись", n, rel(f)))
    lf = [(n, name, rel(f), line) for f, t in texts.items() for name, n, line in long_functions(t, os.path.splitext(f)[1], 60)]
    if lf: print("Длинные функции (больше 60 строк):")
    for n, name, f, line in sorted(lf, reverse=True)[:15]: print("  %4d  %s  %s:%d" % (n, name, f, line))

    words = Counter(w for t in texts.values() for w in re.findall(r"\b[A-Z]\w+\b", t))
    el = {}
    for f, t in texts.items():
        for name, pos in elements(f, t): el.setdefault(name, "%s:%d" % (rel(f), t.count("\n", 0, pos) + 1))
    if not el: print("Элементов интерфейса не найдено."); return 0
    groups = defaultdict(list)
    for name in el:
        k = next((k for k in sorted(KINDS, key=len, reverse=True) if name.endswith(k)), None)
        groups[k or "вид не назван"].append(name)
    print("Элементы и окна: %d" % len(el))
    for k, v in sorted(groups.items(), key=lambda x: -len(x[1])): print("  %-14s %2d: %s" % (k, len(v), ", ".join("%s x%d" % (n, max(0, words[n] - 1)) for n in sorted(v))))
    ask = []
    for name, at in sorted(el.items()):
        if VAGUE.search(name): ask.append("имя не говорит, что делает: %s  (%s)" % (name, at))
        if FANCY.search(name): ask.append("образное имя: %s  (%s)" % (name, at))
        file_only = os.path.splitext(at.rsplit(":", 1)[0])[1] in (".vue", ".svelte", ".astro")
        if words[name] - (0 if file_only else 1) <= 0 and not re.search(r"(App|Activity|Screen|Page|Theme|Window|index|Layout)$", name): ask.append("не используется: %s  (%s)" % (name, at))
    norm = defaultdict(list)
    for name in el:
        key = name
        for x, y in SAME.items():
            if name.endswith(x) and name != x: key = name[:-len(x)] + y; break
        norm[re.sub(r"(New|Old|Custom|My|App|Base|Simple|Default|\d+)", "", key) or name].append(name)
    for v in norm.values():
        if len(v) > 1: ask.append("похоже на одно и то же: " + ", ".join(sorted(v)))
    if a.design:
        d = open(a.design, encoding="utf-8", errors="replace").read()
        miss = [n for n in sorted(el) if not re.search(r"\b%s\b" % n, d)]
        if miss: ask.append("нет в дизайн-коде: " + ", ".join(miss))
    if ask: print("Спроси себя: %d" % len(ask))
    for l in ask if a.all else ask[:30]: print("  " + l)
    if len(ask) > 30 and not a.all: print("  и ещё %d, ключ --all" % (len(ask) - 30))
    return 0

if __name__ == "__main__":
    sys.exit(main())
