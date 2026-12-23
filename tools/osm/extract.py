# Estrae da un .osm.pbf negozi, distributori, cinema e ristorazione con nome o marchio, più farmacie e biblioteche
# (anche senza nome: servono alle voci del catalogo con "places", es. la tessera sanitaria).
# Due passate: 1) oggetti con i tag giusti (per le aree solo il primo nodo), 2) coordinate di quei nodi.
import sys, csv, osmium
src, out = sys.argv[1], sys.argv[2]
FIELDS = ['brand', 'brand:wikidata', 'name', 'shop', 'amenity', 'addr:postcode', 'addr:city']
AMENITIES = ('fuel', 'cinema', 'restaurant', 'fast_food', 'cafe', 'bar')
CATEGORIES = ('pharmacy', 'library')
def wanted(tags):
    if tags.get('amenity') in CATEGORIES: return True
    if not ('brand' in tags or 'name' in tags): return False
    return 'shop' in tags or tags.get('amenity') in AMENITIES
rows, need = [], {}
for o in osmium.FileProcessor(src).with_filter(osmium.filter.KeyFilter('shop', 'amenity')):
    if not wanted(o.tags): continue
    t = {k: o.tags.get(k, '') for k in FIELDS}
    t['@date'] = f'{o.timestamp:%Y-%m-%d}'  # ultima modifica: match.py si fida delle correzioni recenti
    if o.is_node():
        rows.append(['n', o.id, o.location.lat, o.location.lon, t])
    elif o.is_way() and len(o.nodes):
        ref = o.nodes[0].ref
        need[ref] = None
        rows.append(['w', o.id, ref, None, t])
    else:
        rows.append(['r', o.id, None, None, t])
print('oggetti', len(rows), 'nodi da cercare', len(need), file=sys.stderr)
for n in osmium.FileProcessor(src, osmium.osm.NODE).with_filter(osmium.filter.IdFilter(list(need))):
    if n.id in need: need[n.id] = (n.location.lat, n.location.lon)
with open(out, 'w', newline='', encoding='utf-8') as f:
    w = csv.writer(f, delimiter='\t')
    w.writerow(['@type', '@id', '@lat', '@lon', '@date'] + FIELDS)
    for typ, oid, a, b, t in rows:
        if typ == 'w':
            ll = need.get(a)
            if not ll: continue
            a, b = ll
        if a is None: continue  # relazioni: rare, saltate
        w.writerow([typ, oid, f'{a:.6f}', f'{b:.6f}', t['@date']] + [t[k].replace('\t', ' ') for k in FIELDS])
