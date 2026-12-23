# Unisce i punti vendita di OpenStreetMap e di All The Places (ATP). Regole:
# - OSM è la base: un negozio ATP si aggiunge solo se OSM non ha la stessa catena entro SAME_STORE m.
# - Cambio d'insegna: nei gruppi (supermercati, distributori) un punto OSM si toglie se il sito di
#   un'altra catena del gruppo ha un negozio entro CONFLICT m che OSM non conosce, e la catena di OSM
#   non risulta lì da ATP. Se l'oggetto OSM è stato modificato da poco restano tutti e due.
# - Le catene con posizioni ATP imprecise (scarto mediano da OSM oltre MAX_MEDIAN m) non si usano.
# I punti sono tuple (lat, lon, riga di origine).
import collections, math, statistics

DUPLICATE = 50      # stessa catena entro questa distanza: un negozio solo (nodo + edificio)
SAME_STORE = 300    # OSM e ATP parlano dello stesso negozio
CONFLICT = 40       # due insegne "nello stesso punto"
MAX_MEDIAN = 100    # il raggio dell'app è di 150 m
MATCH = 1000        # oltre, i due punti non sono lo stesso negozio messo male
MIN_MATCHES = 10    # con meno confronti lo scarto mediano non dice niente

Conflict = collections.namedtuple('Conflict', 'osm_id official_id osm official meters')
Merged = collections.namedtuple('Merged', 'points added replaced doubtful imprecise')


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


def dedupe(points, limit=DUPLICATE):
    grid, kept = Grid(), []
    for p in sorted(points, key=lambda p: p[:2]):
        if grid.nearest(p)[0] >= limit:
            grid.add(p)
            kept.append(p)
    return kept


def merge(osm, official, groups, trusted_since):
    """[osm] e [official]: id → punti; [trusted_since]: data ISO, da lì le modifiche OSM si tengono."""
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
                    (doubtful if p[2]['@date'] >= trusted_since else replaced).append(Conflict(k, other, p, q, d))
    dropped = {id(c.osm) for c in replaced}

    points, added = {}, collections.Counter()
    for k in set(osm) | set(good):
        base = dedupe([p for p in osm.get(k, ()) if id(p) not in dropped])
        points[k] = base + missing.get(k, [])
        added[k] = len(missing.get(k, []))
    return Merged(points, added, replaced, doubtful, imprecise)
