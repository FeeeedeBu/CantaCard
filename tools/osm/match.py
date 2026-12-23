# Abbina i punti vendita estratti da OSM (extract.py) alle catene di catalog/stores.json e li completa
# con quelli di All The Places (atp.py; regole in merge.py).
# Uso: python match.py pois.tsv atp.tsv stores.json report.md places.txt [versione yyyymmdd]
# - Si confronta prima il tag brand; se manca, il nome.
# - Punti della stessa catena a meno di ~50 m (es. nodo + edificio) contano una volta sola.
# - places.txt: il file letto dall'app (nearby.StorePlaces): intestazione
#   "# cantacard-places 1 <versione>", poi una riga per negozio "<id catalogo> <lat> <lon>", ordinata.
# - Le voci "generic" del catalogo (tessera sanitaria, biblioteca...) non si abbinano per nome: quelle
#   con "places" hanno righe "<categoria> <lat> <lon>" per tutti i luoghi OSM di quella categoria
#   (CATEGORIES), una volta sola anche se più voci la usano (tessera sanitaria e ricetta: farmacie).
import csv, collections, datetime, gzip, json, os, re, sys, unicodedata

from merge import check_towns, dedupe, merge, rounded, shared_positions, street_words, town_keys, town_places

pois_path, atp_path, stores_path, report_path, places_path = sys.argv[1:6]
version = sys.argv[6] if len(sys.argv) > 6 else datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%d')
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
        'rp card', 'piadineria', 'my autogrill', 'club house card', 'bofrost club', 'promod club',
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
              'boss', 'tommy', 'sensation', 'nashi', 'payback', 'deborah', 'camomilla',
              'zucchi', 'bassetti', 'emmezeta', 'lindt', 'intersport', 'croff', 'la piadineria'}
# Catene di ristorazione: bar, ristoranti e fast food di OSM si abbinano solo a queste (un "Bar Metro" o
# una "Pizzeria Oasi" non sono le insegne del catalogo).
FOOD = {'autogrill', 'burgerking', 'chefexpress', 'lapiadineria', 'mcdonalds', 'oldwildwest', 'pizzium',
        'pokehouse', 'rossopomodoro'}
FOOD_AMENITIES = {'restaurant', 'fast_food', 'cafe', 'bar'}
# Gruppi in cui due insegne diverse nello stesso punto sono un cambio d'insegna (merge.py). Fuori dai
# gruppi due negozi vicini sono normali (centri commerciali).
GROUPS = [
    {'conad', 'coop', 'carrefour', 'lidl', 'eurospin', 'pam', 'despar', 'iper', 'bennet', 'aldi', 'md', 'crai',
     'penny', 'famila', 'sigma', 'esselunga', 'todis', 'deco', 'oasitigre', 'dpiu', 'prix', 'sisa', 'ali', 'aeo',
     'dok', 'pan', 'unes', 'iperal', 'tigros', 'ilgigante', 'ekom', 'arddiscount', 'mercato', 'basko',
     'gulliver', 'sole365'},
    {'ip', 'enilive', 'q8', 'esso', 'tamoil', 'shell', 'europam', 'giap', 'costantin'},
]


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
    food = not r['shop'] and r['amenity'] in FOOD_AMENITIES
    if not (r['shop'] or food or r['amenity'] in ('fuel', 'cinema')):
        continue  # farmacie e biblioteche: solo per le categorie
    sid, how = None, None
    if r['brand']:
        sid, how = match(r['brand']), 'brand'
        if not sid and not food:
            unmatched_brand[r['brand']] += 1
            unmatched_kind[r['brand']][r['shop'] or r['amenity']] += 1
            if r['brand:wikidata']:
                unmatched_wd[r['brand']][r['brand:wikidata']] += 1
    if not sid and r['name']:
        sid, how = match(r['name']), 'nome'
    if sid and not (food and sid not in FOOD):
        hits[sid].append(r)
        via[sid][how] += 1


# All The Places: solo i raccoglitori fidati di ogni catena, abbinati con le stesse regole.
SOURCES = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'atp_sources.json'), encoding='utf-8'))
if set(SOURCES) - known:
    sys.exit(f'atp_sources.json: negozi non nel catalogo: {sorted(set(SOURCES) - known)}')
atp_rows = list(csv.DictReader(open(atp_path, encoding='utf-8'), delimiter='\t'))
atp_places = [
    (r['spider'], float(r['lat']), float(r['lon']), town_keys(r['postcode'], r['city'], r['address'])) for r in atp_rows]
osm_places = [
    ('osm', float(r['@lat']), float(r['@lon']), town_keys(r['addr:postcode'], r['addr:city'])) for r in rows
    if r['addr:postcode'] or r['addr:city']]
towns = check_towns(atp_places, osm_places)
shared = shared_positions([(r['spider'], float(r['lat']), float(r['lon']), street_words(r['address'], r['city'])) for r in atp_rows])
official = collections.defaultdict(list)
wrong_rows = []
lost = collections.defaultdict(list)  # dove cercare i negozi scartati: non vanno tolti da OSM
for i, r in enumerate(atp_rows):
    sid = match(r['brand']) or match(r['name'])
    if sid and r['spider'] in SOURCES.get(sid, ()):
        why = ('lontana dal comune' if towns[i] is False else 'uguale per più indirizzi' if i in shared
               else 'troppo arrotondata' if rounded(float(r['lat']), float(r['lon'])) else '')
        if why:
            wrong_rows.append((sid, r, why))
            lost[sid] += town_places(atp_places[i][3], osm_places + [a for a in atp_places if a[0] != r['spider']])
        else:
            r['confirmed'] = towns[i]
            official[sid].append((float(r['lat']), float(r['lon']), r))
osm_points = {sid: [(float(r['@lat']), float(r['@lon']), r) for r in h] for sid, h in hits.items()}


def years_ago(n):
    return (datetime.datetime.strptime(version, '%Y%m%d') - datetime.timedelta(days=365 * n)).strftime('%Y-%m-%d')


since, old = years_ago(1), years_ago(3)
merged = merge(osm_points, official, GROUPS, since, old, lost)


lines, table, total_raw, total = [], [], 0, 0
for st in STORES:
    h = hits.get(st['id'], [])
    pts = merged.points.get(st['id'], [])
    total_raw += len(h)
    total += len(pts)
    lines += [f"{st['id']} {p[0]:.5f} {p[1]:.5f}" for p in pts]
    wd = collections.Counter(r['brand:wikidata'] for r in h if r['brand:wikidata']).most_common(1)
    names = collections.Counter(r['brand'] or r['name'] for r in h).most_common(3)
    table.append((st, len(pts), len(h), via[st['id']], wd, names))
category_table = []
for c in used_categories:
    h = category_hits[c]
    pts = dedupe([(float(r['@lat']), float(r['@lon'])) for r in h])
    lines += [f"{c} {p[0]:.5f} {p[1]:.5f}" for p in pts]
    category_table.append((c, len(pts), len(h)))
lines.sort()
data = (f'# cantacard-places 1 {version}\n' + '\n'.join(lines) + '\n').encode()
open(places_path, 'wb').write(data)
gz = len(gzip.compress(data, 9))

out = []
out.append('# Punti vendita per le catene del catalogo (OSM e All The Places)\n')
out.append(f"Catalogo versione {CAT['version']} ({len(STORES)} voci). Oggetti OSM letti (negozi, distributori, cinema, "
           f"ristorazione con nome o marchio, farmacie e biblioteche): {len(rows)}.\n")
out.append(f'**Totale punti vendita: {total}**. Da OSM {total_raw} oggetti (doppioni compresi); aggiunti da All The '
           f'Places {sum(merged.added.values())}; insegne OSM corrette {len(merged.replaced)}; punti OSM tolti perché '
           f'probabilmente chiusi {sum(map(len, merged.closed.values()))}; negozi di All The Places scartati per la '
           f'posizione sbagliata {len(wrong_rows)}.\n')
for c, n, nraw in category_table:
    users = ', '.join(st['name'] for st in STORES if st.get('places') == c)
    out.append(f'Categoria `{c}` ({users}): {n} luoghi (prima di togliere i doppioni entro 50 m: {nraw}).\n')
out.append(f'File di prova `places.txt` (una riga per negozio): {len(data) / 1024:.0f} KB, compresso gzip {gz / 1024:.0f} KB.\n')
shops_table = [t for t in table if not t[0].get('generic')]
covered = sum(1 for t in shops_table if t[1] > 0)
out.append(f'Catene con almeno un punto: {covered} su {len(shops_table)}.\n')
out.append('| Catena | Punti | aggiunti da ATP | OSM da brand | OSM da nome | brand:wikidata più frequente | Nomi più frequenti |')
out.append('|---|---:|---:|---:|---:|---|---|')
for st, n, nraw, v, wd, names in sorted(shops_table, key=lambda t: -t[1]):
    wds = f"{wd[0][0]} ({wd[0][1]})" if wd else ''
    nm = ', '.join(f'{k} ({c})' for k, c in names)
    out.append(f"| {st['name']} | {n} | {merged.added[st['id']]} | {v['brand']} | {v['nome']} | {wds} | {nm} |")
NAMES = {st['id']: st['name'] for st in STORES}


def link(r):
    kind = {'n': 'node', 'w': 'way', 'r': 'relation'}[r['@type']]
    return f"[{kind} {r['@id']}](https://www.openstreetmap.org/{kind}/{r['@id']})"


def conflict_table(rows):
    out.append('| In OSM | Sito ufficiale | Distanza | Indirizzo | Oggetto OSM | Modificato |')
    out.append('|---|---|---:|---|---|---|')
    for c in sorted(rows, key=lambda c: (c.osm_id, c.official_id, c.osm[:2])):
        address = c.official[2]['address'].replace('|', '/')
        out.append(f"| {NAMES[c.osm_id]} | {NAMES[c.official_id]} | {c.meters:.0f} m | {address} | {link(c.osm[2])} | {c.osm[2]['@date']} |")


out.append('\n## Insegne corrette (da sistemare anche su OSM)\n')
out.append('OSM ha un\'insegna, il sito ufficiale di un\'altra catena dice di essere in quel punto e quella di OSM '
           'non risulta: vale il sito ufficiale.\n')
conflict_table(merged.replaced)
out.append('\n## Insegne dubbie (restano tutte e due)\n')
out.append(f'Come sopra, ma l\'oggetto OSM è stato modificato dopo il {since} (può essere più aggiornato del sito) o '
           'comune e CAP del sito non bastano a confermare la posizione.\n')
conflict_table(merged.doubtful)
closed = sorted((k for k in merged.closed if merged.closed[k]), key=lambda k: -len(merged.closed[k]))
out.append('\n## Punti OSM tolti per catena\n')
out.append(f'Probabilmente chiusi: non modificati su OSM dal {old} e nessun negozio della catena entro 1 km '
           'nell\'elenco ufficiale, che per il resto conferma almeno l\'80% dei punti OSM. Restano quelli che '
           'potrebbero essere un negozio messo dal sito nel posto sbagliato.\n')
out.append('| Catena | Punti OSM | Tolti |')
out.append('|---|---:|---:|')
out += [f'| {NAMES[k]} | {len(osm_points[k])} | {len(merged.closed[k])} |' for k in closed]
out.append('\n## Elenco dei punti OSM tolti\n')
out.append('| Catena | Oggetto OSM | Modificato |')
out.append('|---|---|---|')
out += [f"| {NAMES[k]} | {link(p[2])} | {p[2]['@date']} |" for k in closed for p in merged.closed[k]]
out.append('\n## Negozi di All The Places nel posto sbagliato\n')
out.append('Scartati perché la posizione è a più di 15 km dai luoghi con lo stesso comune (o 50 km da quelli con lo '
           'stesso CAP), è la stessa per almeno tre vie diverse o ha al massimo due decimali.\n')
out.append('| Catena | Motivo | Indirizzo | CAP | Comune | Posizione |')
out.append('|---|---|---|---|---|---|')
out += ['| ' + ' | '.join(t.replace('|', '/') for t in (NAMES[k], why, r['address'], r['postcode'], r['city'], f"{r['lat']}, {r['lon']}")) + ' |'
        for k, r, why in sorted(wrong_rows, key=lambda w: (w[0], w[2]))]
out.append('\n## Catene di All The Places non usate\n')
out.append('Posizioni troppo imprecise rispetto a OSM (scarto mediano) o nessun negozio trovato.\n')
out.append('| Catena | Negozi | Scarto mediano |')
out.append('|---|---:|---:|')
for sid in sorted(SOURCES):
    if sid in merged.imprecise:
        out.append(f'| {NAMES[sid]} | {len(official[sid])} | {merged.imprecise[sid]:.0f} m |')
    elif not official.get(sid):
        out.append(f'| {NAMES[sid]} | 0 | |')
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
