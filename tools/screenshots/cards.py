"""Tessere di negozi inventati per gli screenshot del Play Store (nessun marchio reale).

Uso: python cards.py <cartella di uscita> <adesso, epoch in secondi>
Scrive cards-it.json e cards-en.json (formato di files/cards.json) e foto-it.png e foto-en.png, le
"foto" con tre tessere per "Più tessere da una foto". Serve Pillow.
"""
import json
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

out, now = sys.argv[1], int(sys.argv[2]) * 1000
hour = 3_600_000
day = 24 * hour
today = now // day

# Posto inventato in cui si trova l'emulatore (take.sh usa le stesse coordinate).
HERE = {"lat": 41.9, "lon": 12.5, "n": 5, "day": today - 1}


def iso(epoch_day):
    import datetime
    return (datetime.date(1970, 1, 1) + datetime.timedelta(days=epoch_day)).isoformat()


def cards(t):
    rows = [
        # nome it, nome en, numero, formato, colore, preferita, usata, volte, altro
        ("Panetteria Rossi", "Rossi Bakery", "8012345004515", "EAN_13", "#C2410C", True, 2 * hour, 40,
         {"labels": [t("Spesa", "Groceries")], "places": [HERE]}),
        ("Caffè Centrale", "Central Café", "CC-2026-004512", "QR_CODE", "#7C3AED", True, day, 25, {}),
        ("Libreria del Corso", "Corner Bookshop", "8007654321088", "EAN_13", "#1D4ED8", False, 3 * day, 8,
         {"labels": [t("Tempo libero", "Leisure")]}),
        ("Palestra Fit", "Fit Gym", "PF00451278", "CODE_128", "#15803D", False, 4 * day, 12,
         {"labels": [t("Tempo libero", "Leisure")], "expiry": iso(today + 12)}),
        ("Ferramenta Bianchi", "Bianchi Hardware", "8024680135793", "EAN_13", "#B91C1C", False, 6 * day, 5, {}),
        ("Erboristeria Verde", "Green Herbs", "EV7788123", "CODE_128", "#0F766E", False, 9 * day, 6,
         {"labels": [t("Spesa", "Groceries")], "places": [HERE]}),
        ("Cinema Aurora", "Aurora Cinema", "8031415926533", "EAN_13", "#BE185D", False, 12 * day, 3,
         {"labels": [t("Tempo libero", "Leisure")]}),
        ("Ottica Luce", "Luce Opticians", "OL-55102", "CODE_128", "#A16207", False, 20 * day, 2, {}),
    ]
    result = []
    for i, (it, en, number, fmt, color, fav, ago, uses, extra) in enumerate(rows, 1):
        result.append({
            "id": f"00000000-0000-4000-8000-{i:012d}", "name": t(it, en), "number": number, "format": fmt,
            "color": color, "favorite": fav, "lastUsed": now - ago, "useCount": uses,
            "createdAt": now - 30 * day, "updatedAt": now - 30 * day, **extra,
        })
    return result


def check_digit(first12):
    return str(-sum(int(d) * (3 if i % 2 else 1) for i, d in enumerate(first12)) % 10)


def ean13(number):
    """Moduli (0/1) di un EAN-13."""
    assert check_digit(number[:12]) == number[12], number
    a = ["0001101", "0011001", "0010011", "0111101", "0100011", "0110001", "0101111", "0111011", "0110111", "0001011"]
    parity = ["LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG", "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL"]
    flip = lambda s: "".join("10"[int(b)] for b in s)
    left = "".join(a[int(d)] if p == "L" else flip(a[int(d)])[::-1]
                   for d, p in zip(number[1:7], parity[int(number[0])]))
    return "101" + left + "01010" + "".join(flip(a[int(d)]) for d in number[7:]) + "101"


def font(size):
    for name in ("arialbd.ttf", "DejaVuSans-Bold.ttf"):
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            pass
    return ImageFont.load_default(size)


def photo(names):
    """Tre tessere sul tavolo, viste dall'alto."""
    w, h, scale = 760, 480, 5
    img = Image.new("RGB", (1500, 2000), "#D8C3A5")
    draw = ImageDraw.Draw(img)
    for y in range(0, 2000, 250):
        draw.rectangle((0, y, 1500, y + 246), fill="#DCC8AB" if y // 250 % 2 else "#D3BD9D")
    for i, (name, number, color) in enumerate(names):
        card = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        d = ImageDraw.Draw(card)
        d.rounded_rectangle((0, 0, w - 1, h - 1), 36, fill=color)
        d.text((40, 36), name, font=font(58), fill="white")
        d.rounded_rectangle((60, 170, w - 60, h - 40), 14, fill="white")
        left = (w - 95 * scale) // 2
        for m, bit in enumerate(ean13(number)):
            if bit == "1":
                d.rectangle((left + m * scale, 195, left + (m + 1) * scale - 1, 365), fill="black")
        d.text((w // 2, 402), number, font=font(40), fill="black", anchor="mm")
        x, y = (250, 480, 300)[i], 130 + i * 600
        shadow = Image.new("RGBA", img.size, (0, 0, 0, 0))
        ImageDraw.Draw(shadow).rounded_rectangle((x + 8, y + 14, x + w + 8, y + h + 14), 36, fill=(0, 0, 0, 90))
        img.paste(Image.new("RGB", img.size), mask=shadow.filter(ImageFilter.GaussianBlur(14)).getchannel("A"))
        img.paste(card, (x, y), card)
    return img


for lang, t in (("it", lambda it, en: it), ("en", lambda it, en: en)):
    with open(f"{out}/cards-{lang}.json", "w", encoding="utf-8") as f:
        json.dump({"version": 1, "cards": cards(t), "deleted": []}, f, ensure_ascii=False, indent=1)
    photo([(t("Gelateria Polo", "Polo Ice Cream"), "8055001122334"[:12] + check_digit("805500112233"), "#0369A1"),
           (t("Fioraio Iris", "Iris Florist"), "8055001144558"[:12] + check_digit("805500114455"), "#9D174D"),
           (t("Bottega Luna", "Luna Store"), "8055001166770"[:12] + check_digit("805500116677"), "#4D7C0F"),
           ]).save(f"{out}/foto-{lang}.png")
