# Unisce i punti vendita di OpenStreetMap e di All The Places (ATP). Regole:
# - OSM è la base: un negozio ATP si aggiunge solo se OSM non ha la stessa catena entro SAME_STORE m.
# - Cambio d'insegna: nei gruppi (supermercati, distributori) un punto OSM si toglie se il sito di
#   un'altra catena del gruppo ha un negozio entro CONFLICT m che OSM non conosce, e la catena di OSM
#   non risulta lì da ATP. Se l'oggetto OSM è stato modificato da poco, o se comune e CAP del sito non
#   confermano quella posizione, restano tutti e due.
# - Negozi chiusi: un punto OSM si toglie se non è modificato da anni, l'elenco ATP della catena è completo
#   (conferma almeno COMPLETE dei punti OSM) e non ha nessun negozio entro MATCH m. Resta se potrebbe essere un
#   negozio ufficiale messo nel posto sbagliato: uno senza un punto OSM vicino a meno di UNPAIRED m, o uno
#   scartato del cui comune il punto fa parte (town_places). Se lì c'è un'altra insegna ufficiale si toglie.
# - Un negozio ATP si scarta se la posizione non corrisponde a CAP o comune (check_towns), è la stessa di
#   almeno SHARED indirizzi diversi (shared_positions) o è troppo arrotondata (rounded).
# - Le catene con posizioni ATP imprecise (scarto mediano da OSM oltre MAX_MEDIAN m) non si usano.
# I punti sono tuple (lat, lon, riga di origine).
import collections, math, re, statistics, unicodedata

DUPLICATE = 50      # stessa catena entro questa distanza: un negozio solo (nodo + edificio)
SAME_STORE = 300    # OSM e ATP parlano dello stesso negozio
CONFLICT = 40       # due insegne "nello stesso punto"
MAX_MEDIAN = 100    # il raggio dell'app è di 150 m
MATCH = 1000        # oltre, i due punti non sono lo stesso negozio messo male
MIN_MATCHES = 10    # con meno confronti lo scarto mediano non dice niente
COMPLETE = 0.8      # quota di punti OSM confermati perché l'elenco ufficiale valga come completo
WRONG_TOWN = 15_000 # distanza dai luoghi con lo stesso comune oltre cui la posizione è sbagliata
WRONG_CAP = 50_000  # lo stesso per il CAP: quelli generici (00010, 07020) coprono zone larghe
MIN_REFERENCES = 3  # luoghi di altre fonti che servono per dire che una posizione è sbagliata
UNPAIRED = 5_000    # raggio in cui un negozio ufficiale senza punto OSM può essere quello di OSM
SHARED = 3          # indirizzi diversi nello stesso punto: è una posizione di ripiego

Conflict = collections.namedtuple('Conflict', 'osm_id official_id osm official meters')
Merged = collections.namedtuple('Merged', 'points added replaced doubtful closed imprecise')


def meters(a, b):
    return math.hypot((a[0] - b[0]) * 110_574, (a[1] - b[1]) * 111_320 * math.cos(math.radians(a[0])))


class Grid:
    """Ricerca del punto più vicino entro ~1 km (celle di 0,015°, almeno 1,1 km in Italia)."""
    CELL = 0.015

    def __init__(self, points=()):
        self.cells = collections.defaultdict(list)
        for p in points:
            self.add(p)

    def add(self, p):
        self.cells[int(p[0] / self.CELL), int(p[1] / self.CELL)].append(p)

    def nearest(self, p):
        x, y = int(p[0] / self.CELL), int(p[1] / self.CELL)
        found = [(meters(p, q), q) for dx in (-1, 0, 1) for dy in (-1, 0, 1)
                 for q in self.cells.get((x + dx, y + dy), ())]
        return min(found, key=lambda f: f[0], default=(math.inf, None))


def town_keys(postcode, city, address=''):
    """CAP e comune di un indirizzo ("Via Roma 1, 00100 ROMA (RM)"), normalizzati per il confronto."""
    found = re.search(r'\b(\d{5})\s+([^,(]+)', address)
    postcode = postcode.strip() or (found.group(1) if found else '')
    city = re.sub(r'\(.*', '', city) or (found.group(2) if found else '')
    city = unicodedata.normalize('NFKD', city).encode('ascii', 'ignore').decode().lower()
    city = re.sub(r'[^a-z]+', ' ', city).strip()
    return postcode if re.fullmatch(r'\d{5}', postcode) else '', city


def check_towns(stores, references):
    """Per ogni negozio True se la posizione è confermata, False se è sbagliata, None se non si sa.
    Tutti sono (fonte, lat, lon, [town_keys]); un negozio si confronta solo con altre fonti. Basta un luogo vicino con lo stesso comune (anche solo le prime parole:
    "Bari Amendola") o CAP per confermarlo; per scartarlo il comune, o se è sconosciuto il CAP, deve avere
    almeno MIN_REFERENCES luoghi, tutti lontani."""
    places, counts = collections.defaultdict(list), collections.defaultdict(collections.Counter)
    for source, lat, lon, keys in list(references) + list(stores):
        for k in filter(None, keys):
            places[k].append((lat, lon, source))
            counts[k][source] += 1

    def others(k, source):
        return sum(counts[k].values()) - counts[k][source] if k in counts else 0

    def near(k, source, p, limit):
        return any(q[2] != source and meters(p, q) <= limit for q in places.get(k, ()))

    result = []
    for source, lat, lon, (cap, city) in stores:
        p, words = (lat, lon), city.split()
        names = [' '.join(words[:n]) for n in range(len(words), 0, -1)]
        if near(cap, source, p, WRONG_TOWN) or any(near(n, source, p, WRONG_TOWN) for n in names):
            result.append(True)
        elif others(city, source) >= MIN_REFERENCES or (
                others(cap, source) >= MIN_REFERENCES and not near(cap, source, p, WRONG_CAP)):
            result.append(False)
        else:
            result.append(None)
    return result


def town_places(keys, references):
    """I luoghi di [references] nello stesso comune (o, se è sconosciuto, con lo stesso CAP) di [keys]."""
    cap, city = keys
    same_town = [(r[1], r[2]) for r in references if city and r[3][1] == city]
    return same_town or [(r[1], r[2]) for r in references if cap and r[3][0] == cap]


def rounded(lat, lon):
    """Coordinate con al massimo due decimali (oltre 500 m di errore): il centro di una zona, non un negozio."""
    return round(lat, 2) == lat and round(lon, 2) == lon


GENERIC = {'piazza', 'piazzale', 'viale', 'corso', 'largo', 'strada', 'statale', 'provinciale', 'contrada', 'localita',
           'frazione', 'centro', 'commerciale', 'angolo', 'italia', 'zona', 'industriale'}


def street_words(address, city=''):
    """Parole che distinguono la via: senza CAP e comune, parole generiche, numeri e abbreviazioni."""
    def words(text):
        text = unicodedata.normalize('NFKD', text).encode('ascii', 'ignore').decode().lower()
        return set(re.findall(r'[a-z]{4,}', text))
    return words(re.sub(r'\b\d{5}\b.*', '', address)) - words(city) - GENERIC


def shared_positions(stores):
    """Indici dei negozi (fonte, lat, lon, [street_words]) nello stesso punto di almeno SHARED vie diverse:
    il sito usa una posizione di ripiego. Lo stesso indirizzo scritto in più modi conta una volta."""
    points = collections.defaultdict(list)
    for i, (source, lat, lon, words) in enumerate(stores):
        points[source, round(lat, 5), round(lon, 5)].append((i, words))
    found = set()
    for here in points.values():
        streets = []
        for _, words in here:
            if words and not any(words & s for s in streets):
                streets.append(words)
        if len(streets) >= SHARED:
            found.update(i for i, _ in here)
    return found


def dedupe(points, limit=DUPLICATE):
    grid, kept = Grid(), []
    for p in sorted(points, key=lambda p: p[:2]):
        if grid.nearest(p)[0] >= limit:
            grid.add(p)
            kept.append(p)
    return kept


def merge(osm, official, groups, trusted_since, old_before='', lost={}):
    """[osm] e [official]: id → punti. Date ISO: da [trusted_since] le modifiche OSM si tengono; prima di
    [old_before] un punto che la catena non elenca più vale come chiuso; [lost]: id → luoghi dei comuni
    dei negozi scartati per la posizione."""
    osm_grid = {k: Grid(v) for k, v in osm.items()}
    imprecise, good = {}, {}
    for k, pts in official.items():
        found = [d for d in (osm_grid[k].nearest(p)[0] for p in pts) if d <= MATCH] if k in osm else []
        median = statistics.median(found) if len(found) >= MIN_MATCHES else 0
        if median > MAX_MEDIAN:
            imprecise[k] = median
        else:
            good[k] = dedupe(pts)
    good_grid = {k: Grid(v) for k, v in good.items()}
    missing = {k: [p for p in pts if k not in osm or osm_grid[k].nearest(p)[0] > SAME_STORE] for k, pts in good.items()}
    missing_grid = {k: Grid(v) for k, v in missing.items()}

    replaced, doubtful = [], []
    for group in groups:
        for k in sorted(group & set(osm)):
            for p in osm[k]:
                if k in good_grid and good_grid[k].nearest(p)[0] <= SAME_STORE:
                    continue
                d, q, other = min(((*missing_grid[o].nearest(p), o) for o in sorted(group & set(missing)) if o != k),
                                  key=lambda f: f[0], default=(math.inf, None, None))
                if d <= CONFLICT:
                    (doubtful if p[2]['@date'] >= trusted_since or not q[2].get('confirmed') else replaced).append(Conflict(k, other, p, q, d))
    dropped = {id(c.osm) for c in replaced}

    closed = {}
    for k in set(osm) & set(good):
        far = [p for p in osm[k] if good_grid[k].nearest(p)[0] > MATCH]
        if len(osm[k]) - len(far) >= max(MIN_MATCHES, len(osm[k]) * COMPLETE):
            alone = [q for q in good[k] if osm_grid[k].nearest(q)[0] > SAME_STORE]
            others = {c for g in groups if k in g for c in g if c != k and c in good}

            def gone(p):
                return any(good_grid[c].nearest(p)[0] <= CONFLICT for c in others) or not (
                    any(meters(p, q) <= UNPAIRED for q in alone)
                    or any(meters(p, q) <= WRONG_TOWN for q in lost.get(k, ())))

            closed[k] = [p for p in far if p[2]['@date'] < old_before and id(p) not in dropped and gone(p)]
            dropped |= {id(p) for p in closed[k]}

    points, added = {}, collections.Counter()
    for k in set(osm) | set(good):
        base = dedupe([p for p in osm.get(k, ()) if id(p) not in dropped])
        points[k] = base + missing.get(k, [])
        added[k] = len(missing.get(k, []))
    return Merged(points, added, replaced, doubtful, closed, imprecise)
