#!/usr/bin/env python3
"""Снимки страницы на разной ширине, в светлом и тёмном виде, одним листом.

Запуск:  python3 shots.py АДРЕС_ИЛИ_ФАЙЛ [--out ПАПКА] [--widths 320,360,768,1280] [--full]
Итог:    sheet.png   все снимки рядом; blur.png  серый и размытый снимок для
         проверки иерархии; в тексте: прокрутка вбок, мелкие места нажатия, ошибки страницы.
Нужны playwright и Pillow (pip install playwright pillow) и установленный Chrome или Chromium.
Код выхода: 0 сдвига вбок и ошибок нет, 1 есть, 2 снимок не получился.
"""
import argparse, glob, os, shutil, sys

SMALL = """() => [...document.querySelectorAll('a,button,input,select,textarea,[role=button]')].filter(e => {
 const r = e.getBoundingClientRect(); const inText = e.tagName == 'A' && getComputedStyle(e).display == 'inline';
 return r.width && !inText && e.type != 'hidden' && (r.width < 24 || r.height < 24) }).map(e => (e.innerText || e.name || e.tagName).trim().slice(0, 30))"""
WIDE = """() => [...document.querySelectorAll('body *')].filter(e => e.getBoundingClientRect().right > document.documentElement.clientWidth + 1)
 .slice(0, 3).map(e => e.tagName.toLowerCase() + (e.className && e.className.baseVal === undefined ? '.' + String(e.className).split(' ')[0] : '') + ' «' + (e.innerText || '').trim().slice(0, 25) + '»')"""

def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("page"); ap.add_argument("--out", default="shots"); ap.add_argument("--widths", default="320,360,768,1280"); ap.add_argument("--full", action="store_true")
    a = ap.parse_args()
    try:
        from playwright.sync_api import sync_playwright
        from PIL import Image, ImageFilter
    except ImportError as e: print("Не хватает: %s. Поставь: pip install playwright pillow" % e.name); return 2
    url = a.page if "://" in a.page else "file://" + os.path.abspath(a.page)
    if url.startswith("file://") and not os.path.exists(url[7:]): print("Нет файла: " + a.page); return 2
    os.makedirs(a.out, exist_ok=True)
    exe = next((p for p in map(shutil.which, ("google-chrome", "chromium", "chromium-browser", "chrome")) if p), None)
    bad, pics = False, []
    with sync_playwright() as p:
        try: b = p.chromium.launch(executable_path=exe, args=["--no-sandbox"])
        except Exception as e: print("Браузер не запустился: " + str(e).splitlines()[0]); return 2
        for w in map(int, a.widths.split(",")):
            for s in ("light", "dark"):
                g = b.new_page(viewport={"width": w, "height": 800}, color_scheme=s); errs = []
                g.on("pageerror", lambda e: errs.append(str(e).splitlines()[0])); g.on("console", lambda m: errs.append(m.text) if m.type == "error" else None)
                try: g.goto(url, wait_until="load", timeout=20000); g.wait_for_timeout(300)
                except Exception as e: print("Страница не открылась: " + str(e).splitlines()[0]); return 2
                f = os.path.join(a.out, "%d-%s.png" % (w, s)); g.screenshot(path=f, full_page=a.full); pics.append(f)
                if s == "light":
                    side = g.evaluate("document.documentElement.scrollWidth - document.documentElement.clientWidth"); small = g.evaluate(SMALL)
                    print("%4d px: %s%s" % (w, "СДВИГ ВБОК на %d px: %s" % (side, "; ".join(g.evaluate(WIDE))) if side > 0 else "вбок не едет", "; меньше 24 px: " + ", ".join(small) if small else ""))
                    bad |= side > 0
                    for e in dict.fromkeys(errs): print("         ошибка страницы: " + e[:200]); bad = True
                g.close()
        b.close()
    im = [Image.open(f).convert("RGB") for f in pics]; gap = 16
    sheet = Image.new("RGB", (sum(i.width + gap for i in im) + gap, max(i.height for i in im) + 2 * gap), "#808080"); x = gap
    for i in im: sheet.paste(i, (x, gap)); x += i.width + gap
    if sheet.width > 2400: sheet = sheet.resize((2400, round(sheet.height * 2400 / sheet.width)))
    sheet.save(os.path.join(a.out, "sheet.png"))
    last = im[-2]; last.convert("L").filter(ImageFilter.GaussianBlur(max(5, last.width / 150))).save(os.path.join(a.out, "blur.png"))
    print("Снимки: %s. Открой sheet.png и blur.png: скрипт красоту не оценивает." % a.out)
    return 1 if bad else 0

if __name__ == "__main__":
    sys.exit(main())
