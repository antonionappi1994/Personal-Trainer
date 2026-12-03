#!/usr/bin/env python3
"""Genera le immagini per Google Play a partire dagli screenshot dell'app.

Uso (dalla cartella lampo-android):
    ./gradlew testDebugUnitTest -Pstore --tests 'app.lampo.store.*'
    python3 store/tools/make_store_assets.py
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[2]
RAW = ROOT / "app/build/store/raw"
OUT = ROOT / "store"
FONTS = ROOT / "app/src/main/res/font"

INK = (18, 19, 27)
INK2 = (31, 33, 46)
VOLT = (255, 210, 63)
PAPER = (245, 239, 227)
VERMILION = (228, 87, 46)

DISPLAY = str(FONTS / "lampo_display_bold.ttf")
BODY = str(FONTS / "lampo_body_regular.ttf")
SERIF = str(FONTS / "reader_literata.ttf")

BOLT = [(57.5, 28), (40, 56.5), (52.5, 56.5), (46.5, 80), (68.5, 49), (56.5, 49), (63.5, 28)]


def font(path, size):
    return ImageFont.truetype(path, size)


def bolt(draw, cx, cy, size, color=VOLT):
    """Disegna il fulmine del logo centrato in (cx, cy); size = altezza in px."""
    s = size / 52.0  # il fulmine occupa y 28..80 nel viewport 108
    pts = [((x - 54) * s + cx, (y - 54) * s + cy) for x, y in BOLT]
    draw.polygon(pts, fill=color)


def icon_512():
    img = Image.new("RGB", (512, 512), INK)
    d = ImageDraw.Draw(img)
    s = 512 / 72.0
    off = -18 * s
    guide = tuple(int(PAPER[i] * 0.55 + INK[i] * 0.45) for i in range(3))
    for y in (40.5, 64.5):
        d.rectangle([27 * s + off, y * s + off, 81 * s + off, (y + 3) * s + off], fill=guide)
    d.polygon([(x * s + off, y * s + off) for x, y in BOLT], fill=VOLT)
    img.save(OUT / "icon-512.png")


def rsvp_word(draw, word, pivot, anchor_x, baseline_y, size, color, pivot_color):
    f = font(SERIF, size)
    before, center = word[:pivot], word[pivot]
    wb = draw.textlength(before, font=f)
    wc = draw.textlength(center, font=f)
    x = anchor_x - wc / 2 - wb
    draw.text((x, baseline_y), before, font=f, fill=color, anchor="ls")
    draw.text((x + wb, baseline_y), center, font=f, fill=pivot_color, anchor="ls")
    draw.text((x + wb + wc, baseline_y), word[pivot + 1:], font=f, fill=color, anchor="ls")


def feature_graphic(lang):
    W, H = 1024, 500
    img = Image.new("RGB", (W, H), INK)
    glow = Image.new("RGB", (W, H), INK)
    gd = ImageDraw.Draw(glow)
    gd.ellipse([520, 40, 1000, 460], fill=(80, 66, 20))
    glow = glow.filter(ImageFilter.GaussianBlur(90))
    img = Image.blend(img, glow, 0.9)
    d = ImageDraw.Draw(img)

    # Marchio e frase
    bolt(d, 92, 120, 70)
    d.text((140, 145), "lampo", font=font(DISPLAY, 86), fill=PAPER, anchor="ls")
    title = "Leggi più veloce,\nuna parola alla volta." if lang == "it" else "Read faster,\none word at a time."
    d.multiline_text((64, 205), title, font=font(DISPLAY, 46), fill=PAPER, spacing=8)
    sub = "EPUB · PDF · MOBI · DOCX · articoli web" if lang == "it" else "EPUB · PDF · MOBI · DOCX · web articles"
    d.text((66, 375), sub, font=font(BODY, 24), fill=(190, 186, 176))

    # Parola in lettura con le guide
    ax, by = 745, 295
    guide = (70, 72, 90)
    d.line([(560, 165), (990, 165)], fill=guide, width=3)
    d.line([(560, 335), (990, 335)], fill=guide, width=3)
    d.line([(ax, 165), (ax, 187)], fill=VOLT, width=6)
    d.line([(ax, 313), (ax, 335)], fill=VOLT, width=6)
    word = "velocità" if lang == "it" else "faster"
    rsvp_word(d, word, 2 if lang == "it" else 1, ax, by - 10, 92, PAPER, VOLT)
    img.save(OUT / lang / "feature-graphic.png")


CAPTIONS = {
    "it": [
        ("02-reader-flash", "Una parola alla volta", "Gli occhi stanno fermi: leggi più veloce e più concentrato."),
        ("03b-shelf", "Tutti i tuoi libri", "EPUB, PDF, MOBI, AZW3, FB2, DOCX e articoli web."),
        ("05-reader-paused", "Il contesto a colpo d'occhio", "In pausa vedi la frase e ti sposti con un tocco."),
        ("04-page-mode", "Pagina o lampo, scegli tu", "Passa alla lettura normale e riprendi dallo stesso punto."),
        ("07-progress", "Misura i progressi", "Serie di giorni, minuti, parole al minuto e test di comprensione."),
        ("06-reader-settings", "Leggibile per tutti", "Temi, caratteri iperleggibili e OpenDyslexic."),
        ("08-pro", "Un acquisto, per sempre", "Nessun abbonamento, nessuna pubblicità, nessun tracciamento."),
    ],
    "en": [
        ("02-reader-flash", "One word at a time", "Your eyes stay still: read faster and stay focused."),
        ("03b-shelf", "All your books", "EPUB, PDF, MOBI, AZW3, FB2, DOCX and web articles."),
        ("05-reader-paused", "Context at a glance", "Pause to see the sentence and jump with a tap."),
        ("04-page-mode", "Page or flash, your call", "Switch to normal reading and pick up at the same word."),
        ("07-progress", "Track your progress", "Streaks, minutes, words per minute and comprehension tests."),
        ("06-reader-settings", "Readable for everyone", "Themes, hyperlegible fonts and OpenDyslexic."),
        ("08-pro", "Buy once, keep forever", "No subscription, no ads, no tracking."),
    ],
}


def rounded(im, radius):
    mask = Image.new("L", im.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, im.size[0] - 1, im.size[1] - 1], radius, fill=255)
    out = Image.new("RGBA", im.size)
    out.paste(im, (0, 0), mask)
    return out


def wrap(draw, text, f, width):
    words, lines, cur = text.split(), [], ""
    for w in words:
        t = (cur + " " + w).strip()
        if draw.textlength(t, font=f) <= width:
            cur = t
        else:
            lines.append(cur)
            cur = w
    lines.append(cur)
    return lines


def screenshots(lang):
    W, H = 1080, 1920
    out = OUT / lang / "screenshots"
    out.mkdir(parents=True, exist_ok=True)
    for i, (name, title, sub) in enumerate(CAPTIONS[lang], 1):
        dark = i % 2 == 1
        bg, fg = (INK, PAPER) if dark else (PAPER, INK)
        img = Image.new("RGB", (W, H), bg)
        d = ImageDraw.Draw(img)
        bolt(d, 92, 118, 46, VOLT if dark else VERMILION)
        tf = font(DISPLAY, 82)
        y = 170
        for line in wrap(d, title, tf, W - 160):
            d.text((80, y), line, font=tf, fill=fg)
            y += 92
        sf = font(BODY, 38)
        for line in wrap(d, sub, sf, W - 160):
            d.text((80, y + 10), line, font=sf, fill=fg if not dark else (200, 196, 186))
            y += 50
        top = y + 50
        shot = Image.open(RAW / lang / f"{name}.png").convert("RGB")
        avail_h = H - top + 140  # lo screenshot esce dal bordo inferiore, come un telefono
        scale = min((W - 160) / shot.width, avail_h / shot.height)
        sw, sh = int(shot.width * scale), int(shot.height * scale)
        shot = rounded(shot.resize((sw, sh), Image.LANCZOS), 44)
        x = (W - sw) // 2
        shadow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        ImageDraw.Draw(shadow).rounded_rectangle([x, top + 18, x + sw, top + 18 + sh], 44, fill=(0, 0, 0, 110 if dark else 60))
        shadow = shadow.filter(ImageFilter.GaussianBlur(24))
        img = Image.alpha_composite(img.convert("RGBA"), shadow)
        frame = Image.new("RGBA", (sw + 16, sh + 16), (0, 0, 0, 0))
        ImageDraw.Draw(frame).rounded_rectangle([0, 0, sw + 15, sh + 15], 52, fill=(40, 42, 56, 255) if not dark else (60, 62, 78, 255))
        img.alpha_composite(frame, (x - 8, top - 8))
        img.alpha_composite(shot, (x, top))
        img.convert("RGB").save(out / f"{i:02d}-{name}.png")


def video_cards(lang):
    """Cartelli di apertura e chiusura del video (1080x1920)."""
    tmp = ROOT / "app/build/store/video"
    for kind in ("intro", "outro"):
        img = Image.new("RGB", (1080, 1920), INK)
        glow = Image.new("RGB", (1080, 1920), INK)
        ImageDraw.Draw(glow).ellipse([140, 560, 940, 1360], fill=(80, 66, 20))
        img = Image.blend(img, glow.filter(ImageFilter.GaussianBlur(160)), 0.9)
        d = ImageDraw.Draw(img)
        if kind == "intro":
            bolt(d, 540, 760, 220)
            d.text((540, 1010), "lampo", font=font(DISPLAY, 150), fill=PAPER, anchor="ms")
            t = "Leggi più veloce,\nuna parola alla volta." if lang == "it" else "Read faster,\none word at a time."
            d.multiline_text((540, 1110), t, font=font(DISPLAY, 64), fill=PAPER, anchor="ma", align="center", spacing=14)
        else:
            bolt(d, 540, 640, 160)
            d.text((540, 840), "lampo", font=font(DISPLAY, 130), fill=PAPER, anchor="ms")
            lines = ["EPUB · PDF · MOBI · AZW3", "FB2 · DOCX · TXT · web"]
            for i, l in enumerate(lines):
                d.text((540, 960 + i * 64), l, font=font(BODY, 46), fill=(200, 196, 186), anchor="ma")
            t = "Disponibile su Google Play" if lang == "it" else "Get it on Google Play"
            d.rounded_rectangle([190, 1170, 890, 1290], 60, fill=VOLT)
            d.text((540, 1230), t, font=font(DISPLAY, 50), fill=INK, anchor="mm")
        img.save(tmp / f"{kind}-{lang}.png")


if __name__ == "__main__":
    for lang in ("it", "en"):
        (OUT / lang).mkdir(parents=True, exist_ok=True)
        feature_graphic(lang)
        screenshots(lang)
        if (ROOT / "app/build/store/video").exists():
            video_cards(lang)
    icon_512()
    print("ok")
