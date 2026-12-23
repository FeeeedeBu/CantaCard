# Test delle regole di atp.py e merge.py, con negozi inventati e senza rete.
# Uso: python -m unittest discover -s tools/osm
import http.server, io, json, threading, unittest, zipfile
from unittest import mock

import atp
from merge import check_towns, dedupe, merge, rounded, shared_positions, street_words, town_keys, town_places

LAT, LON = 45.0, 9.0
OLD, NEW = {'@date': '2023-06-14', 'confirmed': True}, {'@date': '2026-12-01'}  # riga OSM o ATP
SINCE = '2025-12-23'
GROUPS = [{'alfa', 'beta', 'gamma'}]


def at(north, east=0, row=None):
    """Punto a tanti metri a nord e a est."""
    return (LAT + north / 110_574, LON + east / (111_320 * 0.70711), row or OLD)


def places(result, k):
    return [p[:2] for p in result.points.get(k, [])]


class MergeTest(unittest.TestCase):
    def test_same_store_keeps_osm_position(self):
        r = merge({'alfa': [at(0)]}, {'alfa': [at(200)]}, GROUPS, SINCE)
        self.assertEqual([at(0)[:2]], places(r, 'alfa'))
        self.assertEqual(0, r.added['alfa'])

    def test_missing_store_is_added(self):
        r = merge({'alfa': [at(0)]}, {'alfa': [at(500), at(510)], 'delta': [at(0)]}, GROUPS, SINCE)
        self.assertEqual([at(0)[:2], at(500)[:2]], places(r, 'alfa'))
        self.assertEqual([at(0)[:2]], places(r, 'delta'))

    def test_changed_sign_is_replaced(self):
        r = merge({'alfa': [at(0), at(3000)]}, {'beta': [at(16)]}, GROUPS, SINCE)
        self.assertEqual([at(3000)[:2]], places(r, 'alfa'))
        self.assertEqual([at(16)[:2]], places(r, 'beta'))
        self.assertEqual([('alfa', 'beta')], [(c.osm_id, c.official_id) for c in r.replaced])

    def test_node_and_building_are_both_replaced(self):
        r = merge({'alfa': [at(0), at(10)]}, {'beta': [at(16)]}, GROUPS, SINCE)
        self.assertEqual([], places(r, 'alfa'))

    def test_recent_osm_edit_is_kept(self):
        r = merge({'alfa': [at(0, row=NEW)]}, {'beta': [at(16)]}, GROUPS, SINCE)
        self.assertEqual([at(0)[:2]], places(r, 'alfa'))
        self.assertEqual([at(16)[:2]], places(r, 'beta'))
        self.assertEqual(1, len(r.doubtful))

    def test_unconfirmed_position_changes_no_sign(self):
        r = merge({'alfa': [at(0)]}, {'beta': [at(16, row={'confirmed': None})]}, GROUPS, SINCE)
        self.assertEqual([1, 1], [len(places(r, k)) for k in ('alfa', 'beta')])
        self.assertEqual(1, len(r.doubtful))

    def test_not_replaced_when_confirmed_far_or_other_group(self):
        confirmed = merge({'alfa': [at(0)]}, {'alfa': [at(20)], 'beta': [at(16)]}, GROUPS, SINCE)
        self.assertEqual(1, len(places(confirmed, 'alfa')))
        far = merge({'alfa': [at(0)]}, {'beta': [at(60)]}, GROUPS, SINCE)
        self.assertEqual(1, len(places(far, 'alfa')))
        other = merge({'alfa': [at(0)]}, {'delta': [at(5)]}, GROUPS, SINCE)
        self.assertEqual(1, len(places(other, 'alfa')))
        known = merge({'alfa': [at(0)], 'beta': [at(50)]}, {'beta': [at(16)]}, GROUPS, SINCE)
        self.assertEqual(1, len(places(known, 'alfa')))

    def test_imprecise_chain_is_ignored(self):
        osm = {'alfa': [at(i * 5000) for i in range(12)]}
        r = merge(osm, {'alfa': [at(i * 5000 + 180) for i in range(12)] + [at(900_00, 3000)]}, GROUPS, SINCE)
        self.assertEqual(12, len(places(r, 'alfa')))
        self.assertAlmostEqual(180, r.imprecise['alfa'], delta=1)

    def test_closed_store_is_removed(self):
        known = [at(i * 5000) for i in range(20)]
        r = merge({'alfa': known + [at(-20_000), at(-30_000, row=NEW)]}, {'alfa': known}, GROUPS, SINCE, '2023-12-24')
        self.assertEqual([at(-20_000)[:2]], [p[:2] for p in r.closed['alfa']])
        self.assertEqual(21, len(places(r, 'alfa')))

    def test_possibly_misplaced_store_is_kept(self):
        known, date = [at(i * 5000) for i in range(20)], '2023-12-24'
        osm = {'alfa': known + [at(-20_000)]}
        r = merge(osm, {'alfa': known + [at(-23_000)]}, GROUPS, SINCE, date)  # ufficiale senza coppia a 3 km
        self.assertEqual([], r.closed['alfa'])
        r = merge(osm, {'alfa': known}, GROUPS, SINCE, date, {'alfa': [at(-26_000)[:2]]})  # scartato, stesso comune
        self.assertEqual([], r.closed['alfa'])
        r = merge(osm, {'alfa': known + [at(-23_000)], 'beta': [at(-20_010)]}, GROUPS, SINCE, date)  # altra insegna
        self.assertEqual(1, len(r.closed['alfa']) + len(r.replaced))

    def test_town_places(self):
        refs = [('osm', 1, 2, ('20100', 'prova')), ('osm', 3, 4, ('20100', 'altrove'))]
        self.assertEqual([(1, 2)], town_places(('20100', 'prova'), refs))
        self.assertEqual([(1, 2), (3, 4)], town_places(('20100', 'ignoto'), refs))
        self.assertEqual([], town_places(('', ''), refs))

    def test_incomplete_list_removes_nothing(self):
        osm = [at(i * 5000) for i in range(20)]
        r = merge({'alfa': osm}, {'alfa': osm[:15]}, GROUPS, SINCE, '2023-12-24')
        self.assertEqual(20, len(places(r, 'alfa')))
        r = merge({'alfa': osm[:5]}, {'alfa': osm[:4]}, GROUPS, SINCE, '2023-12-24')  # troppo pochi per giudicare
        self.assertEqual(5, len(places(r, 'alfa')))

    def test_town_keys(self):
        self.assertEqual(('00100', 'roma'), town_keys('', '', 'VIA CORNELIA 154, 00100 ROMA'))
        self.assertEqual(('', 'forli'), town_keys('', "Forlì (FC)", 'Via Prova 3'))
        self.assertEqual(('', ''), town_keys('123', '', 'Via Prova 12345'))

    def test_check_towns(self):
        near = [('osm', *at(i * 100)[:2], ('20100', 'prova')) for i in range(3)]
        far = [('osm', *at(300_000)[:2], ('99999', 'altrove'))] * 3
        stores = [('alfa', *at(500)[:2], ('20100', 'prova')),         # giusto
                  ('alfa', *at(300_000)[:2], ('20100', 'prova')),     # nel posto sbagliato
                  ('alfa', *at(500)[:2], ('99999', 'prova')),         # sbagliato solo il CAP
                  ('alfa', *at(500)[:2], ('99999', 'prova centro')),  # comune con il quartiere
                  ('alfa', *at(300_000)[:2], ('12345', 'ignoto')),    # sconosciuti: non si giudica
                  ('alfa', *at(30_000)[:2], ('20100', 'ignoto')),     # CAP che copre una zona larga
                  ('alfa', *at(100_000)[:2], ('20100', '')),          # solo il CAP, troppo lontano
                  ('alfa', *at(300_000)[:2], ('', ''))]
        self.assertEqual([True, False, True, True, None, None, False, None], check_towns(stores, near + far))

    def test_shared_positions(self):
        def here(source, *addresses):
            return [(source, LAT, LON, street_words(a, 'Prova')) for a in addresses]
        fallback = here('alfa', 'Via Verdi 3, Prova', 'Via Rossini 34, Prova', 'Via Puccini 1/r, Prova')
        same = here('beta', 'Piazza Fiume snc, Prova', 'Piazza Fiume, Prova', 'P.zza Fiume 3, Prova', 'Via Verdi 1, 00100 PROVA')
        self.assertEqual({0, 1, 2}, shared_positions(fallback + same))

    def test_rounded(self):
        self.assertTrue(rounded(45.65, 8.1))
        self.assertFalse(rounded(45.65, 8.183))

    def test_dedupe(self):
        self.assertEqual(2, len(dedupe([at(0), at(30), at(100)])))


class AtpTest(unittest.TestCase):
    def feature(self, lon=9.0, lat=45.0, **p):
        p = {k.replace('__', ':'): v for k, v in p.items()}
        return json.dumps({'type': 'Feature', 'properties': p, 'geometry': {'type': 'Point', 'coordinates': [lon, lat]}}).encode() + b','

    def test_stores(self):
        lines = [b'{"type":"FeatureCollection","features":[',
                 self.feature(addr__country='IT', brand='Alfa', addr__street_address='Via Roma 1', addr__city='Prova'),
                 self.feature(addr__country='FR', brand='Alfa'), self.feature(brand='Alfa'),
                 self.feature(addr__country='IT', end_date='2020-01-01'), self.feature(lon=0, lat=0, addr__country='IT'),
                 b'{"type":"Feature","properties":{"addr:country":"IT"},"geometry":null}', b']}']
        self.assertEqual([(45.0, 9.0, 'Alfa', '', 'Via Roma 1, Prova', '', 'Prova')], atp.stores(lines, 'alfa'))
        self.assertEqual(2, len(atp.stores(lines, 'alfa_it')))

    def test_broken_spider_uses_older_run(self):
        full, half, empty = [1] * 10, [1] * 4, []
        self.assertEqual(0, atp.choose([full, full]))
        self.assertEqual(0, atp.choose([full, empty]))
        self.assertEqual(1, atp.choose([empty, full, full]))
        self.assertEqual(1, atp.choose([half, full, full]))
        self.assertEqual(2, atp.choose([empty, empty, full]))

    def test_server_that_ignores_range(self):
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, 'w', zipfile.ZIP_DEFLATED) as z:
            z.writestr('output/alfa_it.geojson', 'prova ' * 5000)
        content, requests = buf.getvalue(), []

        class Handler(http.server.BaseHTTPRequestHandler):
            def do_GET(self):
                requests.append(self.path)
                partial = self.path == '/zip' and len(requests) % 2 == 0  # una risposta su due ignora Range
                a, b = map(int, self.headers['Range'][6:].split('-'))
                body = content[a:b + 1] if partial else content
                self.send_response(206 if partial else 200)
                self.send_header('Content-Length', str(len(body)))
                self.end_headers()
                try:
                    self.wfile.write(body)
                except OSError:
                    pass

            def log_message(self, *args):
                pass

        server = http.server.ThreadingHTTPServer(('127.0.0.1', 0), Handler)
        threading.Thread(target=server.serve_forever, daemon=True).start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        base = f'http://127.0.0.1:{server.server_port}'
        with mock.patch('time.sleep'), mock.patch.dict('os.environ', {'no_proxy': '127.0.0.1'}):
            info = zipfile.ZipFile(io.BufferedReader(atp.RemoteFile(base + '/zip', len(content)))).infolist()[0]
            self.assertEqual(b'prova ' * 5000, atp.member(base + '/zip', len(content), info))
            with self.assertRaises(OSError):
                atp.get(base + '/mai', 0, 10, tries=3)


if __name__ == '__main__':
    unittest.main()
