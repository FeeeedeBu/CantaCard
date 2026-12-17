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
# Uso: python icons.py ../../catalog/stores.json report.md
import concurrent.futures, io, json, re, sys, urllib.parse, urllib.request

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


def image(url, svg_ok=False):
    """(larghezza, altezza) o un messaggio d'errore; un SVG conta 256×256 se [svg_ok]."""
    try:
        final, ctype, data = fetch(url, 1024 * 1024 + 1)
        if not final.startswith('https:'):
            return None, 'redirect a http'
        if len(data) > 1024 * 1024:
            return None, 'oltre 1 MB'
        if 'svg' in ctype:
            return ((256, 256), final) if svg_ok else (None, 'SVG')
        img = Image.open(io.BytesIO(data))
        return img.size, final
    except Exception as e:
        return None, str(e)[:80]


def host_of(url):
    h = urllib.parse.urlparse(url).netloc.lower()
    return h[4:] if h.startswith('www.') else h


def check_store(store):
    domain = store['domain']
    res = {'store': store, 'chosen': None, 'small': None, 'notes': [], 'extras': [], 'tried': []}
    if store.get('icon'):
        size, info = image(store['icon'], svg_ok=True)
        if size and max(size) >= MIN_SIDE:
            res['chosen'] = (store['icon'], size, 'icon del catalogo')
            return res
        res['notes'].append(f'icon del catalogo non usabile: {info}')
    tried = set()
    hosts = [domain] if domain.startswith('www.') else [domain, 'www.' + domain]
    for host in hosts:
        start = f'https://{host}/'
        try:
            final, _, body = fetch(start, 256 * 1024)
            page = body.decode('utf-8', 'replace')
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


def main():
    catalog, dst = sys.argv[1], sys.argv[2]
    stores = [s for s in json.load(open(catalog, encoding='utf-8'))['stores'] if s.get('domain')]
    with concurrent.futures.ThreadPoolExecutor(8) as pool:
        results = list(pool.map(check_store, stores))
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
    open(dst, 'w', encoding='utf-8').write('\n'.join(out) + '\n')


if __name__ == '__main__':
    main()
