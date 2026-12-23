# CantaCard per iPhone

App nativa in Swift e SwiftUI, senza librerie esterne, con i comandi in Liquid Glass su iOS 26 (funziona da iOS 17).
Catalogo dei negozi, formato dei dati e backup sono gli stessi dell'app Android: un backup fatto su un
telefono si ripristina sull'altro.

## Cosa c'è

Lista con ricerca, etichette e preferite; codice a tutto schermo con luminosità al massimo; aggiunta con
fotocamera, da una foto o a mano; scadenza e note; archivio e cestino; backup e ripristino.

Non ancora: inglese, icone dei negozi e foto scattate dall'iPhone (quelle arrivate da un backup Android si
vedono), sincronizzazione, tessere vicine, widget, importazione da Catima, condivisione.

## Compilare

- **Senza Mac**: il workflow `iOS` di GitHub Actions fa i test sul simulatore (artefatto `prove`, con le
  schermate) e produce `CantaCard.ipa`, non firmato (artefatto `CantaCard-ipa`). Si installa da Windows con Sideloadly o AltStore e un
  Apple ID; con un account gratuito va rinnovato ogni 7 giorni.
- **Con un Mac**: `brew install xcodegen`, poi `xcodegen generate` in questa cartella e si apre `CantaCard.xcodeproj` (Xcode 26).

I formati si cambiano insieme all'app Android: `Dati/CardJson.swift` e `Dati/BackupFormat.swift` seguono i file
Kotlin con lo stesso nome, e i test leggono gli stessi file di `app/src/test/resources/compat`.
