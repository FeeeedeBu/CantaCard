# Abbina i punti vendita estratti da OSM (extract.py) alle catene di catalog/stores.json.
# Uso: python match.py pois.tsv stores.json report.md places.txt [versione yyyymmdd]
# - Si confronta prima il tag brand; se manca, il nome.
# - Punti della stessa catena a meno di ~50 m (es. nodo + edificio) contano una volta sola.
# - places.txt: il file letto dall'app (nearby.StorePlaces): intestazione
#   "# cantacard-places 1 <versione>", poi una riga per negozio "<id catalogo> <lat> <lon>", ordinata.
# - Le voci "generic" del catalogo (tessera sanitaria, biblioteca...) non si abbinano per nome: quelle
#   con "places" hanno righe "<categoria> <lat> <lon>" per tutti i luoghi OSM di quella categoria
#   (CATEGORIES), una volta sola anche se più voci la usano (tessera sanitaria e ricetta: farmacie).
import csv, collections, datetime, gzip, json, math, re, sys, unicodedata

pois_path, stores_path, report_path, places_path = sys.argv[1:5]
version = sys.argv[5] if len(sys.argv) > 5 else datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%d')
csv.field_size_limit(10**7)
CAT = json.load(open(stores_path, encoding='utf-8'))
STORES = CAT['stores']

# Alias che sono nomi di tessere o programmi, o parole troppo generiche: non identificano l'insegna.
SKIP = {'fidaty', 'idla', 'carta insieme', 'socio coop', 'lidl plus', 'blucard', 'premiaty', 'carta in',
        'carta unika', 'tigre amico', 'club pan', 'ethos card', 'con te card', 'pcard', '85fan',
        'myuci', 'skin ucicard', 'ikea family', 'my action', 'gros', 'iplus', 'kuwait',
        'il viaggiator goloso', 'u2 supermercato', 'oasi', 'tigre', 'toys', 'eni live',
        'sorrisi card', 'top', 'maury s fidelity', 'giunticard', 'giunti', 'isola club',
        'thun lovers', 'club emi', 'my boots', 'love card', 'nashilovers club', 'ubik card',
        'rp card', 'my autogrill', 'club house card', 'bofrost club', 'promod club',
        'card naima', 'special card si con te', 'club lovable', 'twinset for you', 'camicissima club',
        'doppelganger club', 'bb club', 'falconeri club', 'giaplus'}
# Nomi usati in OSM che non sono alias del catalogo (insegne, vecchi nomi) → id della catena.
# Total Erg resta fuori: non è certo che la tessera IP valga nelle stazioni con quell'insegna.
OSM_ALIASES = {'q8 easy': 'q8', 'tigre': 'oasitigre', 'tigre amico': 'oasitigre', 'coop fi': 'coop', 'incoop': 'coop', 'api ip': 'ip',
               'margherita conad': 'conad', 'eni shop': 'enilive', 'ovs kids': 'ovs',
               'pam city': 'pam', 'doc supermarkets': 'dok', 'parafarmacia conad': 'conad',
               'iperfresco basko': 'basko'}
# Termini che valgono solo se uguali, mai come inizio ("Iper Tosano" non è Iper La grande i).
EXACT_ONLY = {'iper', 'opportunity', 'mercato', 'thun', 'motivi', 'oltre', 'primadonna', 'calliope',
              'shell', 'tedi', 'pepco', 'geox', 'ekom', 'pandora', 'bata', 'coop', 'action', 'expert', 'ma', 'md', 'ip', 'pan', 'dok', 'eni', 'q8', 'dem', 'pim', 'cts', 'tigre',
              'emi', 'conte', 'metro', 'comet', 'chicco', 'limoni', 'cmp', 'lego', 'boots', 'replay',
              'boss', 'tommy', 'sensation', 'nashi', 'piadineria', 'payback', 'deborah', 'camomilla',
              'zucchi', 'bassetti', 'emmezeta', 'lindt', 'intersport', 'croff'}


def norm(s):
    s = unicodedata.normalize('NFKD', s or '').encode('ascii', 'ignore').decode().lower()
    s = s.replace('&', ' e ')
    return re.sub(r'[^a-z0-9]+', ' ', s).strip()


# Categoria di luoghi ("places" nel catalogo) → tag OSM (estratti da extract.py).
CATEGORIES = {'pharmacy': ('amenity', 'pharmacy'), 'library': ('amenity', 'library')}
used_categories = sorted({st['places'] for st in STORES if st.get('places')})
for c in used_categories:
    if c not in CATEGORIES:
        sys.exit(f'categoria "{c}" del catalogo sconosciuta: aggiungerla a CATEGORIES (e a extract.py)')
    if c in {st['id'] for st in STORES}:
        sys.exit(f'categoria "{c}" uguale all\'id di un negozio')

terms = []
for st in STORES:
    if st.get('generic'):
        continue  # "Farmacia", "Biblioteca", "AVIS"...: non sono insegne
    for t in [st['name']] + st.get('aliases', []):
        n = norm(t)
        if n and n not in SKIP:
            terms.append((n, st['id']))
known = {st['id'] for st in STORES}
terms += [(t, sid) for t, sid in OSM_ALIASES.items() if sid in known]
terms.sort(key=lambda x: -len(x[0]))  # il termine più lungo vince


def match(value):
    v = norm(value)
    if not v:
        return None
    for t, sid in terms:
        if v == t:
            return sid
        if t not in EXACT_ONLY and len(t) >= 4 and v.startswith(t + ' '):
            return sid  # "Conad City", "Carrefour Market"
    return None


rows = list(csv.DictReader(open(pois_path, encoding='utf-8'), delimiter='\t'))
hits = collections.defaultdict(list)
via = collections.defaultdict(collections.Counter)
unmatched_brand = collections.Counter()
unmatched_kind = collections.defaultdict(collections.Counter)
unmatched_wd = collections.defaultdict(collections.Counter)
category_hits = collections.defaultdict(list)
for r in rows:
    for c in used_categories:
        key, value = CATEGORIES[c]
        if r.get(key) == value:
            category_hits[c].append(r)
    if not (r['shop'] or r['amenity'] in ('fuel', 'cinema')):
        continue  # farmacie e biblioteche: solo per le categorie
    sid, how = None, None
    if r['brand']:
        sid, how = match(r['brand']), 'brand'
        if not sid:
            unmatched_brand[r['brand']] += 1
            unmatched_kind[r['brand']][r['shop'] or r['amenity']] += 1
            if r['brand:wikidata']:
                unmatched_wd[r['brand']][r['brand:wikidata']] += 1
    if not sid and r['name']:
        sid, how = match(r['name']), 'nome'
    if sid:
        hits[sid].append(r)
        via[sid][how] += 1


def dedupe(points, meters=50):
    cell = meters / 111_000
    grid, kept = {}, []
    for lat, lon in sorted(points):
        cx, cy = int(lat / cell), int(lon / cell)
        near = False
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                for plat, plon in grid.get((cx + dx, cy + dy), ()):
                    d = math.hypot((lat - plat) * 111_000, (lon - plon) * 111_000 * math.cos(math.radians(lat)))
                    if d < meters:
                        near = True
        if not near:
            grid.setdefault((cx, cy), []).append((lat, lon))
            kept.append((lat, lon))
    return kept


lines, table, total_raw, total = [], [], 0, 0
for st in STORES:
    h = hits.get(st['id'], [])
    pts = dedupe([(float(r['@lat']), float(r['@lon'])) for r in h])
    total_raw += len(h)
    total += len(pts)
    lines += [f"{st['id']} {lat:.5f} {lon:.5f}" for lat, lon in pts]
    wd = collections.Counter(r['brand:wikidata'] for r in h if r['brand:wikidata']).most_common(1)
    names = collections.Counter(r['brand'] or r['name'] for r in h).most_common(3)
    table.append((st, len(pts), len(h), via[st['id']], wd, names))
category_table = []
for c in used_categories:
    h = category_hits[c]
    pts = dedupe([(float(r['@lat']), float(r['@lon'])) for r in h])
    lines += [f"{c} {lat:.5f} {lon:.5f}" for lat, lon in pts]
    category_table.append((c, len(pts), len(h)))
lines.sort()
data = (f'# cantacard-places 1 {version}\n' + '\n'.join(lines) + '\n').encode()
open(places_path, 'wb').write(data)
gz = len(gzip.compress(data, 9))

out = []
out.append('# Punti vendita OSM per le catene del catalogo\n')
out.append(f"Catalogo versione {CAT['version']} ({len(STORES)} voci). Oggetti OSM letti (negozi, distributori, cinema "
           f"con nome o marchio, farmacie e biblioteche): {len(rows)}.\n")
out.append(f'**Totale punti vendita abbinati: {total}** (prima di togliere i doppioni entro 50 m: {total_raw}).\n')
for c, n, nraw in category_table:
    users = ', '.join(st['name'] for st in STORES if st.get('places') == c)
    out.append(f'Categoria `{c}` ({users}): {n} luoghi (prima di togliere i doppioni entro 50 m: {nraw}).\n')
out.append(f'File di prova `places.txt` (una riga per negozio): {len(data) / 1024:.0f} KB, compresso gzip {gz / 1024:.0f} KB.\n')
shops_table = [t for t in table if not t[0].get('generic')]
covered = sum(1 for t in shops_table if t[1] > 0)
out.append(f'Catene con almeno un punto: {covered} su {len(shops_table)}.\n')
out.append('| Catena | Punti | da brand | da nome | brand:wikidata più frequente | Nomi più frequenti |')
out.append('|---|---:|---:|---:|---|---|')
for st, n, nraw, v, wd, names in sorted(shops_table, key=lambda t: -t[1]):
    wds = f"{wd[0][0]} ({wd[0][1]})" if wd else ''
    nm = ', '.join(f'{k} ({c})' for k, c in names)
    out.append(f"| {st['name']} | {n} | {v['brand']} | {v['nome']} | {wds} | {nm} |")
# Tipi di negozio che non hanno tessere da mostrare in cassa (auto, telefonia, scommesse, finanziarie...):
# restano fuori dall'elenco dei candidati.
NOT_CANDIDATE = {'car', 'car_repair', 'car_parts', 'tyres', 'motorcycle', 'truck', 'mobile_phone',
                 'telecommunication', 'bookmaker', 'lottery', 'money_lender', 'pawnbroker', 'funeral_directors',
                 'travel_agency', 'gas', 'hearing_aids', 'estate_agent', 'vacant', 'kiosk', 'newsagent',
                 'tobacco', 'e-cigarette', 'agrarian', 'wholesale', 'trade', 'storage_rental', 'copyshop',
                 'laundry', 'dry_cleaning', 'fuel'}
MIN_CANDIDATE = 10
out.append('\n## Marchi OSM non abbinati (per scoprire catene o alias mancanti)\n')
out.append(f'Marchi con almeno {MIN_CANDIDATE} oggetti, esclusi i distributori e i tipi senza tessere da '
           f'mostrare in cassa ({", ".join(sorted(NOT_CANDIDATE - {"fuel"}))}).\n')
out.append('| brand | tipo | oggetti | brand:wikidata |')
out.append('|---|---|---:|---|')
for b, c in unmatched_brand.most_common():
    if c < MIN_CANDIDATE:
        break
    kind = unmatched_kind[b].most_common(1)[0][0]
    if kind in NOT_CANDIDATE:
        continue
    wd = unmatched_wd[b].most_common(1)
    out.append(f'| {b} | {kind} | {c} | {wd[0][0] if wd else ""} |')
out.append('\n## Distributori non abbinati\n')
out.append('| brand | oggetti |')
out.append('|---|---:|')
for b, c in unmatched_brand.most_common():
    if c < MIN_CANDIDATE:
        break
    if unmatched_kind[b].most_common(1)[0][0] == 'fuel':
        out.append(f'| {b} | {c} |')
open(report_path, 'w', encoding='utf-8').write('\n'.join(out) + '\n')
print('\n'.join(out[:6]))
