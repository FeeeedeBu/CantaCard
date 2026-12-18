# Misura l'icona che l'app scarica per ogni negozio del catalogo (eseguito da GitHub Actions).
# Rifà le scelte di image.SiteIconFetcher / SiteIconParser: campo "icon" del catalogo, poi dominio
# e "www." (il secondo solo se il primo non dà la pagina), manifest PWA → apple-touch-icon →
# link rel="icon" → /favicon.ico, SVG scartati, al massimo 8 tentativi, prima icona con il lato
# corto >= 32 px, altrimenti la più grande tra le piccole (12–31 px). Un SVG va bene solo se è
# l'"icon" del catalogo (l'app lo disegna a 256 px con SvgRenderer; qui non si controlla che il
# disegno riesca: va guardato a mano prima di metterlo nel catalogo).
# Per i negozi con l'icona piccola o senza icona elenca anche altre immagini del sito che
# potrebbero andare nel campo "icon" del catalogo (og:image, msapplication-TileImage, <img> con
# "logo"), e segnala i siti che reindirizzano a un altro dominio (com'era Sisa → Sigma).
# Calcola anche il colore che l'app dà alla tessera con l'icona scelta (copia di image.IconColors) e
# segnala i colori del catalogo diversi dal logo.
# Uso: python icons.py ../../catalog/stores.json report.md [stato.json [stato-precedente.json]]
# Con stato.json scrive lo stato confrontabile (misura, origine, impronta e colore dell'icona per
# negozio) letto da icons_diff.py; per i siti che non rispondono tiene lo stato precedente.
import concurrent.futures, hashlib, threading, io, json, re, sys, urllib.parse, urllib.request

from PIL import Image

UA = 'CantaCard-catalog-tools (+https://github.com/LoLler111/CantaCard)'
MAX_ATTEMPTS, MIN_SIDE, MIN_SMALL_SIDE = 8, 32, 12

LINK = re.compile(r'<link\b[^>]*>', re.I)
META = re.compile(r'<meta\b[^>]*>', re.I)
IMG = re.compile(r'<img\b[^>]*>', re.I)
ATTR = re.compile(r'([a-zA-Z:-]+)\s*=\s*("([^"]*)"|\'([^\']*)\'|([^\s>]+))')
SIZE = re.compile(r'(\d+)\s*[xX]\s*(\d+)')


def fetch(url, limit):
    req = urllib.request.Request(url, headers={'User-Agent': UA, 'Accept-Language': 'it'})
    with urllib.request.urlopen(req, timeout=15) as r:
        return r.geturl(), r.headers.get('Content-Type', ''), r.read(limit)


def attrs(tag):
    out = {}
    for m in ATTR.finditer(tag):
        v = m.group(3) if m.group(3) is not None else m.group(4) if m.group(4) is not None else m.group(5) or ''
        out[m.group(1).lower()] = v.replace('&amp;', '&').replace('&quot;', '"').replace('&#39;', "'").replace('&#x2F;', '/')
    return out


def https(base, href):
    try:
        u = urllib.parse.urljoin(base, href.strip())
    except ValueError:
        return None
    p = urllib.parse.urlparse(u)
    return u if p.scheme == 'https' and p.netloc else None


def is_svg(href, typ=''):
    return 'svg' in (typ or '').lower() or href.split('?')[0].split('#')[0].lower().endswith('.svg')


def largest(sizes):
    return max((max(int(a), int(b)) for a, b in SIZE.findall(sizes or '')), default=0)


def sort_by_size(lst):
    def key(c):
        s = c[1]
        group = 0 if 96 <= s <= 512 else 1 if s > 512 else 2 if s == 0 else 3
        return group, (s if s > 512 else -s)
    return sorted(lst, key=key)


def parse_page(html, base):
    manifest, apple, icons = None, [], []
    for tag in LINK.findall(html):
        a = attrs(tag)
        rel, href = set(a.get('rel', '').lower().split()), a.get('href')
        if not rel or not href:
            continue
        if 'manifest' in rel:
            manifest = manifest or https(base, href)
            continue
        if is_svg(href, a.get('type')):
            continue
        url = https(base, href)
        if not url:
            continue
        size = largest(a.get('sizes'))
        if rel & {'apple-touch-icon', 'apple-touch-icon-precomposed'}:
            apple.append((url, size or 180, 'apple-touch-icon'))
        elif 'icon' in rel:
            icons.append((url, size, 'link icon'))
    return manifest, sort_by_size(apple), sort_by_size(icons)


def parse_manifest(text, base):
    try:
        icons = json.loads(text).get('icons') or []
    except Exception:
        return []
    out = []
    for i in icons:
        if not isinstance(i, dict) or not i.get('src') or is_svg(i['src'], i.get('type')):
            continue
        purposes = (i.get('purpose') or '').lower().split()
        if purposes and all(p == 'monochrome' for p in purposes):
            continue
        url = https(base, i['src'])
        if url:
            out.append((url, largest(i.get('sizes')), 'manifest'))
    return sort_by_size(out)


# Byte e immagine scaricati dal negozio in corso, per indirizzo (impronta e colore dell'icona scelta):
# uno per thread, svuotato a ogni negozio.
_LOCAL = threading.local()


def remember(url, value):
    if not hasattr(_LOCAL, "data"):
        _LOCAL.data = {}
    _LOCAL.data[url] = value


def image(url, svg_ok=False):
    """(larghezza, altezza) o un messaggio d'errore; un SVG conta 256×256 se [svg_ok]."""
    try:
        final, ctype, data = fetch(url, 1024 * 1024 + 1)
        if not final.startswith('https:'):
            return None, 'redirect a http'
        if len(data) > 1024 * 1024:
            return None, 'oltre 1 MB'
        if 'svg' in ctype:
            if svg_ok:
                remember(url, (data, None))
                return (256, 256), final
            return None, 'SVG'
        img = Image.open(io.BytesIO(data))
        remember(url, (data, img))
        return img.size, final
    except Exception as e:
        return None, str(e)[:80]


def host_of(url):
    h = urllib.parse.urlparse(url).netloc.lower()
    return h[4:] if h.startswith('www.') else h


def check_store(store):
    domain = store['domain']
    res = {'store': store, 'chosen': None, 'small': None, 'notes': [], 'extras': [], 'tried': [], 'reachable': False}
    if store.get('icon'):
        size, info = image(store['icon'], svg_ok=True)
        if size and max(size) >= MIN_SIDE:
            res['chosen'] = (store['icon'], size, 'icon del catalogo')
            res['reachable'] = True
            return res
        res['notes'].append(f'icon del catalogo non usabile: {info}')
    tried = set()
    hosts = [domain] if domain.startswith('www.') else [domain, 'www.' + domain]
    for host in hosts:
        start = f'https://{host}/'
        try:
            final, _, body = fetch(start, 256 * 1024)
            page = body.decode('utf-8', 'replace')
            res['reachable'] = True
            if not final.startswith('https:'):
                page, final = None, start
                res['notes'].append(f'{start}: redirect a http')
        except Exception as e:
            page, final = None, start
            res['notes'].append(f'{start}: {str(e)[:80]}')
        if page is not None and host_of(final) != host_of(start):
            res['notes'].append(f'**{start} reindirizza a {final}**')
        manifest_url, apple, icons = parse_page(page or '', final)
        manifest = []
        if manifest_url:
            try:
                mf, _, mb = fetch(manifest_url, 128 * 1024)
                manifest = parse_manifest(mb.decode('utf-8', 'replace'), mf)
            except Exception as e:
                res['notes'].append(f'manifest {manifest_url}: {str(e)[:60]}')
        fav = https(final, '/favicon.ico')
        cands = manifest + apple + icons + ([(fav, 0, 'favicon.ico')] if fav else [])
        seen = set()
        for url, _, src in cands:
            if url in seen:
                continue
            seen.add(url)
            if url in tried:
                continue
            tried.add(url)
            if len(tried) > MAX_ATTEMPTS:
                break
            size, info = image(url)
            res['tried'].append(f'{src} {url} → {"%d×%d" % size if size else info}')
            if not size:
                continue
            if size[0] >= MIN_SIDE and size[1] >= MIN_SIDE:
                res['chosen'] = (url, size, src)
                if size and host_of(info) != host_of(start):
                    res['notes'].append(f'**icona presa da un altro dominio: {info}**')
                return res
            if max(size) >= MIN_SMALL_SIDE and (not res['small'] or max(size) > max(res['small'][1])):
                res['small'] = (url, size, src)
        if page is not None:
            res['extras'] = extras(page, final)
            break
    return res


def extras(page, base):
    """Altre immagini del sito che potrebbero fare da logo (per il campo "icon" del catalogo)."""
    found = []
    for tag in META.findall(page):
        a = attrs(tag)
        key = (a.get('property') or a.get('name') or '').lower()
        if key in ('og:image', 'msapplication-tileimage') and a.get('content'):
            found.append((key, a['content']))
    for tag in IMG.findall(page):
        a = attrs(tag)
        src = a.get('src') or a.get('data-src') or ''
        if src and re.search(r'(?<!cata)logo', tag, re.I):
            found.append(('img logo', src))
    out, seen = [], set()
    for kind, href in found:
        url = https(base, href)
        if not url or url in seen or is_svg(url):
            continue
        seen.add(url)
        size, info = image(url)
        out.append(f'{kind}: {url} — {"%d×%d" % size if size else info}')
        if len(out) >= 6:
            break
    return out


# --- colore dell'icona: copia di image.IconColors.dominant (anche con il colore del catalogo) ---
HUE_BINS, MIN_ALPHA, MIN_VALUE, MIN_SAT, MIN_COLORED = 24, 128, 48, 0.28, 0.04
PREFERRED_FRACTION, PREFERRED_MIN_SAT, ICON_MAX_SIDE, SAMPLE_SIDE = 0.2, 0.5, 256, 64


def hsv(r, g, b):
    """(fascia di tinta, saturazione) di un pixel colorato; None se bianco, nero o grigio."""
    mx, mn = max(r, g, b), min(r, g, b)
    if mx < MIN_VALUE:
        return None
    d = mx - mn
    s = d / mx
    if s < MIN_SAT:
        return None
    if mx == r:
        h = 60 * (((g - b) / d) % 6)
    elif mx == g:
        h = 60 * ((b - r) / d + 2)
    else:
        h = 60 * ((r - g) / d + 4)
    return min(HUE_BINS - 1, max(0, int(h / 360 * HUE_BINS))), s


def parse_color(text):
    if not text or not re.fullmatch(r'#[0-9A-Fa-f]{6}', text):
        return None
    return tuple(int(text[i:i + 2], 16) for i in (1, 3, 5))


def dominant(img, preferred=None):
    """Colore '#RRGGBB' che l'app dà alla tessera con questa icona, o None (logo senza colore)."""
    img = img.convert('RGBA')
    if max(img.size) > ICON_MAX_SIDE:  # l'app riduce le icone a 256 px prima di leggerle
        img.thumbnail((ICON_MAX_SIDE, ICON_MAX_SIDE), Image.BILINEAR)
    w, h = img.size
    step = max(1, max(w, h) // SAMPLE_SIDE)
    px = img.load()
    pixels = [px[x, y] for y in range(0, h, step) for x in range(0, w, step)]
    weight = [0.0] * HUE_BINS
    opaque = colored = 0
    for r, g, b, a in pixels:
        if a < MIN_ALPHA:
            continue
        opaque += 1
        hv = hsv(r, g, b)
        if hv:
            colored += 1
            weight[hv[0]] += hv[1]
    if not opaque or colored < opaque * MIN_COLORED:
        return None
    around = lambda i: weight[i] + 0.5 * (weight[(i + 1) % HUE_BINS] + weight[(i - 1) % HUE_BINS])
    pref = parse_color(preferred)
    if pref:
        hv = hsv(*pref)
        if hv and hv[1] >= PREFERRED_MIN_SAT and around(hv[0]) >= sum(weight) * PREFERRED_FRACTION:
            return preferred.upper()
    best = max(range(HUE_BINS), key=around)
    R = G = B = T = 0.0
    for r, g, b, a in pixels:
        if a < MIN_ALPHA:
            continue
        hv = hsv(r, g, b)
        if not hv or min((hv[0] - best) % HUE_BINS, (best - hv[0]) % HUE_BINS) > 1:
            continue
        wgt = hv[1] ** 2
        R, G, B, T = R + r * wgt, G + g * wgt, B + b * wgt, T + wgt
    return '#%02X%02X%02X' % (round(R / T), round(G / T), round(B / T)) if T else None


NEUTRAL = '#37474F'  # grigio neutro del catalogo: "colore non deciso", mai il colore di un marchio


def hue_bin(color):
    c = parse_color(color)
    hv = hsv(*c) if c else None
    return hv[0] if hv else None


def safe_dominant(img, preferred):
    try:
        return dominant(img, preferred)
    except Exception:  # immagine che si apre ma non si decodifica: nessun colore
        return None


def check_with_state(store):
    """Come check_store, più lo stato confrontabile tra un controllo e l'altro (icons-state.json)."""
    _LOCAL.data = {}
    res = check_store(store)
    pick = res['chosen'] or res['small']
    if pick:
        url, size, src = pick
        data, img = _LOCAL.data.get(url, (b'', None))
        res['state'] = {
            'w': size[0], 'h': size[1], 'source': src,
            'sha': hashlib.sha1(data).hexdigest()[:12],
            'color': safe_dominant(img, store.get('color')) if img else 'svg',
        }
    elif res['reachable']:
        res['state'] = {'none': True}
    else:
        res['state'] = None  # sito che non risponde ad Actions: si tiene lo stato precedente
    return res


def main():
    catalog, dst = sys.argv[1], sys.argv[2]
    stores = [s for s in json.load(open(catalog, encoding='utf-8'))['stores'] if s.get('domain')]
    with concurrent.futures.ThreadPoolExecutor(8) as pool:
        results = list(pool.map(check_with_state, stores))
    good = [r for r in results if r['chosen'] and min(r['chosen'][1]) >= 96]
    medium = [r for r in results if r['chosen'] and min(r['chosen'][1]) < 96]
    small = [r for r in results if not r['chosen'] and r['small']]
    none = [r for r in results if not r['chosen'] and not r['small']]
    redirects = [r for r in results if any(n.startswith('**') for n in r['notes'])]
    out = ['# Icone dei negozi del catalogo\n',
           f'{len(stores)} negozi con dominio: {len(good)} con icona di almeno 96 px, '
           f'{len(medium)} tra {MIN_SIDE} e 95 px, '
           f'{len(small)} con icona piccola, {len(none)} senza icona.\n',
           f'User-Agent `{UA}` (l\'app usa un User-Agent da browser generico: '
           'qualche sito che qui rifiuta la richiesta all\'app può rispondere).\n']

    def section(title, rows, detail):
        out.append(f'## {title} ({len(rows)})\n')
        for r in sorted(rows, key=lambda r: r['store']['name'].lower()):
            s = r['store']
            head = f'- **{s["name"]}** (`{s["id"]}`, `{s["domain"]}`)'
            if r['chosen']:
                u, size, src = r['chosen']
                head += f': {src} {size[0]}×{size[1]} {u}'
            elif r['small']:
                u, size, src = r['small']
                head += f': {src} {size[0]}×{size[1]} {u}'
            out.append(head)
            for n in r['notes']:
                out.append(f'  - {n}')
            if detail:
                for t in r['tried']:
                    out.append(f'  - provata: {t}')
                for e in r['extras']:
                    out.append(f'  - possibile logo: {e}')
        out.append('')

    section('Reindirizzamenti verso altri domini', redirects, False)
    section('Icona piccola (12–31 px): l\'app la ingrandisce a pixel netti', small, True)
    section('Nessuna icona', none, True)
    section(f'Icona tra {MIN_SIDE} e 95 px: nella lista (~57 dp, 150–170 px sul telefono) si vede sfocata', medium, True)
    section('Icona di almeno 96 px', good, False)

    # Colore del catalogo diverso da quello che l'app calcola dall'icona (tinta in un'altra fascia di
    # 15°, o grigio neutro nel catalogo con un logo colorato). I loghi a due colori (Conad, MD, UCI)
    # restano qui per scelta: il catalogo tiene il colore del marchio.
    out.append('## Colore del catalogo diverso dal logo\n')
    for r in sorted(results, key=lambda r: r['store']['name'].lower()):
        s, st = r['store'], r['state']
        auto = st.get('color') if st else None
        if not auto or auto == 'svg' or auto == (s.get('color') or '').upper():
            continue
        if (s.get('color') or '').upper() == NEUTRAL or hue_bin(s.get('color')) != hue_bin(auto):
            out.append(f'- **{s["name"]}** (`{s["id"]}`): catalogo `{s.get("color")}`, icona `{auto}`')
    out.append('')
    open(dst, 'w', encoding='utf-8').write('\n'.join(out) + '\n')

    # Stato confrontabile tra un controllo e l'altro (lo legge icons_diff.py). Per un sito che non
    # risponde (state None) si tiene lo stato del file precedente, se c'è.
    if len(sys.argv) > 3:
        state_path = sys.argv[3]
        try:
            old = json.load(open(sys.argv[4], encoding='utf-8')) if len(sys.argv) > 4 else {}
        except (OSError, ValueError):
            old = {}
        state = {}
        for r in results:
            sid = r['store']['id']
            if r['state'] is not None:
                state[sid] = r['state']
            elif sid in old:
                state[sid] = dict(old[sid], unreachable=True)
            else:
                state[sid] = {'unreachable': True}
        with open(state_path, 'w', encoding='utf-8') as f:
            json.dump(dict(sorted(state.items())), f, ensure_ascii=False, indent=1, sort_keys=True)
            f.write('\n')


if __name__ == '__main__':
    main()
