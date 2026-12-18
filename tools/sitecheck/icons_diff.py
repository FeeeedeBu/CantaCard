# Confronta due stati delle icone dei negozi (icons-state.json scritto da icons.py) e scrive il
# riepilogo delle differenze per la pull request del workflow "Icone dei negozi".
# Uso: python icons_diff.py vecchio.json nuovo.json ../../catalog/stores.json riepilogo.md
# Stampa il numero di differenze che meritano una PR (0 = nessuna): icone sparite o trovate, icone
# passate a un'altra fascia di misura, colore calcolato cambiato, voci aggiunte o tolte. Un'immagine
# cambiata con la stessa misura e lo stesso colore si elenca ma da sola non apre la PR (alcuni siti
# ricodificano le immagini). I siti che non rispondono ad Actions non contano come differenze.
import json, sys

from icons import NEUTRAL, hue_bin


def load(path):
    try:
        return json.load(open(path, encoding='utf-8'))
    except (OSError, ValueError):
        return {}


def size_class(st):
    if not st or 'w' not in st:
        return 'nessuna'
    side = min(st['w'], st['h'])
    return 'almeno 96 px' if side >= 96 else '32–95 px' if side >= 32 else 'sotto 32 px'


RANK = {'nessuna': 0, 'sotto 32 px': 1, '32–95 px': 2, 'almeno 96 px': 3}


def describe(st):
    if not st or 'w' not in st:
        return 'nessuna icona'
    color = st.get('color') or 'senza colore'
    return f"{st['w']}×{st['h']} ({st.get('source', '?')}), colore {color}"


def main():
    old, new = load(sys.argv[1]), load(sys.argv[2])
    stores = {s['id']: s for s in json.load(open(sys.argv[3], encoding='utf-8'))['stores']}
    name = lambda sid: stores.get(sid, {}).get('name', sid)
    groups = {k: [] for k in ('lost', 'smaller', 'found', 'larger', 'color', 'added', 'removed', 'image', 'unreachable')}
    for sid in sorted(set(old) | set(new), key=lambda s: name(s).lower()):
        o, n = old.get(sid), new.get(sid)
        if n is None:
            groups['removed'].append(f'- **{name(sid)}** (`{sid}`)')
            continue
        if n.get('unreachable'):
            groups['unreachable'].append(f'- **{name(sid)}** (`{sid}`)')
            continue
        line = f'- **{name(sid)}** (`{sid}`): {describe(o)} → {describe(n)}'
        if o is None or (o.get('unreachable') and 'w' not in o and 'none' not in o):
            groups['added'].append(f'- **{name(sid)}** (`{sid}`): {describe(n)}')
            continue
        co, cn = size_class(o), size_class(n)
        if co != cn:
            if cn == 'nessuna':
                groups['lost'].append(line)
            elif co == 'nessuna':
                groups['found'].append(line)
            elif RANK[cn] < RANK[co]:
                groups['smaller'].append(line)
            else:
                groups['larger'].append(line)
            continue
        if 'w' not in n:
            continue
        ao, an = o.get('color'), n.get('color')
        if ao != an and (hue_bin(ao) != hue_bin(an) or (ao is None) != (an is None)):
            catalog = (stores.get(sid, {}).get('color') or '').upper()
            note = ' (catalogo in grigio neutro)' if catalog == NEUTRAL else f' (catalogo `{catalog}`)'
            groups['color'].append(line + note)
        elif o.get('sha') != n.get('sha'):
            groups['image'].append(line)
    titles = [
        ('lost', 'Icona sparita (l\'app non trova più niente: controllare il sito o il campo "icon")'),
        ('smaller', 'Icona più piccola'),
        ('color', 'Colore calcolato dall\'icona cambiato (forse un logo nuovo: valutare il colore del catalogo)'),
        ('found', 'Icona trovata dove prima non c\'era'),
        ('larger', 'Icona più grande'),
        ('added', 'Voci nuove nel catalogo'),
        ('removed', 'Voci tolte dal catalogo'),
        ('image', 'Immagine cambiata, stessa misura e colore'),
        ('unreachable', 'Sito che non ha risposto ad Actions (stato precedente tenuto)'),
    ]
    count = sum(len(groups[k]) for k in ('lost', 'smaller', 'color', 'found', 'larger', 'added', 'removed'))
    out = [f'**{count} differenze** rispetto al controllo precedente.\n']
    for key, title in titles:
        if groups[key]:
            out.append(f'### {title} ({len(groups[key])})\n')
            out.extend(groups[key])
            out.append('')
    open(sys.argv[4], 'w', encoding='utf-8').write('\n'.join(out) + '\n')
    print(count)


if __name__ == '__main__':
    main()
