# Scarica da All The Places (https://www.alltheplaces.xyz, dati CC0) i punti vendita italiani delle
# catene in atp_sources.json: vengono dai siti ufficiali delle catene e, per i distributori, dai dati
# aperti del ministero (Osservaprezzi). match.py li unisce a OpenStreetMap.
# Uso: python atp.py atp_sources.json atp.tsv
# - atp_sources.json: id del catalogo → raccoglitori ("spider") fidati. Solo quelli: altri raccoglitori
#   citano le stesse insegne per colonnine, depositi bagagli o parcheggi.
# - Lo zip intero pesa oltre 3 GB: con richieste HTTP parziali si leggono solo i file che servono.
# - Se un raccoglitore si è rotto (meno di metà dei negozi dell'esecuzione precedente) si usano i suoi
#   dati precedenti.
import csv, http.client, io, json, struct, sys, time, urllib.request, zipfile, zlib
from concurrent.futures import ThreadPoolExecutor

HISTORY = 'https://data.alltheplaces.xyz/runs/history.json'
AGENT = 'CantaCard-catalog-tools (+https://github.com/LoLler111/CantaCard)'
RUNS = 3          # esecuzioni confrontate, dalla più recente
MIN_SHARE = 0.5   # quota minima di negozi rispetto all'esecuzione precedente
FIELDS = ['spider', 'lat', 'lon', 'brand', 'name', 'address', 'postcode', 'city', 'run']


def get(url, start=None, length=None, tries=6):
    """Contenuto di [url], o solo [length] byte da [start]."""
    headers = {'User-Agent': AGENT}
    if length is not None:
        headers['Range'] = f'bytes={start}-{start + length - 1}'
    for i in range(tries):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=60) as r:
                # A volte il server ignora Range e manda tutto lo zip (200): si chiude senza leggerlo e si riprova.
                if length is not None and r.status != 206:
                    raise OSError(f'richiesta parziale ignorata (HTTP {r.status})')
                data = r.read()
            if length is not None and len(data) != length:
                raise OSError(f'ricevuti {len(data)} byte su {length}')
            return data
        except (OSError, http.client.HTTPException) as e:
            if i == tries - 1:
                raise OSError(f'{url}: {e}') from e
            time.sleep(min(2 ** i, 15))


class RemoteFile(io.RawIOBase):
    """File remoto letto con richieste Range: zipfile ne ricava l'indice senza scaricare tutto lo zip."""

    def __init__(self, url, size):
        self.url, self.size, self.pos = url, size, 0

    def readable(self):
        return True

    def seekable(self):
        return True

    def tell(self):
        return self.pos

    def seek(self, offset, whence=0):
        self.pos = offset + (0, self.pos, self.size)[whence]
        return self.pos

    def readinto(self, buf):
        n = min(len(buf), self.size - self.pos)
        if n <= 0:
            return 0
        buf[:n] = get(self.url, self.pos, n)
        self.pos += n
        return n


def member(url, size, info):
    """Contenuto di un file dello zip, con una richiesta sola."""
    length = min(30 + len(info.filename.encode()) + 1024 + info.compress_size, size - info.header_offset)
    data = get(url, info.header_offset, length)
    if data[:4] != b'PK\x03\x04':
        raise OSError(f'zip non valido: {info.filename}')
    start = 30 + sum(struct.unpack('<HH', data[26:30]))
    body = data[start:start + info.compress_size]
    out = body if info.compress_type == zipfile.ZIP_STORED else zlib.decompress(body, -15)
    if zlib.crc32(out) != info.CRC:
        raise OSError(f'file rovinato: {info.filename}')
    return out


def stores(lines, spider):
    """Negozi italiani aperti e con coordinate, da un file con una feature GeoJSON per riga."""
    out = []
    for line in lines:
        try:
            f = json.loads(line.strip().rstrip(b','))
        except ValueError:
            continue  # apertura e chiusura della FeatureCollection
        if not isinstance(f, dict) or f.get('type') != 'Feature':
            continue
        p, g = f.get('properties') or {}, f.get('geometry') or {}
        if p.get('addr:country', 'IT' if spider.endswith('_it') else None) != 'IT' or p.get('end_date'):
            continue
        if g.get('type') != 'Point':
            continue
        lon, lat = g['coordinates'][:2]
        if not (35 < lat < 48 and 6 < lon < 19):
            continue
        address = p.get('addr:full') or ', '.join(
            p[k] for k in ('addr:street_address', 'addr:city') if p.get(k))
        out.append((lat, lon, p.get('brand') or '', p.get('name') or '', address,
                    p.get('addr:postcode') or '', p.get('addr:city') or ''))
    return out


def choose(runs):
    """Prima esecuzione (dalla più recente) non crollata rispetto alla successiva più vecchia."""
    for i, rows in enumerate(runs[:-1]):
        if rows and len(rows) >= len(runs[i + 1]) * MIN_SHARE:
            return i
    return len(runs) - 1


def main(sources_path, out_path):
    spiders = sorted({s for v in json.load(open(sources_path, encoding='utf-8')).values() for s in v})
    history = json.loads(get(HISTORY))
    available = sorted((r for r in history if r.get('end_time') and r.get('size_bytes')),
                       key=lambda r: r['start_time'], reverse=True)[:RUNS + 2]
    history, index = [], []
    for r in available:
        try:
            z = zipfile.ZipFile(io.BufferedReader(RemoteFile(r['output_url'], r['size_bytes']), 1 << 20))
        except (OSError, zipfile.BadZipFile) as e:
            print(f'{r["run_id"]}: archivio non leggibile, saltato ({e.__context__ or e})')
            continue
        history.append(r)
        index.append({i.filename: i for i in z.infolist()})
        if len(history) == RUNS:
            break
    if len(history) < 2:
        sys.exit('meno di due esecuzioni leggibili di All The Places')

    def read(i, spider):
        info = index[i].get(f'output/{spider}.geojson')
        if not info or not info.file_size:
            return []
        return stores(member(history[i]['output_url'], history[i]['size_bytes'], info).splitlines(), spider)

    def best(spider):
        runs = [read(0, spider), read(1, spider)]
        while (i := choose(runs)) == len(runs) - 1 and len(runs) < len(history):
            runs.append(read(len(runs), spider))
        if i:
            print(f'{spider}: {[len(r) for r in runs]} negozi, uso i dati del {history[i]["run_id"]}')
        return history[i]['run_id'][:10], runs[i]

    total = 0
    with ThreadPoolExecutor(6) as pool, open(out_path, 'w', newline='', encoding='utf-8') as f:
        w = csv.writer(f, delimiter='\t')
        w.writerow(FIELDS)
        for s, (run, rows) in zip(spiders, pool.map(best, spiders)):
            for lat, lon, *texts in rows:
                w.writerow([s, f'{lat:.6f}', f'{lon:.6f}'] + [' '.join(str(t).split()) for t in texts] + [run])
            total += len(rows)
    print(f'All The Places: {total} negozi da {len(spiders)} raccoglitori, esecuzioni {[r["run_id"] for r in history]}')


if __name__ == '__main__':
    main(*sys.argv[1:3])
