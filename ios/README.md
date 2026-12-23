# CantaCard per iPhone

App nativa in Swift e SwiftUI, senza librerie esterne, con i comandi in Liquid Glass su iOS 26 (funziona da iOS 17).
Catalogo dei negozi, formato dei dati e backup sono gli stessi dell'app Android: un backup fatto su un
telefono si ripristina sull'altro.

## Cosa c'è

Lista con ricerca, etichette e preferite; codice a tutto schermo con luminosità al massimo; aggiunta con
fotocamera, da una foto o a mano; scadenza e note; archivio e cestino; backup e ripristino.

- **Loghi dei negozi**: scaricati dal sito di ogni negozio e tenuti sul telefono, mai inclusi nell'app; si spengono dalle impostazioni.
- **Tessere vicine**: le stesse regole e lo stesso `places.txt` di Android. La posizione si chiede solo toccando
  "Attiva" (o dalle impostazioni) e si legge solo con l'app aperta.
- **Widget** "Tessere preferite" e "Tessera". L'app copia nome, colore e logo (mai il numero) in un App Group.
  Se chi rifirma l'`.ipa` toglie il gruppo, i widget non vedono le tessere e le impostazioni lo dicono.

Non ancora: inglese, foto della tessera scattate dall'iPhone (quelle arrivate da un backup Android si
vedono), aggiornamento del catalogo, sincronizzazione, importazione da Catima, condivisione.

## Compilare

- **Senza Mac**: il workflow `iOS` di GitHub Actions fa i test sul simulatore (artefatti `prove-…`, con le
  schermate) e produce `CantaCard.ipa`, da firmare (artefatto `CantaCard-ipa`). Si installa da Windows con Sideloadly o AltStore e un
  Apple ID; con un account gratuito va rinnovato ogni 7 giorni.
- **Con un Mac**: `brew install xcodegen`, poi `xcodegen generate` in questa cartella e si apre `CantaCard.xcodeproj` (Xcode 26).

I formati si cambiano insieme all'app Android: `Dati/CardJson.swift` e `Dati/BackupFormat.swift` seguono i file
Kotlin con lo stesso nome, e i test leggono gli stessi file di `app/src/test/resources/compat`.
