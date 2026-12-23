# CantaCard

App Android ultra leggera per le tessere fedeltà: mostra a schermo il codice (barcode/QR) da far
leggere in cassa. Alternativa minimale a Stocard (diventata pesante dopo l'acquisizione da parte di
Klarna e che spesso chiede aggiornamenti proprio alla cassa).

## Principi (non negoziabili)

- **Offline-first**: mostrare una tessera non deve MAI richiedere rete, login o aggiornamenti.
- **Avvio istantaneo, APK minimo**: R8/minify + shrinkResources attivi, dipendenze ridotte al minimo.
  Ogni nuova dipendenza va giustificata col suo peso sull'APK; si preferiscono le API del framework.
- **Nessun backend proprio**, nessun account, nessuna analytics, nessuna pubblicità.
- **Nessun logo di marchi incluso nell'APK** (le icone dei negozi si scaricano a runtime dai siti dei
  negozi e restano solo in locale: alla scelta del negozio e, dal 12/12/2026 per scelta dell'utente,
  per i loghi della scelta del negozio, spegnibili nelle impostazioni).

## Stato

- Fase 1 (scheletro + modello dati) completata: APK release 1,13 MB.
- Fase 2 (visualizzazione) completata: `ShowCardActivity` con codice ZXing a scala intera e quiet
  zone, luminosità massima, schermo acceso, preferita ed eliminazione. APK release 1,25 MB.
- Fase 3 (aggiunta/scansione + modifica) completata: `EditCardActivity` (aggiungi e modifica),
  `scan.ScanActivity` (CameraX + ZXing, torcia, permesso chiesto solo lì), lettura da foto via
  Photo Picker. APK release 2,0 MB (CameraX è la parte più pesante del dex).
- Fase 4 (catalogo) completata: `catalog/stores.json` (53 catene; ampliato a 81 con catene regionali, versione 3; a 95 nella versione 4; 96 nella versione 6; 100 nella versione 7; 101 nella versione 8; 102 nella versione 9; 146 nella versione 10; 154 voci nella versione 11, con 8 "Altre tessere"; versione 12 con il dominio di Sisa corretto; versione 13 con 11 loghi più grandi; versione 14 con 5 loghi da siti Shopify; 156 voci nella versione 15, con Giorgelle e Sorelle Ramonda; 157 nella versione 16, con Nuna Lie; versione 17 con 19 loghi più nitidi, 8 in SVG; 158 nella versione 18, con Dpiù; versione 19 con il sito di Dpiù; versione 20 con Dpiù blu; 240 nella versione 21, con 82 catene dalla lista di Klarna; versione 22 con 7 loghi più grandi; 239 nella versione 23, con Limoni alias di Douglas; versione 24 con 20 colori dal logo; 240 nella versione 25, con Rinascimento; 268 nella versione 26, con 28 catene dai marchi OSM, NSI e Wikidata), `StorePickerActivity` con ricerca
  e "Altro negozio", negozio nel modulo (cambiabile), aggiornamento da GitHub. APK release 2,06 MB.
- Fase 5 (immagini) completata: icona dal sito scaricata da sola alla scelta del negozio (+ "Aggiorna
  icona"), foto della tessera (`scan.PhotoActivity`) e galleria con ritaglio (`ui.edit.CropDialog`),
  immagine condivisa da altre app (`ShareImageActivity`, legge anche il codice), scelta del colore.
  APK release 2,16 MB (+100 KB: soprattutto ImageCapture di CameraX).
- Fase 6 (backup) completata: `data.Backup` + `data.BackupFormat` (zip via SAF con `cantacard.json` + `images/<id>.webp`), menu ⋮ della lista ("Esporta backup", "Ripristina backup") e "Hai un backup? Ripristinalo" nella lista vuota; al ripristino `RestoreDialog` chiede "Aggiungi alle attuali" o "Sostituisci tutte". APK release 2,18 MB.
- Fase 6b (sincronizzazione) completata: `data.Sync` (file scelto con il SAF, permesso persistente, all'apertura e 2 s dopo ogni modifica, file riscritto solo se cambia), `data.SyncMerge` (regole, testate), cancellate in `cards.json` (`"deleted"`, tenute un anno), zip in comune con il backup (`data.BackupZip`), `ui.list.SyncDialog`. APK release 2,20 MB.
- Fase 7 (accesso rapido) completata: scorciatoie dinamiche (`shortcuts.CardShortcuts`), "Aggiungi alla schermata Home" nella schermata della tessera, widget "Tessere preferite" e "Tessera" (`widget.Widgets`, `widget.CardWidgetConfigActivity`), tessere disegnate come bitmap (`image.CardBitmaps`), aggiornati da `QuickAccess` solo quando cambia qualcosa di visibile. APK release 2,21 MB. Tutte le fasi previste sono fatte.
- Aggiornamento dell'app (13/11/2026): `update.AppUpdater` controlla GitHub Releases a ogni avvio e, se c'è una versione più nuova, mostra in cima alla lista la riga "Nuova versione disponibile" (`ui.list.UpdateRow`, sempre visibile, non chiudibile); toccandola si apre nel browser il link diretto dell'APK. La v0.1.2 lo installava dall'app con il `PackageInstaller`, ma Play Protect la segnalava come dannosa: dalla 0.1.3 l'app non installa più niente. Provato sull'emulatore: riga e apertura di Chrome sul link giusto (il download in Chrome no, era fermo alla prima configurazione). APK release 2,21 MB.
- Versione 0.2.0 (16/11/2026, richiesta dell'utente): nuova grafica del modulo di aggiunta/modifica
  (intestazione verde con l'anteprima della tessera a cavallo del bordo, sezioni in riquadri
  arrotondati `ui.edit.FormSection`, campi pieni `FormTextField`, formati come pillole, "Salva" grande
  in basso); foto del retro, scadenza (calendario Material 3), etichette, archivio e ordine
  personalizzato (vedi "Modello dati"); avviso "Scade tra N giorni" sulle tessere entro 30 giorni;
  scorrimento tra le tessere in `ShowCardActivity` (`HorizontalPager`, stesso ordine della lista,
  fissato all'apertura); codice a barre ruotato di 90° ("Ruota il codice"); menu ⋮ nella tessera
  (Aggiungi a Home, Archivia, Elimina); riquadro "Tessere" nelle impostazioni rapide
  (`CardTileService`, apre la prima tessera, con il telefono bloccato chiede lo sblocco);
  importazione da Catima (`data.CatimaCsv` + `data.CatimaImport`, zip o CSV, riusa il ripristino in
  modalità "Aggiungi"); "Segnala un problema" (issue GitHub precompilata con versione, Android e
  modello, inviata solo dall'utente); traduzione inglese (`values-en`, l'italiano resta la lingua
  predefinita); test di compatibilità dei dati (`DataCompatibilityTest`, file in
  `src/test/resources/compat/`); `ETag` nel controllo aggiornamenti (`update.UpdateCache`).
  APK release 2,37 MB (+156 KB). **Stocard**: importazione non fatta, serve un file esportato vero
  per conoscerne il formato.
- Sottotitolo della lista (19/11/2026, richiesta dell'utente): al posto di "sempre offline", con la
  sincronizzazione attiva "N tessere · salvate oggi/ieri alle HH:MM" (o "il 17 nov alle …"; ultima
  sincronizzazione riuscita), altrimenti il link "Fai il backup delle tessere"; tutti e due aprono
  `SyncDialog`, che da spento si intitola "Backup e sincronizzazione". Stato letto in
  `HeaderSubtitle` (non in `MainActivity`), così `Sync` resta creato in background da `onStart`.
  Provato sull'emulatore (link, finestra, "salvate oggi alle …" dopo aver creato il file). Uscito
  nella **0.2.1** (20/11/2026, pre-release). APK release 2,37 MB.
- Impostazioni e ordinamento (27/11/2026, richiesta dell'utente, uscito nella **0.3.0**, pre-release):
  `SettingsActivity` (`ui.settings.SettingsScreen`, riquadri `FormSection` con un'icona per riga)
  dal menu ⋮ della lista, che ora ha solo Ordina, Riordina e Impostazioni (con icone). Dentro:
  ordine delle preferite e delle altre, riordino a mano, sincronizzazione, esporta/ripristina
  backup, importa da Catima, "Segnala un problema", versione e link al codice. Comandi di backup e
  sincronizzazione in comune tra lista e impostazioni in `BackupActions` (`rememberBackupActions`,
  `RestorePrompt`, `SyncSettingsDialog`). Ordine **separato** per preferite e altre; con
  "Personalizzato" una tessera si sposta **tenendola premuta nella griglia della lista**
  (`ui.list.GridReorder`, senza librerie; solo senza ricerca né filtri, solo nel suo gruppo).
  Provato sull'emulatore (menu, impostazioni, dialogo, trascinamento, ordine dopo il riavvio, tocco
  che apre ancora la tessera). APK release 2,39 MB (+20 KB).
- Tessere vicine (07/12/2026, richiesta dell'utente, uscito nella **0.4.0** (07/12/2026, pre-release,
  prima release fatta da GitHub Actions), **mai provata sul telefono**, provata dai test
  sull'emulatore dal 18/12/2026 (`nearby.NearbyRowTest`, posizione inventata); primo
  `places/places.txt` del 07/12/2026 su `main`, 33.850 negozi delle 99 catene allora nel catalogo
  (Top Supermercati arriva col prossimo file)):
  riga "Qui vicino" sopra la lista con le tessere dei negozi in cui ci si trova, unendo due fonti:
  **A** punti vendita di OpenStreetMap delle catene del catalogo (`places/places.txt`, ~31.600
  negozi, 750 KB, ~240 KB compresso; misurati il 07/12/2026 con `tools/osm`, report in
  `tools/osm/report.md`) e **C** luoghi in cui l'utente ha aperto ogni tessera (`Card.places`).
  Codice in `nearby/` (`Nearby`, `NearbyQuery`, `Locator`, `StorePlaces`,
  `StorePlacesRepository`) e `data.LearnedPlaces`; sezione "Tessere vicine" nelle impostazioni, con un interruttore per A e uno per C.
  Build e test girano su GitHub Actions (`.github/workflows/build.yml`) perché la sessione cloud
  non ha l'SDK Android. APK release 2,42 MB (`CantaCard-0.4.0.apk`, 2.415.352 byte, firmato su
  Actions: non confrontabile al byte con le misure fatte su Windows).
- Sito (06/12/2026, richiesta dell'utente): pagina di presentazione in `docs/` (`index.html` con CSS
  e JS inline, `logo.svg` = `ic_logo` convertito, `.nojekyll`), servita da GitHub Pages
  su https://loller111.github.io/CantaCard/, pubblicata dal workflow `.github/workflows/pages.yml`
  (Source "GitHub Actions" in Settings → Pages; parte a ogni push su main che tocca `docs/`). Niente librerie, font esterni o analytics (dal 19/12/2026, richiesta dell'utente, il nome "CantaCard" in alto e nei telefoni disegnati usa Baloo 2 Bold, lo stesso file dell'app servito da `docs/fonts/` con la licenza OFL, classe `title-font`); tema scuro
  automatico. Dal 09/12/2026 (richiesta dell'utente) **il sito non offre più il download dell'APK**
  (tolti pulsanti, passi d'installazione, script che leggeva `api.github.com`, nota su Obtainium e link
  "Tutte le versioni"): i pulsanti "Diventa un tester" portano alla sezione `#installa`/`#install`
  "Provala su Google Play", con i passi per il **test chiuso** (scrivere a `cantacard.app@gmail.com`
  per entrare nell'elenco email "Tester", poi il link di partecipazione
  `https://play.google.com/apps/testing/io.github.loller111.cantacard`, che funziona solo per chi è
  nell'elenco). Quando l'app sarà in produzione, sostituire con il link alla scheda del Play. Telefoni disegnati in HTML/CSS con negozi generici (nessun marchio), tessere col logo grande in alto al centro come nell'app (aggiornato il 08/12/2026, con Tessere vicine, permesso di posizione e attribuzione OpenStreetMap nel piè di pagina; il 09/12/2026 riga "Qui vicino" nel telefono della lista, "oltre 100 catene").
  Versione inglese in `docs/en/index.html` (stessa struttura e stesso CSS, link "English"/"Italiano"
  in alto e `hreflang`): **ogni modifica alla pagina va fatta in tutte e due le lingue**.
  Informativa sulla privacy (08/12/2026, per Google Play): `docs/privacy.html` e
  `docs/en/privacy.html`, linkate dal piè di pagina del sito e dalla riga "Informativa sulla privacy"
  delle impostazioni dell'app (`R.string.privacy_url`, diverso per lingua). **Va aggiornata a ogni
  nuova connessione di rete, permesso o dato salvato** (e così il modulo "Sicurezza dei dati" del Play).
  Indicizzazione su Google (11/12/2026, richiesta dell'utente): proprietà "Prefisso URL"
  `https://loller111.github.io/CantaCard/` in Search Console, verificata col meta
  `google-site-verification` in `docs/index.html` (**non toglierlo**, altrimenti la proprietà
  decade); `link rel="canonical"` in home e privacy (IT/EN) e `docs/sitemap.xml` (con `hreflang`) da
  inviare in Search Console: **aggiungere lì ogni nuova pagina pubblica**. `docs/t/` resta `noindex`
  e fuori dalla sitemap. Niente `robots.txt`: Google lo legge solo nella radice di
  `loller111.github.io`, che non è questo repo.
  Proprietà verificata e sitemap inviata l'11/12/2026 (detto dall'utente).
  **Grafica delle feste sul sito** (14/12/2026, richiesta dell'utente): stesse date dell'app (8 dicembre
  - 6 gennaio, data del browser), accesa da uno script in fondo a `docs/index.html` e
  `docs/en/index.html` (classe `festive` su `<html>`): logo col cappello nell'intestazione e nel
  telefono della lista (`docs/festive/logo.svg`), i sei cappelli dell'app sulle tessere dei telefoni
  (`docs/festive/hat-1..6.webp`, ~52 KB, scaricati solo nel periodo), neve in un `canvas` dietro il testo
  dell'intestazione (senza tocchi, ferma con "riduci animazioni"). Fuori periodo la pagina è identica e
  non scarica niente in più. Non in `docs/t/`, nella radice di `loller111.github.io` né nella favicon
  (Google la tiene in cache per settimane). Testo per Google e informativa invariati.
  **Sito nella radice** (14/12/2026, richiesta dell'utente: nei risultati Google il sito compariva come
  "GitHub Pages documentation" col globo, perché nome del sito e favicon Google li prende dalla radice
  dell'host, mai da una sottocartella): repo `LoLler111/loller111.github.io` (creato dalla sessione cloud, reso pubblico dall'utente, Pages dal branch `main`, cartella
  radice; online dal 14/12/2026) con una pagina che ha i dati strutturati `WebSite` `"name": "CantaCard"`, le icone
  (`favicon.ico`, `icon.svg`, `icon-192.png`, `apple-touch-icon.png`, dal logo su fondo `#0F766E`), i
  link al sito IT/EN e `robots.txt` con le due sitemap. La radice resta di CantaCard (scelta dell'utente, anche se in futuro ci saranno altre app: nome e icona valgono per tutto l'host); la sottopagina indicizzata `/apps/` elenca le app e dove scaricarle (sitemap della radice). Proprietà Search Console `https://loller111.github.io/` verificata col meta `google-site-verification` nella pagina della radice (14/12/2026, **non toglierlo**) e sitemap della radice inviata (14/12/2026, detto dall'utente). È anche il posto per un futuro
  `/.well-known/assetlinks.json`.
- Google Play (08/12/2026, richiesta dell'utente, **in corso**): account sviluppatore personale
  `LoLler111` (non commerciante, email pubblica `cantacard.app@gmail.com`; Google mostra
  pubblicamente nome legale e paese, accettato dall'utente), identità verificata (confermato dall'utente il 09/12/2026).
  Varianti `github` e `play` (stesso `applicationId`, stessa firma; la `play` senza il controllo
  aggiornamenti, `BuildConfig.UPDATE_CHECK`), AAB dal workflow Release (artifact
  `CantaCard-<versione>-play`), privacy policy, testi della scheda e grafica in `play/` (procedura,
  risposte ai questionari e "Sicurezza dei dati: nessun dato raccolto" in `play/README.md`).
  Al 09/12/2026 (detto dall'utente): app creata nella Console e scheda completata; 0.4.4 (15)
  pubblicata nei **test interni** (che **non contano** per il requisito). **Test chiuso** (canale
  "Alpha", solo la 0.4.6 (17), paesi: Italia, elenco email "Tester", scheda dello Store in it-IT,
  classificazione, pubblico 13+, privacy e annunci) **inviato in revisione il 09/12/2026**
  (pubblicazione gestita disattivata: esce da sola all'approvazione). Dopo: link di partecipazione
  ai tester, almeno 12 iscritti; i 14 giorni partono da lì. Poi resta la richiesta di
  accesso alla produzione; solo dopo la
  pubblicazione in produzione l'app si trova cercandola nel Play Store. Primo AAB preparato con la
  0.4.4 (versionCode 15); 0.4.5 (versionCode 16, 09/12/2026, pre-release su GitHub: catalogo
  versione 8 con Maury's), AAB `CantaCard-0.4.5.aab` (5.917.222 byte) nell'artifact
  `CantaCard-0.4.5-play` del workflow Release. 0.4.6 (versionCode 17, 09/12/2026: riga "Qui vicino" che scorre con le
  tessere) solo come AAB per il test chiuso (workflow Release con "Crea anche la release su GitHub"
  spento); note per GitHub già pronte in `.github/release-notes/v0.4.6.md`.
  0.4.7 (versionCode 18, 10/12/2026: Condividi e Novità) solo come AAB per il test chiuso,
  `CantaCard-0.4.7.aab` (5.977.755 byte, certificato verificato) nell'artifact
  `CantaCard-0.4.7-play`; testo "Novità di questa versione" per la Console (it-IT, en-US, sotto i
  500 caratteri) in `play/release-notes/<versione>.txt`, da scrivere a ogni AAB.
  0.4.8 (versionCode 19, 10/12/2026, richiesta dell'utente) solo come AAB per il test chiuso:
  catalogo versioni 9 e 10 (146 catene), riga "Qui vicino" che non resta più nascosta sopra, nella
  variante `play` riga "Versione" senza link a GitHub; testo per la Console in
  `play/release-notes/0.4.8.txt`, note per GitHub pronte in `.github/release-notes/v0.4.8.md`.
  Build su Actions riuscita (08/12/2026): APK `github` 2.433.060 byte, `play` 2.432.228 byte, AAB
  5,9 MB; librerie native (CameraX e Compose) allineate a 16 KB.
  **Scheda del Play aggiornata** (22/12/2026, richiesta dell'utente): testi e grafica in evidenza del 9
  dicembre recuperati dal branch `ccr-4a985219-p0mgc3` (testi generici, senza dettagli che cambiano a ogni
  versione; motto "la carta canta"), descrizione breve italiana accorciata a 80 caratteri (era di 81), e
  screenshot rifatti con la 0.5.0 (data di novembre, senza grafica delle feste) in `play/screenshots/` (sette per lingua). `tools/screenshots/take.sh`
  accetta solo un emulatore (al PC può essere collegato anche il telefono dell'utente via adb). Il
  workflow `screenshots.yml` di quel branch non è stato portato: le immagini si rifanno in locale.
  Da caricare a mano nella Console.
- Condivisione delle tessere (10/12/2026, richiesta dell'utente, **non ancora uscita né provata su
  emulatore o telefono**): "Condividi" nel menu ⋮ della tessera apre `ui.card.ShareCardDialog` con il
  QR del link e "Invia il link" (foglio di condivisione di Android). Link
  `https://loller111.github.io/CantaCard/t/#v=1&s=<storeId>&t=<nome>&n=<numero>&f=<FORMATO>&c=<RRGGBB>`
  (`data.SharedCard`, testato in `SharedCardTest`): dati **dopo il `#`**, che il browser non manda al
  server; solo negozio, nome, numero, formato e colore **solo se scelto a mano** (quello automatico lo
  ricalcola chi riceve); mai note, foto, scadenza, etichette, statistiche o luoghi (scelta dell'utente).
  Chi lo tocca arriva su `docs/t/index.html` (italiano e inglese nella stessa pagina, lingua dal
  browser, `noindex`), che mostra la tessera e "Apri in CantaCard" = link `intent:` col pacchetto
  dell'app e i dati nella query (senza app: `#installa` del sito). L'app lo riceve in
  `OpenLinkActivity` (filtro `https` su `loller111.github.io/CantaCard/t`, **senza `autoVerify`**: gli
  App Link verificati vorrebbero `/.well-known/assetlinks.json` nella radice di `loller111.github.io`,
  cioè un repo `LoLler111/loller111.github.io`, non fatto) e apre il modulo di aggiunta compilato
  (`EditCardActivity.addShared`, poi icona dal sito e controllo dei doppioni come sempre). Il QR si
  legge anche con "Scansiona"/"Da una foto" nel modulo (nuova tessera: tutti i dati; in modifica solo
  il codice) e da uno screenshot condiviso con l'app (`ShareImageActivity`). Nessun permesso né
  dipendenza nuovi. Informativa sulla privacy aggiornata (sezione "Condividere una tessera"); per la
  "Sicurezza dei dati" del Play non cambia nulla (invio fatto dall'utente).
- Novità (10/12/2026, richiesta dell'utente, **non ancora uscita né provata su emulatore o
  telefono**; versione portata a **0.4.7** (versionCode 18) con la condivisione, note in
  `.github/release-notes/v0.4.7.md`): pagina `NewsActivity` (`ui.news.NewsScreen`) aperta dalla
  **prima riga delle Impostazioni** (scelta dell'utente), con le versioni dalla più recente; testi
  nell'APK (`news.News.entries` + un `string-array` `news_<versione>` per lingua, punti "Titolo:
  descrizione" col titolo in grassetto), dalla 0.4.0 in poi. **Mai una finestra all'apertura**
  (scelta dell'utente: non deve disturbare in cassa): dopo un aggiornamento solo un pallino corallo
  (`ui.news.NewsDot`) sul ⋮ della lista, accanto a "Impostazioni" e sulla riga "Novità", finché non
  si apre la pagina; chi installa da zero non lo vede (`firstInstallTime == lastUpdateTime`). Le
  funzioni nuove hanno l'etichetta "Nuovo" (`ui.news.NewBadge`) dove si usano, per due versioni o
  finché non si provano: oggi solo "Condividi" (`News.SHARE_SINCE`). Stato solo locale nelle
  preferenze `news` (`news.NewsPrefs`), fuori da backup e sincronizzazione. Niente nella schermata
  della tessera oltre all'etichetta nel menu ⋮, niente in widget e scorciatoie. **A ogni versione con
  novità**: voce in cima a `News.entries` con la data di uscita e `string-array` in italiano e
  inglese (il test `NewsTest` controlla ordine, date e che la voce più nuova non superi
  `versionCode`); compilare anche "Novità di questa versione" nella Play Console.
- Altre tessere (10/12/2026, idea di un collega dell'utente, **non ancora uscita**, provata solo
  sull'emulatore; versione portata a **0.4.9** (versionCode 20) con la voce in `News.entries` del
  11/12/2026; **uscita l'11/12/2026** su GitHub (pre-release, scelta dell'utente: prima release su
  GitHub dalla 0.4.5, le note riassumono anche 0.4.6–0.4.8) e come AAB per il test chiuso; note in
  `.github/release-notes/v0.4.9.md` e `play/release-notes/0.4.9.txt`; sito aggiornato: tessera sanitaria nel telefono disegnato, "Non solo negozi",
  farmacie e biblioteche nelle Tessere vicine e nei permessi, domanda sulla tessera sanitaria):
  catalogo versione 11 con 8 voci che non sono negozi (`"generic": true`): Tessera sanitaria,
  Ricetta elettronica, Biblioteca, Palestra e piscina, Musei, Tessera universitaria, Tessera del
  donatore, Tessera associativa (vedi "Catalogo negozi"). Nella scelta del negozio sono nella
  sezione **"Altre tessere"**, sopra "Negozi" (anche durante la ricerca). **Avviso su "Condividi"**
  (`ui.card.ShareLink`, `data.PersonalData`) per le voci `"personal": true` (tessera sanitaria,
  ricetta, universitaria, donatore) e per ogni codice che contiene un **codice fiscale** (anche
  aggiunto come "Altro negozio"): riquadro rosso nel dialogo, la condivisione resta possibile.
  **Tessere vicine**: le voci con `"places"` si cercano in `places/places.txt` per categoria
  (`pharmacy` = farmacie OSM per tessera sanitaria e ricetta, `library` = biblioteche) invece che per
  id (`StorePlaces.withKeys`, `Catalog.placeKeys`, letti da `Nearby` solo con i punti vendita
  accesi); `tools/osm` estrae `amenity=pharmacy`/`library` anche senza nome e scrive le righe una
  volta sola per categoria. Il file con farmacie e biblioteche arriva col prossimo
  `osm-places.yml` (Geofabrik non è raggiungibile dalla sessione cloud): stimati ~23.000 luoghi in
  più, meno di 500 KB compressi; le versioni precedenti dell'app ignorano quelle righe. Informativa
  sulla privacy aggiornata (farmacie e biblioteche nel file delle posizioni, avviso su "Condividi").
  **Logo della tessera sanitaria**: quello ufficiale no; c'è un simbolo disegnato da noi e la
  tessera è celeste (vedi "Versione 11" sotto "Catalogo negozi"). Provato sull'emulatore
  l'11/12/2026: sezione "Altre tessere", ricerca per alias, Code 39, simbolo, avviso su "Condividi".
  Riga "Qui vicino" con le farmacie provata dal 18/12/2026 solo con una farmacia inventata
  (`nearby.NearbyRowTest`), mai sul telefono.
- "Negozi delle catene" acceso di default (11/12/2026, richiesta dell'utente, uscito nella **0.4.10**
  (versionCode 21, 12/12/2026, pre-release su GitHub e AAB per il test chiuso; note in
  `.github/release-notes/v0.4.10.md` e `play/release-notes/0.4.10.txt`), **mai provato su emulatore o
  telefono**, build e test solo su Actions): invito "Attiva" nella lista al
  posto della riga "Qui vicino" finché manca il permesso (vedi "Tessere vicine" nelle decisioni).
  Informativa sulla privacy aggiornata (IT/EN).
- Loghi nella scelta del negozio (12/12/2026, richiesta dell'utente, uscito nella **0.4.10**, **mai
  provato su emulatore o telefono**): al posto del tondo con l'iniziale, il logo del negozio su un tondo
  bianco (`ui.store.StoreBadge`, `ui.store.rememberStoreLogo`), anche nella riga del negozio nel
  modulo. Vedi "Loghi nella scelta del negozio" nelle decisioni. Informativa aggiornata (IT/EN).
- Grafica delle feste (12/12/2026, idea della compagna dell'utente, versione portata a **0.4.11**
  (versionCode 22) con la voce in `News.entries`, note in `.github/release-notes/v0.4.11.md` e
  `play/release-notes/0.4.11.txt`; **uscita il 12/12/2026** su GitHub (pre-release, `CantaCard-0.4.11.apk`,
  2.482.888 byte, certificato verificato dal workflow) e come AAB nell'artifact `CantaCard-0.4.11-play`;
  **mai provata su emulatore o telefono**; si accende
  e si spegne da sola ogni anno, senza aggiornamenti): dall'8 dicembre al 6 gennaio (data del telefono, `ui.Festive`) il logo
  dell'intestazione della lista ha il cappello di Babbo Natale **sulla faccia corallo**
  (`ic_logo_festive`, stessa misura di `ic_logo`; cappello disegnato dall'utente con ChatGPT, ricalcato in vettoriale e adattato alla faccia), sulla lista **scende la neve** (`ui.Snowfall`, sopra
  griglia e intestazione, sotto "Aggiungi"; non durante il riordino), le tessere della lista e della
  riga "Qui vicino" hanno un cappello cartoon sull'angolo in alto a sinistra (dal 14/12/2026, richiesta
  dell'utente; versione portata a **0.4.13** (versionCode 24) con la voce in `News.entries`, note in
  `.github/release-notes/v0.4.13.md` e `play/release-notes/0.4.13.txt`; **uscita il 14/12/2026** su
  GitHub (pre-release, `CantaCard-0.4.13.apk`, 2.537.674 byte, certificato verificato dal workflow) e
  come AAB nell'artifact `CantaCard-0.4.13-play`; **mai provata su emulatore o telefono**; non nel modulo, nel riordino, nei widget né nella
  tessera aperta): **sei cappelli diversi** (immagine scelta dall'utente, ritagliati in
  `drawable-nodpi/festive_hat_1..6.webp`, ~53 KB in tutto, stessa tela e stesso allineamento
  all'angolo), uno a caso per tessera ma sempre lo stesso (`ui.FestiveHats`, dall'hash dell'id),
  disegnato in `CardTile` sopra la tessera, largo il 32% (max 60 dp: nel disegno era metà tessera,
  troppo per il telefono) e sporgente di ~16 dp a sinistra e in alto; durante le feste la griglia ha
  più spazio (sopra 22 dp, tra le righe 22, tra le colonne 18) e così la riga "Qui vicino" (sopra 14,
  tra le tessere 18), perché i cappelli non vengano tagliati né coprano la tessera accanto
  e le altre intestazioni verdi
  (impostazioni e Novità, scelta del negozio, modulo) hanno fiocchi fermi (`Modifier.snowflakes`).
  Vedi "Grafica delle feste" nelle decisioni.
- Loghi SVG (16/12/2026, richiesta dell'utente, uscito nella **0.4.14**, mai provato su emulatore o
  telefono; test del lettore provati in locale su JVM, build e test Android solo su Actions):
  lettore SVG scritto da noi (`image.svg.SvgXml`, `SvgPath`, `Svg`; disegno in
  `image.SvgRenderer`), **nessuna libreria**. Si usa **solo per l'`icon` del catalogo** (la ricerca
  automatica scarta ancora gli SVG: lì nessuno ha guardato il disegno) e solo al download
  dell'icona, mai in cassa: l'SVG diventa il solito WebP da 256 px nella cache. Vedi "Loghi SVG"
  nelle decisioni. Catalogo versione 17 (vedi "Catalogo negozi"). Informativa invariata (nessuna
  connessione, permesso o dato nuovo). Versione portata a **0.4.14** (versionCode 25, 16/12/2026,
  richiesta dell'utente) con la voce in `News.entries` (loghi più nitidi, Esselunga blu; testi non
  tecnici, richiesta dell'utente), note in `.github/release-notes/v0.4.14.md` e
  `play/release-notes/0.4.14.txt`; portata su `main` insieme al catalogo 17 (le versioni
  precedenti ignorano gli `icon` `.svg`: ricerca automatica come prima). **Uscita il 16/12/2026** su
  GitHub (pre-release, `CantaCard-0.4.14.apk`, 2.555.454 byte, certificato verificato dal workflow) e
  come AAB nell'artifact `CantaCard-0.4.14-play`.
- Test sull'emulatore (17/12/2026, richiesta dell'utente): workflow `.github/workflows/emulator.yml`
  ("Test sull'emulatore"), **solo a mano** ("Run workflow", da `main`) e **richiamato da
  `release.yml` prima di firmare** (job `emulator`, `needs`): se un test fallisce la release non parte
  (scelte dell'utente). Android **8.0 (API 26) e 16 (API 36)** in parallelo, immagini `google_apis`
  x86_64 con KVM, profilo `pixel_6`, animazioni spente (`reactivecircus/android-emulator-runner@v2`;
  con le animazioni spente anche la neve delle feste si ferma). Test in `app/src/androidTest/`
  (11): `ShowCardTest` (la tessera aperta: si cattura lo schermo e ZXing deve rileggere numero e
  formato per EAN-13, Code 128, Code 39 e QR; luminosità al massimo, schermo acceso, apertura contata
  come uso), `CardListTest` (la lista mostra le tessere e un tocco apre quella giusta),
  `image.SvgRendererDeviceTest` (lettore SVG col Canvas vero, poi icona WebP da 256 px),
  `data.CardStoreDeviceTest` (salvataggio con `AtomicFile`/`org.json` del telefono, file rovinato
  messo da parte). **Solo dati inventati**: tessere senza negozio, con id di negozio inventati o con
  voci del catalogo senza sito (nessuna icona scaricata), cancellate
  dopo ogni test (`TestCards`), disegni SVG scritti nel test, mai loghi veri. Dipendenze solo
  `androidTestImplementation` (runner 1.7.0, ext-junit 1.3.0, Compose ui-test dal BOM) e
  `debugImplementation` di `ui-test-manifest`: APK release invariato (2.555.454 byte). Prima prova sul
  branch il 17/12/2026: 11 test su 11 riusciti su API 26 e 36, ~10 minuti in tutto.
  **Riga "Qui vicino"** (18/12/2026, richiesta dell'utente): `nearby.NearbyRowTest` (3 test, in
  ordine con `FixMethodOrder`): invito "Attiva" senza permesso e nessun download; con il permesso
  (`pm grant`) le catene con un negozio entro il raggio e la tessera sanitaria vicino a una farmacia
  (categoria `pharmacy` del catalogo), non quelle a 400 m e 5,5 km, tocco che apre la tessera; luoghi
  imparati (conta solo un luogo visto in due giorni) e "Non mostrarla qui". Posizione inventata con i
  fornitori di prova del `LocationManager` (`nearby.MockLocation`: app op `mock_location` dalla shell,
  posizione rimandata ogni mezzo secondo come un GPS), così si prova anche `Locator`; file dei punti
  vendita scritto dal test con `lastCheck` appena messo (nessuna rete), catene con id inventati. Il
  permesso di posizione non si toglie durante i test (Android chiuderebbe l'app): il test lo concede
  e lo lascia. Le tessere oltre il bordo dello schermo la riga non le crea: chi c'è nella riga si
  controlla da `nearbyCards`, sullo schermo solo la prima. Provato il 18/12/2026 sull'emulatore
  locale (API 37), anche con un errore voluto (negozio "fuori" spostato a 100 m: il test fallisce).
  **Prova in locale** (non su Actions): `connectedGithubDebugAndroidTest` alla fine **disinstalla
  l'app**, quindi su un emulatore con dati da tenere si usano `adb install -r` e `adb shell am
  instrument -w -e class …` (dopo un backup dei dati con `run-as … tar`). Su Android 17 (API 37)
  Espresso 3.5.0, portato dal Compose ui-test, si ferma (`InputManager.getInstance` tolto): per provare
  lì serve Espresso 3.8.0-alpha04 (forzato con uno script `-I` di Gradle fuori dal repo, dipendenze del
  progetto invariate). Durante le feste servono le animazioni spente (la neve tiene Compose sempre
  occupato). Dati rimessi dopo la prova con `adb exec-in run-as … tar -xf - < backup.tar` (nessun
  file provvisorio sul telefono). I test che aprono "la prima tessera" (`LockedCardTest`,
  `LargeTextTest.listOpensCard`) funzionano anche con tessere vere (dal 19/12/2026): le loro tessere
  sono preferite usate "tra qualche ora" (`TestCards.usedIn`) e fino alla fine del test l'ordine
  della lista è "Usate di recente" (`TestCards.firstInList`, rimesso da `clear`);
  `onlyPersonalCardsOpenTheNormalScreen` si salta se c'è un'altra tessera che si vede sopra il blocco.
  In `NearbyRowTest` l'invito senza permesso controlla che il file dei punti vendita non cambi (su un
  telefono può esserci già).
  **Testo grande** (19/12/2026, richiesta dell'utente): `LargeTextTest` (4 test) con il testo di
  Android al 200% (`settings put system font_scale`, rimesso alla fine; Android riscrive
  l'impostazione quando applica quella di prima, quindi il test la rimette finché non resta e aspetta
  la nuova misura nella schermata aperta): nella tessera aperta il codice si rilegge dallo schermo
  (Code 128 lungo con nome lungo, EAN-13, QR) e il numero si vede tutto (non fuori schermo, non
  tagliato dai contenitori, niente `hasVisualOverflow`); la lista si apre e un tocco apre la tessera.
  Da Android 14 la scala è non lineare (su API 36 il numero cresce meno che su API 26). Provato il
  19/12/2026 sull'emulatore locale (API 37), anche con un errore voluto (numero su una riga sola: il
  test fallisce). Helper in comune: `readCodeOnScreen` (`ComposeTestExt`) e `shell` (`Shell.kt`).
- Tessere senza sbloccare (17/12/2026, richiesta dell'utente; versione portata a **0.4.15**
  (versionCode 26) con la voce in `News.entries`, note in `.github/release-notes/v0.4.15.md` e
  `play/release-notes/0.4.15.txt`, portata su `main`; **uscita il 17/12/2026** su GitHub (pre-release, `CantaCard-0.4.15.apk`,
  2.557.806 byte, certificato verificato dal workflow, test sull'emulatore riusciti prima della firma) e
  come AAB nell'artifact `CantaCard-0.4.15-play`; mai provata
  col telefono bloccato vero; provata solo dai test sull'emulatore, schermo sbloccato): interruttore
  "Tessere senza sbloccare" nel riquadro "Telefono bloccato" delle impostazioni
  (`ListPrefs.showWhenLocked`, **spento di default**, solo su questo telefono). Acceso, il riquadro
  "Tessere" della tendina col telefono bloccato apre `LockedCardActivity` (sottoclasse di
  `ShowCardActivity` con `setShowWhenLocked`, task suo `…locked`, fuori dai recenti, `CLEAR_TASK`)
  invece di chiedere lo sblocco. Sopra il blocco: **tutte le tessere attive** (scelta dell'utente)
  tranne le **personali** (voci `personal` del catalogo o codice fiscale nel numero, scelta
  dell'utente: chiedono sempre lo sblocco; `CardQuery.lockScreen`), **solo da guardare** (niente
  preferita, modifica né menu ⋮: `ShowCardScreen(readOnly)`). Se non resta nessuna tessera si chiede
  lo sblocco (`requestDismissKeyguard`) e poi si apre la schermata normale. Il sottotitolo del
  riquadro col telefono bloccato mostra la prima tessera che si aprirà. Accendendo l'interruttore,
  da Android 13 si propone di aggiungere il riquadro alla tendina (`CardTileService.requestAdd`).
  Unico accesso dal blocco: il riquadro rapido (scorciatoie del blocco schermo e widget del blocco
  non sono disponibili alle app sui telefoni). Nessun permesso, connessione o dato nuovo
  (informativa invariata). Test: `CardQueryTest.lockScreenLeavesOutArchivedAndPersonalCards`,
  `LockedCardTest` (3 sull'emulatore). APK `github` 2.557.074 byte (+1,6 KB).
  **Correzione nella 0.4.16** (versionCode 27, 17/12/2026, segnalata dall'utente su un Samsung: il
  riquadro chiedeva comunque lo sblocco): `android:showWhenLocked="true"` anche nel **manifest** di
  `LockedCardActivity`. La tendina decide se chiedere lo sblocco prima di aprire la schermata,
  leggendo il manifest: `setShowWhenLocked` nel codice arriva troppo tardi. Test
  `LockedCardTest.manifestDeclaresShowWhenLocked`. Note in `.github/release-notes/v0.4.16.md` e
  `play/release-notes/0.4.16.txt`; **uscita il 17/12/2026** su GitHub (pre-release,
  `CantaCard-0.4.16.apk`, 2.558.158 byte, test sull'emulatore e certificato verificati dal workflow)
  e come AAB nell'artifact `CantaCard-0.4.16-play`.
  **Icona «Tessere» per la schermata di blocco nella 0.4.17** (versionCode 28, 17/12/2026, richiesta
  dell'utente: la tendina era scomoda; scelta tra "aprire la prima tessera con lo sblocco" e questa):
  `activity-alias` `.LockedCardEntry` di `LockedCardActivity` con `MAIN`/`LAUNCHER`, etichetta
  «Tessere», **accesa solo con "Tessere senza sbloccare"** (`LockScreenIcon`, chiamato da
  `ListPrefs.setShowWhenLocked` e all'avvio in background, perché lo stato dell'icona non torna da un
  backup di Android), così chi non usa la funzione non vede una seconda icona. Si mette tra le
  scorciatoie della schermata di blocco (Samsung: Impostazioni → Schermata di blocco → Scorciatoie):
  bloccato apre le tessere sopra il blocco; sbloccato (o con l'impostazione spenta) apre la schermata
  normale della prima tessera, con lo sblocco se serve. **Non è certo che Samsung la apra senza
  sblocco dall'angolo: da provare sul telefono.** Provato dall'utente (17/12/2026, Samsung): dall'angolo
  della schermata di blocco **chiede sempre lo sblocco** (Samsung lo evita solo per le sue funzioni,
  come la torcia); il **riquadro della tendina invece funziona** senza sblocco. L'icona resta (a
  telefono sbloccato apre la prima tessera). Idee rimandate dall'utente: griglia delle tessere prima
  del codice, indicazione «2 di 8» per lo scorrimento, notifica fissa nella schermata di blocco. Test `iconWhenUnlockedOpensTheNormalScreen` e
  `iconFollowsTheSetting`. Note in `.github/release-notes/v0.4.17.md` e
  `play/release-notes/0.4.17.txt` (riassume anche 0.4.15 e 0.4.16); **uscita il 17/12/2026** su
  GitHub (pre-release, `CantaCard-0.4.17.apk`, 2.558.978 byte, test sull'emulatore e certificato
  verificati dal workflow) e come AAB nell'artifact `CantaCard-0.4.17-play`. Il riquadro apre le tessere nell'ordine della lista (prima la
  prima preferita, poi si scorre): voluto.
  **Icona del riquadro** (18/12/2026, richiesta dell'utente; versione portata a **0.4.19**
  (versionCode 30) con la voce in `News.entries`, note in `.github/release-notes/v0.4.19.md` e
  `play/release-notes/0.4.19.txt`; **uscita il 18/12/2026** su GitHub (pre-release,
  `CantaCard-0.4.19.apk`, 2.570.786 byte, test sull'emulatore e certificato verificati dal workflow) e
  come AAB nell'artifact `CantaCard-0.4.19-play`; mai provata sul telefono): al posto della tessera
  generica (`ic_card_back`) il logo CantaCard in una tinta sola (`ic_tile`, come
  `ic_launcher_monochrome` ma con tratti più spessi per i 24 dp della tendina), anche nella proposta
  di aggiunta alla tendina (`CardTileService.requestAdd`).
- Spazi della lista (17/12/2026, richiesta dell'utente; versione portata a **0.4.18** (versionCode 29)
  con la voce in `News.entries`, note in `.github/release-notes/v0.4.18.md` e
  `play/release-notes/0.4.18.txt` (riassumono anche catalogo 17–23, righe colorate nella scelta del
  negozio e zero iniziale degli EAN-13); **uscita il 17/12/2026** su GitHub (pre-release,
  `CantaCard-0.4.18.apk`, 2.569.426 byte, test sull'emulatore e certificato verificati dal workflow) e
  come AAB nell'artifact `CantaCard-0.4.18-play`; vista solo nelle anteprime dall'emulatore, mai sul telefono): sottotitolo dell'intestazione alzato di 15 dp nello spazio sotto il titolo
  (`pullUp`) e allineato alla "C" del titolo (rientro 79 dp), 8 dp fino alla ricerca; filtri a 6 dp dall'intestazione; sopra la griglia 2 dp se in cima c'è "Preferite" o la riga "Qui
  vicino" (22/8 dp solo se in cima c'è una tessera, per i cappelli); titoli di sezione senza margine
  sopra e "Le tue tessere" alzato di 10 dp (feste) o 4 dp verso le preferite. Logo dell'intestazione della lista
  da 52 a 68 dp e titolo "CantaCard" da 24 a 34 sp (stessa richiesta e, il 17/12/2026, "ingrandiscili ancora"). Intestazione più bassa: nessuno spazio sopra la riga del logo (prima 16 dp) e 16 dp sotto la
  ricerca (prima 20); puntini del menu ⋮ a 34 dp (prima 24). Le stesse riduzioni (stessa richiesta) anche nelle altre intestazioni verdi: scelta del negozio e
  impostazioni/Novità senza spazio sopra la riga del titolo (prima 8 dp) e 16 dp sotto (prima 20), nella scelta
  del negozio 8 dp tra titolo e ricerca (prima 12) e ⋮ a 34 dp; configurazione del widget 0 dp sopra e 12 sotto
  (prima 12 e 12). La barra del modulo resta com'era (già bassa). Logo e Baloo 2 solo nella lista. Titolo della lista ("CantaCard", "Riordina") in **Baloo 2 Bold** (scelto dall'utente il
  17/12/2026 tra vari font liberi; Anthropic Sans scartato perché non ha una licenza libera):
  `res/font/baloo2_bold.ttf`, istanza statica a peso 700 ridotta alle lettere latine senza accenti e allo
  spazio (11,6 KB, ~7 KB compresso), licenza SIL OFL in `fonts/OFL-Baloo2.txt`, `ui.TitleFont`.
  **Unica eccezione** alla regola "nessun font aggiunto": il resto dell'app usa il font di sistema. Se
  il titolo deve mostrare altri caratteri (accenti, nuove traduzioni), rifare il sottoinsieme con
  `pyftsubset` da `Baloo2[wght].ttf` di google/fonts (e ricopiarlo in `docs/fonts/` per il sito).
- Zero iniziale degli EAN-13 (17/12/2026, segnalato dall'utente, **uscito nella 0.4.18**): ZXing
  restituiva un EAN-13 che comincia con `0` come UPC-A senza lo `0` (stesse barre). Ora
  `BarcodeDecoder.asEan13` lo riporta a EAN-13 con lo `0` (fotocamera, foto, immagine condivisa).
  Le tessere già salvate come UPC-A **restano come sono** (scelta dell'utente: in cassa si leggono
  uguali). Test in `BarcodeDecoderTest`.
- Cestino e "Annulla" (19/12/2026, richiesta dell'utente, **uscito nella 0.4.20**; provato sull'emulatore
  locale, API 37): vedi la riga "Cestino e «Annulla»" nelle decisioni. Test `TrashTest` (4 sull'emulatore: Elimina e
  "Annulla", Archivia e "Annulla", Ripristina ed "Elimina per sempre" nel cestino, scadenza dei 30 giorni),
  file `compat/v0.4.20-cards.json` e test del ripristino col cestino in `BackupFormatTest`. Informativa
  aggiornata (IT/EN, "Cancellazione dei dati"). `CardListTest` ora mette le sue tessere in cima (con
  tessere vere finivano sotto "Aggiungi"). APK `github` release locale 2.591.010 byte.
- Codice da un PDF (19/12/2026, richiesta dell'utente, **uscito nella 0.4.20**; provato sull'emulatore locale,
  API 37): un PDF **condiviso** con CantaCard o aperto con **"Apri con"** (filtri `SEND`/`VIEW`
  `application/pdf` su `ShareImageActivity`, nessun pulsante nel modulo, scelta dell'utente) apre il modulo
  di una nuova tessera col codice letto e la pagina da ritagliare (se non c'è codice, la prima pagina e
  l'avviso "Nessun codice trovato"). `image.PdfCodes`: `PdfRenderer` del framework (nessuna dipendenza),
  prime 3 pagine a 2048 px sul lato lungo su fondo bianco, poi la prima a 2800 px per i codici piccoli;
  PDF con password: messaggio "fai uno screenshot". Tempi sull'emulatore: ~0,5 s col codice nella prima
  pagina, ~4 s per un codice piccolo, 5–7 s senza codice (per questo il messaggio "Cerco il codice nel
  PDF…"). Il QR di "Condividi" dentro un PDF aggiunge quella tessera. Test `image.PdfCodesTest` (9, PDF
  creati nel test con `PdfDocument`). APK `github` release locale 2.591.874 byte (+864).
- Condivisione di più tessere (19/12/2026, richiesta dell'utente, **uscita nella 0.4.20**; provata sull'emulatore locale,
  API 37): "Condividi tessere" nel menu ⋮ della lista apre `ShareCardsActivity` (elenco con le spunte delle
  tessere attive, nell'ordine della lista, "Dati personali" sulle personali; `ui.share.PickCardsScreen`), poi
  il solito `ShareCardDialog` con un link solo e il QR solo se il link non supera 700 caratteri (circa dieci
  tessere, `ShareLink.QR_MAX_LENGTH`), avviso rosso se almeno una è personale. Formato (`SharedCard.toLink(list)`,
  `parseAll`): le stesse chiavi del link singolo col numero della tessera (`s1`, `t1`, `n1`, `f1`, `c1`, `s2`...),
  al massimo 50, quelle non valide saltate; con una tessera sola resta il link di sempre. Le versioni
  precedenti dell'app non trovano `n` e dicono "link non valido". Chi riceve (link, QR nel modulo, screenshot
  o PDF col QR) arriva in `ReceiveCardsActivity`: elenco da confermare, le tessere già presenti segnate "Già
  presente" e non spuntate, "Aggiungi N tessere" le salva tutte insieme (`addIncoming` in `SharedCards.kt`) e
  poi in background dà a ognuna l'icona del negozio o il simbolo del catalogo. `docs/t/index.html` mostra
  l'elenco per i link con più tessere. Test `SharedCardTest` (JVM) e `ShareCardsTest` (2 sull'emulatore).
  Informativa aggiornata (IT/EN). APK `github` release locale 2.612.294 byte (+20 KB: due schermate nuove).
- Versione **0.4.20** (versionCode 31, 19/12/2026, richiesta dell'utente): cestino e «Annulla», codice da un PDF,
  condivisione di più tessere, catalogo 24–26; voce in `News.entries`, note in `.github/release-notes/v0.4.20.md`
  e `play/release-notes/0.4.20.txt`. Pubblicata dal workflow Release (pre-release su GitHub e AAB nell'artifact
  `CantaCard-0.4.20-play`).
- Versione **0.4.21** (versionCode 32, 20/12/2026, richiesta dell'utente): riga «Qui vicino» che segue la posizione con la lista aperta (al massimo 3 minuti, vedi "Tessere vicine" nelle decisioni); voce in `News.entries`, note in `.github/release-notes/v0.4.21.md` e `play/release-notes/0.4.21.txt`. Pubblicata dal workflow Release (pre-release su GitHub e AAB nell'artifact `CantaCard-0.4.21-play`).
- Più tessere da una foto (17/12/2026, idea 6 della lista di idee, richiesta dell'utente; portata sul
  `main` della 0.4.21 il 22/12/2026, branch `piu-tessere-da-foto`; uscita nella **0.5.0**, provata dai
  test sull'emulatore e dall'utente sul telefono, 22/12/2026): riga «Più tessere da una foto» in cima alla
  scelta del negozio (solo in aggiunta, non nel cambio negozio; nascosta durante la ricerca) che apre
  la galleria (Photo Picker), e immagine condivisa con l'app (`ShareImageActivity`) con **due o più
  codici** (non i PDF, che si fermano al primo codice). `MultiAddActivity` cerca tutti i
  codici (`BarcodeDecoder.decodeAll`: `GenericMultipleBarcodeReader` di ZXing con TRY_HARDER, foto
  letta fino a 3072 px dalla galleria; in ordine di lettura, a righe dall'alto; EAN-13 con lo zero
  iniziale come in `asEan13`), **salta quelli già tra le tessere** (stesso numero, qualsiasi negozio;
  una vecchia UPC-A vale come l'EAN-13 con lo `0` davanti) e apre il modulo di aggiunta per **uno
  alla volta** (scelta dell'utente), già compilato con numero e formato, titolo «Tessera N di M» e il
  riquadro «Trovata qui nella foto» col **pezzo di foto attorno al codice** (scelta dell'utente: per
  capire di quale tessera si tratta; `FoundCode.cardRegion`, WebP in `cache/multi-add`, cancellati
  alla fine). Il negozio si sceglie nel modulo. Chiudendo un modulo senza salvare si chiede «Avanti»
  o «Basta così». Se tra i codici c'è il QR di «Condividi» (una o più tessere) vale solo quello
  (`OpenLinkActivity.openShared`). Nessun permesso, connessione, dato o dipendenza nuovi (informativa
  invariata). Test: `BarcodeDecoderTest` e `MultiAddTest` (4 sull'emulatore); il 22/12/2026 riusciti
  212 test JVM e 45 sull'emulatore locale (API 35), compreso `DuplicateWarningTest` (avviso del modulo
  con una vecchia UPC-A). APK `github` release locale 2.632.834 byte.
  Nello stesso branch: `android.hardware.camera` facoltativa nel manifest (il permesso `CAMERA` la
  rendeva obbligatoria e il Play nascondeva l'app ai dispositivi senza fotocamera posteriore).
- Versione **0.5.0** (versionCode 33, 22/12/2026, richiesta dell'utente): «Più tessere da una foto», doppioni con le vecchie UPC-A, fotocamera posteriore
  facoltativa; voce in `News.entries`, note in `.github/release-notes/v0.5.0.md` e `play/release-notes/0.5.0.txt`. APK `github` release locale
  2.633.698 byte, firmato con la chiave vera. Pubblicata dal workflow Release (pre-release su GitHub e
  AAB nell'artifact `CantaCard-0.5.0-play`). Sito aggiornato lo stesso giorno (funzione e domanda «Ho tante
  tessere», IT/EN).
- Punti vendita da All The Places (23/12/2026, richiesta dell'utente: a Roma, Via Cornelia 154, compariva la
  Coop al posto del Conad perché OSM era vecchio): `tools/osm` unisce a OSM i negozi presi dai siti
  ufficiali delle catene da All The Places (dati CC0; per i distributori i dati del ministero). `atp.py`
  legge con richieste parziali solo i raccoglitori fidati di `atp_sources.json` (id del catalogo →
  raccoglitori; **a ogni nuova catena guardare se ce n'è uno**) e, se uno si è rotto, i suoi dati
  dell'esecuzione precedente. Regole in `merge.py` (test in `test_osm.py`): OSM resta la base; si aggiunge
  un negozio se OSM non ha quella catena entro 300 m; tra supermercati o tra distributori, se il sito di
  un'altra catena ha un negozio entro 40 m e quella di OSM non risulta, vale il sito, tranne se l'oggetto
  OSM è stato modificato nell'ultimo anno (restano tutti e due); le catene con scarto mediano oltre 100 m
  non si usano. Un negozio ATP si scarta se la posizione non corrisponde al comune (oltre 15 km dai luoghi con
  lo stesso comune, o 50 km se si conosce solo il CAP; `check_towns`), è la stessa di tre vie diverse
  (`shared_positions`) o ha al massimo due decimali (`rounded`); un'insegna di OSM si cambia solo se comune o CAP
  del sito confermano la posizione, altrimenti restano tutte e due (i distributori del ministero non hanno
  indirizzo, quindi mai). Un punto OSM si toglie come probabilmente
  chiuso se non è modificato da 3 anni, l'elenco ufficiale conferma almeno l'80% dei punti OSM della catena e
  non ha nessun negozio entro 1 km; resta però se entro 5 km c'è un negozio ufficiale senza punto OSM o se nel suo
  comune ce n'è uno scartato (il sito potrebbe averlo messo nel posto sbagliato), salvo un'altra insegna
  ufficiale nello stesso punto (scelte dell'utente del 23/12/2026; mai solo per l'età: la data di OSM è
  l'ultima modifica, non l'ultima verifica). Elenco delle insegne corrette e dubbie in `tools/osm/report.md`, con il link per
  sistemarle su OSM. Farmacie e biblioteche solo da OSM. Da OSM si leggono anche bar, ristoranti e fast food,
  abbinati solo alle catene di ristorazione (`FOOD` in `match.py`; prima McDonald's e simili avevano zero
  punti). Workflow `osm-places.yml` con l'opzione "Solo prova" (artifact, nessuna PR). Testi dell'app
  ("meno di 1 MB") e informativa aggiornati (IT/EN).
- Icona: la tessera con la faccia che urla, inclinata di 8°, su verde acqua (vettoriale): icona
  adattiva + monocromatica + logo dell'intestazione. Le mani del concept "Carta canta" sono state
  tolte su richiesta dell'utente. APK release 2,06 MB. Dal 13/11/2026 bocca a spicchio curvo (disegno
  dell'utente, per non somigliare a Pac-Man), tessera dell'icona più grande e logo a 52 dp (68 dp dal 17/12/2026).
- Repo: git locale su branch `main`, remote `origin` = https://github.com/LoLler111/CantaCard
  (pubblico). **Push solo su richiesta esplicita dell'utente.** Licenza GPL-3.0 (`LICENSE`,
  scelta dell'utente), `README.md` in italiano.
- Distribuzione: per ora solo **GitHub Releases** (scelta dell'utente), APK release firmato con la
  chiave vera, chiamato `CantaCard-<versionName>.apk`. Le 0.x escono come pre-release finché non è
  provata su telefoni veri. Per una nuova versione: alzare `versionCode` (+1) e `versionName` in
  `app/build.gradle.kts`, build e test, verificare il certificato con `apksigner`, commit, push,
  poi `gh release create v<versionName>` con l'APK e le note in italiano (il tag deve essere
  esattamente `v<versionName>` e l'APK un asset `.apk`: li legge il controllo aggiornamenti
  dell'app, che avvisa subito tutti, pre-release comprese). Prima release: v0.1.0
  (13/11/2026). **Google Play in preparazione** (vedi sopra e `play/README.md`); F-Droid e
  Obtainium-friendly in seguito, da decidere.
  **Release dalla sessione cloud** (dal 07/12/2026, scelta dell'utente): workflow
  `.github/workflows/release.yml`, avviato a mano dal branch principale. Prende la chiave dai segreti
  del repo (`CANTACARD_KEYSTORE_BASE64`, `CANTACARD_STORE_PASSWORD`, `CANTACARD_KEY_PASSWORD`, messi
  solo dall'utente: mai chiedere o leggere i valori), fa test e build, **rifiuta l'APK se il
  certificato SHA-256 non è quello qui sotto**, poi crea la release `v<versionName>` con le note di
  `.github/release-notes/v<versionName>.md` (in italiano; la sezione "Verifica" con le impronte la
  aggiunge il workflow). Prima: alzare `versionCode`/`versionName` e scrivere le note. Il keystore è
  in formato **PKCS12**: la password della chiave è la stessa del keystore (con una diversa la firma
  fallisce con "Given final block not properly padded"). Il base64 del file va fatto con un comando
  (`base64 -w0` o `[Convert]::ToBase64String` in PowerShell), mai aprendo il `.jks` come testo.
- Identità git del repo (config locale, scelta dall'utente): `LoLler111`
  `<59455683+LoLler111@users.noreply.github.com>`.
- `applicationId`: **`io.github.loller111.cantacard`, definitivo** (scelto dall'utente il 13/11/2026:
  convenzione per chi non ha un dominio, legato all'account GitHub). Non cambiarlo mai: dopo la
  pubblicazione sarebbe un'altra app. Il `namespace` Kotlin/R resta `dev.cantacard` (invisibile).
- URL di aggiornamento del catalogo:
  `https://raw.githubusercontent.com/LoLler111/CantaCard/main/catalog/stores.json`.

## Decisioni prese

| Tema | Decisione | Motivo |
|---|---|---|
| Linguaggio / UI | Kotlin + Jetpack Compose (Material 3), confermato dall'utente | Costa ~1,5–2 MB stimati rispetto alle View del framework, accettati per velocità di sviluppo (da misurare dopo la fase 1). Niente `material-icons-extended`: solo vector drawable XML propri. Baseline profile (`profileinstaller`) per l'avvio a freddo. |
| Grafica | Palette fissa del marchio (verde acqua `#0F766E` + corallo `#FF7A59`), niente colori dinamici; tessere a tinta piatta nel colore del negozio, angoli arrotondati, senza sfumature, riflessi né ombre colorate (scelta dell'utente, per accordarle all'intestazione) con `ui.components.CardArt`; **logo grande in alto al centro** (dal 08/12/2026, uscito nella **0.4.2**, pre-release, su segnalazione di un amico dell'utente: alto il 58% dell'interno della tessera, ~57 dp nella lista, si rimpicciolisce solo se nome su due righe o avviso di scadenza non lasciano spazio), nome centrato in basso, avviso di scadenza sotto il nome, stella in alto a destra; stesso disegno nei widget (`image.CardBitmaps.tile`); intestazioni in verde pieno senza sfumatura (`headerColor`) con la tessera dell'icona a colori come logo; schermata di avvio tutta verde (`Theme.CantaCard.Launch`, solo per MainActivity, che in `onCreate` torna a `Theme.CantaCard`); tutto in Compose/Canvas, nessun font o immagine aggiunti (eccezione: Baloo 2 Bold per il titolo della lista, dal 17/12/2026) | L'utente ha chiesto una grafica più accattivante senza appesantire l'app (costo misurato: ~20 KB). Colori in `ui/Theme.kt`. |
| Persistenza | **JSON locale** (`org.json` del framework + `android.util.AtomicFile`), niente Room | Poche decine di record letti tutti in memoria: 0 KB di dipendenze, nessun KSP, nessuna apertura DB all'avvio, scrittura atomica. Lo stesso formato serve per il backup. |
| Generazione codici | ZXing `core` | Leggero, nessuna dipendenza Android. |
| Scansione | ZXing `core` (già presente) + CameraX 1.6 (`camera-camera2`, `camera-lifecycle`, `camera-compose`) | ML Kit con modello incluso costa ~2,4 MB in più; la variante via Play Services/Google Code Scanner scarica il modello e dipende da GMS (non offline). ZXing basta per tessere piatte (EAN/Code128/QR). Si aggiunge anche "scansiona da immagine" via Photo Picker, a costo zero. |
| Navigazione | Stato Compose semplice (sealed class + `BackHandler`), niente Navigation Compose | Meno dipendenze. |
| DI | Manuale (container nell'`Application`), niente Hilt/Koin | Meno dipendenze e avvio più rapido. |
| Rete | `HttpURLConnection` del framework, niente OkHttp/Retrofit/Jsoup | La rete serve solo per icone e catalogo; parsing HTML minimo dei tag `<link>`. |
| Immagini | Loader proprio (`image.ImageLoader`, LruCache 8 MB), niente Coil/Glide; ritaglio con composable proprio, niente uCrop. Icone ≤ 256 px; foto della tessera ritagliata al rapporto ID-1 e larga 512 px (riempie la tessera in lista, ~20–40 KB). Il tipo si deduce dal rapporto (largo = foto a tutta tessera, altrimenti icona nel tondo). Icona scaricata da sola quando si sceglie un negozio dal catalogo (scelta dell'utente) e mai sopra una foto; pulsante "Aggiorna icona" per riscaricarla (scelta dell'utente). Cache per dominio (`image.SiteIconCache`, `cache/site-icons/<dominio>.webp`, scelta dell'utente): la scelta del negozio la riusa per 30 giorni, poi la riscarica; senza rete usa la copia vecchia; "Aggiorna icona" scavalca sempre la cache. **Icona riscaricata da sola all'apertura della tessera** (dal 08/12/2026, scelta dell'utente, uscito nella **0.4.3**, pre-release; `image.SiteIconRefresher`, chiamato da `ShowCardActivity` in background): al massimo una volta alla settimana per negozio (dopo un errore si riprova dopo un giorno; prossimo tentativo per dominio nelle preferenze `site_icon_refresh`), per tutte le tessere di quel negozio con l'icona scaricata dal sito (`Card.siteIcon`, messo dal modulo quando l'immagine è l'icona del sito) o ancora senza immagine; mai foto né immagini scelte a mano. Le tessere salvate prima della 0.4.3 contano come "icona del sito" solo se la loro icona è uguale alla copia nella cache. Si sostituisce solo se l'icona è cambiata e la tessera non è stata modificata nel frattempo; il colore automatico segue l'icona nuova; non cambia `updatedAt` (ogni telefono aggiorna la propria). Il fetcher prova anche `www.<dominio>` se il dominio nudo non dà la pagina, legge solo i primi 256 KB della pagina (i `<link>` stanno in `<head>`; MediaWorld e Toys Center superano 1 MB) e, se il sito ha solo una favicon piccola (12–31 px, es. Esselunga 16×16), la usa ingrandita di un fattore intero senza filtro (pixel netti). Verifica sull'emulatore (13/11/2026): icona per 71 negozi su 79 con dominio; restano senza Douglas e Bricocenter (anti-bot), KIKO, Piazza Italia e Pittarello (solo SVG), Trony (certificato non accettato). Niente aggiramenti delle protezioni anti-bot dei siti (niente User-Agent finti da Chrome, niente servizi di terzi): chi blocca resta senza icona. Foto con `ImageCapture` di CameraX già inclusa | Peso; nessun permesso storage. |
| Loghi nella scelta del negozio | **Download automatico** (scelta dell'utente del 12/12/2026, preferito a "solo dalla cache" e a un interruttore spento): `image.StoreLogos` scarica il logo dal sito di ogni negozio **che compare sullo schermo** (dopo 400 ms, così le righe che passano scorrendo non scaricano niente; al massimo 3 download insieme), mai tutto il catalogo in blocco; stessa cache per dominio delle icone (`SiteIconCache`, 30 giorni), quindi scegliendo poi il negozio l'icona c'è già. Un sito senza icona si riprova dopo 7 giorni (preferenze `store_logos`, chiave = dominio). Interruttore "Loghi dei negozi" nelle impostazioni (riquadro Lista), **acceso di default**; spento, si vedono solo i loghi già in cache. Voci con `symbol` o senza dominio: come prima. Stesse regole del fetcher (niente aggiramenti anti-bot). **Righe nel colore del negozio** (17/12/2026, richiesta dell'utente, "sfondo pieno"): ogni riga della scelta è tutta nel colore che avrà la tessera (quello del logo scaricato con `IconColors`, come nel modulo, altrimenti catalogo o nome), nome in bianco o nero (`contentColorOn`), logo sul suo tondo bianco, iniziale su un tondo velato; riga scelta con bordo spesso e spunta. "Altro negozio" resta com'era | Lista più riconoscibile senza loghi nell'APK; il costo di rete resta limitato ai negozi che si guardano. |
| Loghi SVG | Lettore proprio (~600 righe Kotlin, pochi KB dopo R8), scelto dall'utente il 16/12/2026 invece di una libreria (AndroidSVG, ~100 KB) o di PNG convertiti su GitHub Actions e pubblicati nel repo (sarebbe stato distribuire noi i loghi dei marchi, contro la regola "nessun logo"). Legge `path` (tutti i comandi, archi compresi), `rect` (anche arrotondati), `circle`, `ellipse`, `polygon`, `polyline`, `line`, gruppi, `transform`, colori pieni (`#rgb`, `#rrggbb`, `rgb()`, nomi comuni, `currentColor`), opacità, `fill-rule`, contorni semplici, `<style>` con selettori `.classe`/`#id`/elemento. Testo, immagini, `use`, sfumature, maschere, filtri e `svg` annidati: **nessun logo** (resta l'icona di prima), mai un disegno sbagliato a metà; `clipPath` ignorato. File scaricato con i limiti di sempre (1 MB) e letto solo fino a 512 KB, 10.000 elementi, 48 livelli, 400.000 coordinate; lettore XML scritto a mano che non espande mai le entità né legge file esterni; ogni errore dà `null`. Disegnato a 1024 px sul lato lungo, poi come i loghi PNG (bordi tagliati, quadrato, 256 px). Test in `image/svg/SvgTest.kt` **solo con disegni di prova scritti da noi, mai loghi veri nel repo**; i loghi veri si provano solo nella sessione, fuori dal repo | Loghi nitidi per i negozi che hanno il logo solo in SVG, APK quasi invariato, i loghi restano scaricati dal sito del negozio da ogni telefono. |
| Colore automatico | Dall'icona del negozio (`image.IconColors`, scelta dell'utente del 14/11/2026), poi dal catalogo, poi dal nome. Si ignorano pixel trasparenti, bianchi, neri e grigi; vince la tinta con più superficie (fasce di 15°, pesate per saturazione), media pesata per saturazione²; meno del 4% di colore = nessun colore (logo in bianco e nero). Se il colore del catalogo (saturo) è almeno il 20% del colore del logo vince lui: nei loghi a due colori resta il colore del marchio (Lidl blu, non giallo). Solo per le icone, mai per le foto. Una tessera salvata ha il colore automatico se è quello del nome, del catalogo (attuale o `formerColors`) o della sua icona salvata (letta in background all'apertura del modulo); il colore automatico cambiato da solo non conta come modifica. Le tessere già salvate prendono il nuovo colore quando si salva il modulo o con "Aggiorna icona" | Nessuna libreria (niente `androidx.palette`), APK invariato; il colore corrisponde al logo anche per "Altro negozio" con icona e per i negozi futuri. |
| Backup | Zip scelto dall'utente via SAF, nessun permesso. Ripristino: se ci sono già tessere si chiede ogni volta "Aggiungi alle attuali" (stesso id: vince la versione con `updatedAt` più recente, a parità il telefono, statistiche d'uso unite; id diverso ma stesso numero+formato: doppione, resta il telefono) o "Sostituisci tutte" (scelta dell'utente). Niente password sul file e niente backup periodico (scelte dell'utente). Resta attivo anche l'Auto Backup di Android (`allowBackup`) | Zero dipendenze (`java.util.zip`); il formato tollera versioni future. |
| Sincronizzazione (fase 6b) | Un file di sincronizzazione scelto una volta dall'utente con il SAF (es. su Drive), aggiornato dall'app a ogni modifica e riletto all'apertura; due telefoni tenuti allineati (scelte dell'utente). Niente API di Google Drive né "Accedi con Google". Regole (`SyncMerge`): stesso id vince `updatedAt` più recente (a parità il telefono), statistiche d'uso unite; una cancellazione vince se successiva all'ultima modifica; stessa tessera aggiunta su due telefoni (id diversi, stesso codice, nuova da entrambe le parti) resta la creata prima. Le aperture in cassa non fanno partire la sincronizzazione. Un file che non è di CantaCard non viene mai sovrascritto | Nessuna libreria, nessun progetto Google Cloud, funziona con qualsiasi app di archiviazione. Ogni telefono tiene tutte le tessere: il file serve solo allo scambio, quindi una scrittura persa si recupera alla sincronizzazione successiva. |
| Accesso rapido | Scorciatoie: preferite, poi le più usate di recente, al massimo 4 (`CardQuery.sorted`), id = id della tessera, così anche quelle fissate in Home si aggiornano o si disattivano se la tessera sparisce. Due widget (scelta dell'utente): "Tessere preferite" (stesso ordine, fino a 2 righe da 4 secondo la dimensione) e "Tessera" (una a scelta, riconfigurabile). `ShowCardActivity` ha `taskAffinity` propria: aperta da scorciatoie e widget non chiude la lista o un modulo aperti. Widget con `AppWidgetProvider` + `RemoteViews` classici, niente Glance; nelle anteprime solo viste supportate dai RemoteViews (niente `View` generico) | Peso. |
| Visualizzazione tessera | `ShowCardActivity` separata e leggera | Apertura diretta da shortcut/widget; luminosità e schermo acceso limitati a quella finestra. |
| Schermate | Un'Activity per schermata (lista, tessera, modifica, scanner), risultati via `ActivityResultContract` | Niente libreria di navigazione; ogni schermata si apre da sola (shortcut, condivisione). |
| Letture fotocamera | Formati senza checksum robusto (Code 39/93, Codabar, ITF) confermati su 2 frame uguali | Evita letture sbagliate. Un frame su due è provato ruotato di 90°. |
| minSdk / target | minSdk 26, compileSdk 37, targetSdk 36 | minSdk 26 copre la quasi totalità dei dispositivi attivi (shortcut, icone adattive, `java.time`). compileSdk 37 è imposto dalle librerie Compose recenti. |
| Toolchain | AGP 9.1.1 (Kotlin integrato in AGP), Gradle 9.3.1, Kotlin 2.4.21, Compose BOM 2026.09.00 | AGP 9.1 è l'ultimo supportato da Android Studio Panda 2 installato; per salire (9.5+) va aggiornato Studio. Versioni in `gradle/libs.versions.toml`. |
| Aggiornamento app | Controllo a ogni avvio dell'app (una volta per processo, da `MainActivity.onStart`, in background a lista già mostrata) su `api.github.com/repos/LoLler111/CantaCard/releases`, **pre-release comprese**, bozze escluse; vale il `tag_name` (`v<versionName>`) più alto con un asset `.apk`. Riga sempre visibile (non chiudibile), **fissa sotto l'intestazione, fuori dalla griglia** (come primo elemento della griglia arrivava a lista già mostrata e la griglia, che resta ancorata alla prima tessera, la lasciava fuori schermo sotto l'intestazione: corretto nella 0.1.5), nascosta durante una ricerca. Al tocco si apre con `ACTION_VIEW` il `browser_download_url` dell'APK letto al controllo (mai un link fisso nel codice: si installa sempre direttamente l'ultima versione, saltando le intermedie); download e installazione li fanno il browser e Android. Senza rete o con errori il controllo non mostra nulla (scelte dell'utente) | Eccezione voluta alla regola "nessuna rete all'avvio": non blocca mai la lista né la visualizzazione delle tessere. Niente installazione dall'app né `REQUEST_INSTALL_PACKAGES`: nella 0.1.2 facevano segnalare l'app da Play Protect come dannosa (scelta dell'utente dopo la segnalazione). Ogni versione deve saper leggere i dati di qualsiasi versione precedente, perché si possono saltare aggiornamenti. Nella variante `play` il controllo non parte (`BuildConfig.UPDATE_CHECK = false`, R8 lo toglie): le norme del Play vietano gli aggiornamenti fuori dal Play Store. Per F-Droid andrà fatto lo stesso. |
| Aggiornamento catalogo | Controllo automatico in background, silenzioso, **a ogni apertura della scelta negozio** ("Aggiungi" o cambio negozio; dal 07/12/2026, prima era settimanale: scelta dell'utente), più "Aggiorna catalogo" nel menu della stessa schermata. Richiesta condizionale con l'`ETag` dell'ultima risposta elaborata (`If-None-Match`, salvato solo dopo aver scritto la copia nuova): file invariato = 304 senza contenuto. GitHub tiene il file in cache fino a 5 minuti dopo un push | Nessuna rete all'avvio; senza rete si usa sempre la copia locale e la lista non aspetta mai il controllo. Copia scaricata in `files/catalog/stores.json`, vince la `version` più alta. |
| Loghi dei negozi | **Mai ospitati su GitHub** (né nel repo né su Pages): l'app li scarica sempre dal sito del negozio, il campo `icon` del catalogo punta solo al sito del negozio (scelta dell'utente del 18/12/2026, dopo averne discusso). Controllo periodico `.github/workflows/icons-check.yml` (il 9 e il 23 di ogni mese, e a mano): `tools/sitecheck/icons.py` rifà le scelte di `SiteIconFetcher` e il colore di `IconColors` per ogni voce con un sito, `icons_diff.py` confronta con `tools/sitecheck/icons-state.json` (misura, origine, impronta, colore; per i siti che rifiutano Actions resta lo stato precedente) e, se un'icona sparisce, cambia fascia di misura (sotto 32, 32–95, almeno 96 px) o cambia colore, apre una PR sul branch `icons/update` con il riepilogo, lo stato e `icons-report.md`. Il merge aggiorna solo il riferimento: le correzioni al catalogo si fanno a mano | Ripubblicare marchi registrati da un repo pubblico a nome dell'utente espone a richieste di rimozione (che colpirebbero repo, catalogo e release) e alle norme del Play sulla proprietà intellettuale; un'icona già scaricata resta sul telefono, quindi un sito che cambia o non risponde tocca solo chi aggiunge quel negozio per la prima volta. |
| Icona | Solo la tessera (banda magnetica, faccia corallo che urla) inclinata di 8° con ombra leggera; le mani del concept iniziale sono state scartate dall'utente. Vector drawable in coordinate px (tessera 315–937 × 255–708), scala 0,085 (translate 0,79 / 13,07, centro a 54,54): a 0,07 la tessera sembrava piccola sul telefono (osservazione dell'utente), a 0,09 l'angolo in alto a destra arrivava a filo del tondo del launcher Pixel. Bocca a spicchio **curvo** (disegno dell'utente): faccia `M639,485 A99,99 0 1,0 646,610 A65,65 0 0,1 639,485 Z`, occhio in 557,501; lo spicchio dritto con la punta al centro somigliava a Pac-Man (marchio registrato Bandai Namco). Logo dell'intestazione `ic_logo` mostrato a 68 dp nella lista (52 dp fino al 17/12/2026). Niente PNG | Pochi KB, nitida a ogni densità. |
| Lingue | Italiano predefinito (`values/`), inglese in `values-en/`; `localeFilters = ["it", "en"]` | Elimina dall'APK le altre traduzioni delle librerie. Aggiungere ogni nuova lingua quando si traduce; ogni stringa nuova va scritta in entrambi i file. |
| Ordine della lista | Preferite sempre in cima. Ordine scelto **separatamente** per le preferite (`ListPrefs.favoritesOrder`, la prima volta uguale a quello di prima) e per le altre (`ListPrefs.sortOrder`): "Usate di recente" (predefinito), "Per nome" o "Personalizzato" (`SortOrder`, preferenze solo locali, scelte dell'utente). Con "Personalizzato" si riordina tenendo premuta una tessera nella griglia (`ui.list.GridReorder`: gesto preso nel passaggio `Initial`, così la griglia non scorre e la tessera non si apre al rilascio; solo con tutte le tessere in vista, solo nel suo gruppo) oppure con "Riordina" (`ui.list.ReorderList`, maniglia, azioni di accessibilità "Sposta su/giù"). Passando a "Personalizzato" un gruppo mai ordinato resta com'era (`CardQuery.freezeOrder`, in `changeOrder`). `Card.rank` è un `Double`: spostare una tessera tra due altre le dà la posizione a metà, così cambia (e si sincronizza) solo lei; si rinumera solo se mancano posizioni o non c'è spazio (`CardQuery.reorder`) | Nessuna libreria, sincronizzazione semplice. |
| Scorciatoie, widget, riquadro | Escludono le archiviate (`CardQuery.quickAccess`); in scorciatoie e widget le preferite seguono il loro ordine, poi le altre per uso recente (qualunque sia l'ordine delle altre); il riquadro rapido e lo scorrimento in `ShowCardActivity` seguono l'ordine della lista | |
| Tessere vicine | Facoltative, con **un interruttore per fonte** nelle impostazioni (scelta dell'utente del 07/12/2026): "Negozi delle catene" (A) e "Impara dove usi le tessere" (C). **A è acceso di default** (dall'11/12/2026, scelta dell'utente: è il punto in più rispetto alle altre app; vale anche per chi aggiorna e non l'aveva mai toccato, perché la preferenza si salva solo toccando l'interruttore; `Nearby.DEFAULT_STORES`), C resta **spento** all'inizio; la riga c'è se ne è acceso almeno uno; spegnere A cancella il file, spegnere C smette di annotare e di usare i luoghi ma non li cancella (`NearbySource`, `Nearby.setEnabled`). Il permesso di posizione **precisa** (l'approssimativa, ~2 km, non distingue i negozi) si chiede solo all'accensione nelle impostazioni o dall'**invito nella lista** (`ui.list.NearbyInvite`, `NearbyRow.invite`): con A acceso e senza permesso, al posto della riga "Qui vicino" un riquadro "Le tessere dei negozi qui vicino" con "Attiva" (chiede il permesso) e una × (spegne A); compare solo se c'è almeno una tessera attiva che i punti vendita possono riconoscere (`NearbyQuery.storesCanHelp`: negozio del catalogo o voce generica con `places`), mai con la lista vuota, con ricerca o filtri. Permesso negato o solo approssimativo dall'invito: A si spegne, così l'invito non torna. **Senza permesso niente download di `places.txt` e nessuna lettura della posizione**; dopo il sì la prima riga aspetta il download del file. Mai una richiesta di permesso all'avvio. Posizione col `LocationManager` del framework (niente Play Services): ultima nota se recente, altrimenti una richiesta singola; letta all'apertura di una tessera e **con la lista aperta**, **mai in background**, niente geofence né notifiche. **Con la lista aperta la posizione si segue** (dal 20/12/2026, richiesta dell'utente, uscito nella **0.4.21** (versionCode 32, 20/12/2026, note in `.github/release-notes/v0.4.21.md` e `play/release-notes/0.4.21.txt`), mai provato sul telefono, test sull'emulatore riusciti; `Locator.updates`, `requestLocationUpdates` del framework, al massimo una posizione ogni 15 s e dopo 25 m): la riga si ricalcola se ci si sposta di almeno 50 m o se arriva una posizione più precisa (`NearbyQuery.shouldUpdate`; non per un GPS che oscilla stando fermi in cassa), e la richiesta si toglie con `onListStop` (lista chiusa, app in background, schermo spento) o **dopo 3 minuti** dall'apertura della lista (`FOLLOW_MAX_MS`, scelta dell'utente: GPS mai acceso a lungo anche con la lista lasciata sullo schermo; riparte alla prossima apertura). Prima c'era un solo tentativo per apertura, con 15 s di attesa. Test `NearbyQueryTest.rowUpdatesOnlyAfterMovingOrBetterPrecision` e `NearbyRowTest.n4_rowFollowsTheLocationWhileTheListIsOpen`; informativa aggiornata (IT/EN). Riga "Qui vicino" **separata** sopra le tessere, con qualunque ordinamento (scelta dell'utente); dal 09/12/2026 (scelta dell'utente: fissa non gli piaceva) è il **primo elemento della griglia e scorre con le tessere** (sotto i filtri, che restano fissi), larga fino ai bordi dello schermo; se arriva a lista già mostrata e si era in cima, la griglia resta in cima per mostrarla (`requestScrollToItem(0)` chiamato nella composizione in cui la riga arriva, dal 10/12/2026: con lo `scrollToItem` in un `LaunchedEffect` la riga restava nascosta sopra, segnalato dall'utente; altrimenti resterebbe ancorata alla prima tessera e la riga finirebbe fuori schermo, come la riga degli aggiornamenti prima della 0.1.5): tessere attive, **preferite comprese** (dal 08/12/2026, scelta dell'utente: si vedono tutte le tessere dello stesso negozio), entro 150–300 m secondo la precisione, dalla più vicina e, a pari distanza, prima le preferite e poi le usate di recente; nascosta con ricerca e filtri. La posizione si chiede **subito** all'apertura della lista, in parallelo al caricamento, e la riga **compare appena arriva, anche tardi** (finché la lista è aperta; fino al 20/12/2026 al massimo 15 s, scelta dell'utente del 08/12/2026: con l'attesa di 2,5 s il GPS a freddo non rispondeva mai e la riga compariva solo al ritorno da una tessera); la richiesta si annulla quando la lista si chiude (`onListStop`). La posizione precisa letta da lista o tessera si riusa per 2 minuti. **A**: file dei punti vendita OSM **scaricato all'attivazione** da `raw.githubusercontent.com/.../main/places/places.txt` (non nell'APK, scelta dell'utente), ricontrollato al massimo ogni 14 giorni (dal 11/12/2026, scelta dell'utente, prima 30: `StorePlacesRepository.CHECK_INTERVAL_MS`; arriva con la versione successiva alla 0.4.9), cancellato alla disattivazione; generato due volte al mese (il 2 e il 16, dal 11/12/2026, scelta dell'utente; prima mensile) da `.github/workflows/osm-places.yml`, sempre sul branch `places/update` (una PR ancora aperta si aggiorna) (estratto Italia di Geofabrik + `tools/osm`), che **apre una pull request** con le differenze per catena (scelta dell'utente) e non la apre se il calo è sospetto (`check_places.py`: −10% in tutto o −30% per catena). Attribuzione ODbL nelle impostazioni. Overpass escluso: il server pubblico non vuole uso automatico. **C**: all'apertura di una tessera si annota il luogo (griglia di ~50 m, solo il giorno dell'ultima visita, una visita al giorno, max 6 luoghi per tessera, dimenticati dopo 400 giorni) solo se A non lo spiega già; un luogo **conta solo dopo due giorni diversi** (`LearnedPlaces.MIN_VISITS`, scelta dell'utente del 08/12/2026: una tessera aperta per caso a casa non compare lì). Una tessera nella riga solo per un luogo imparato si tiene premuta per **"Non mostrarla qui"** (scelta dell'utente): i suoi luoghi entro il raggio diventano nascosti (`CardPlace.hidden`, `"hidden": true` nel JSON dalla 0.4.1), non compaiono più e non si reimparano (riaprendola lì si aggiorna solo il giorno); nell'unione resta nascosto se lo è in una copia, e nel limite di 6 i nascosti restano per primi; li cancella solo "Dimentica i luoghi"; i luoghi vanno **anche in backup e sincronizzazione** (scelta dell'utente), uniti come le statistiche d'uso (non cambiano `updatedAt`, non fanno partire la sincronizzazione); "Dimentica i luoghi imparati" (`placesReset`) vale anche sugli altri telefoni | Nessuna dipendenza (APK quasi invariato), nessun dato a terzi, funziona offline dopo il primo download; C copre le catene regionali e "Altro negozio" che OSM non ha. |
| Importazione da altre app | Catima: colonne riconosciute per nome (formato 1 e 2), gruppi → etichette, `barcodeid` come contenuto del codice (il `cardid` diverso finisce nella nota), immagini `card_<id>_front/back/icon.png` convertite in WebP. Zip con password non supportati (`java.util.zip`): si chiede di esportare senza. Stocard: da fare solo con un file vero | Zero dipendenze. |
| Condivisione tra persone | Link con i dati dopo il `#` + lo stesso link come QR (`data.SharedCard`), pagina `docs/t/` che riapre l'app con un link `intent:`; nessun file allegato, nessun server. Solo negozio, nome, numero, formato e colore scelto a mano (scelta dell'utente del 10/12/2026) | Funziona con qualsiasi app di messaggi e di persona anche offline; zero dipendenze. I link restano validi per sempre: **non cambiare il formato in modo incompatibile** (`v` per le versioni future, campi sconosciuti ignorati) né spostare la pagina. |
| Grafica delle feste | Dall'8 dicembre al 6 gennaio, **per tutti, senza impostazioni** (scelte dell'utente del 12/12/2026): cappello sulla faccia del logo della lista e sull'angolo delle tessere della lista, neve che scende sulla lista, fiocchi fermi nelle altre intestazioni verdi. La neve è un `Canvas` senza gesti né semantica (tocchi, scorrimento e TalkBack arrivano alle tessere), ~30 aggiornamenti al secondo letti solo nel disegno, ferma con le animazioni tolte in Android; fiocchi bianchi con un bordo verde leggero per vedersi sullo sfondo chiaro. **Mai nella schermata della tessera** (il codice deve leggersi in cassa), né in widget, scorciatoie, schermata di avvio o icona del launcher (cambiarla per data richiede `activity-alias`, che alcuni launcher gestiscono male) | Logo e neve vettoriali e Canvas (pochi KB); i sei cappelli delle tessere sono WebP (~53 KB, accettati dall'utente perché sono disegni cartoon, non ricalcabili in vettoriale); nessuna rete; la cassa resta com'è. |
| Novità dell'app | Pagina nell'app con i testi nell'APK, pallino sul ⋮ e sulla riga "Novità", etichetta "Nuovo" sulle funzioni nuove; mai finestre all'avvio, mai nella schermata della tessera (scelte dell'utente del 10/12/2026) | Mostrare una tessera in cassa resta immediato; nessuna rete, nessuna notifica, nessun permesso. |
| Test sull'emulatore | Su GitHub Actions (la sessione cloud non ha l'SDK), solo a mano e prima di ogni release, su API 26 e 36 (scelte dell'utente del 17/12/2026); controllano soprattutto che il codice mostrato in cassa si legga dallo schermo | Nessun peso sull'APK; prova le parti che i test JVM non vedono (Canvas, AtomicFile, Compose, finestra). **Ogni funzione nuova importante in cassa: aggiungere un test in `app/src/androidTest/`**, con dati inventati e senza rete. |
| Tessere col telefono bloccato | Facoltative e spente di default, solo dal riquadro rapido, tutte le attive tranne le personali, sola lettura (scelte dell'utente del 17/12/2026); schermata separata (`LockedCardActivity`) invece di `showWhenLocked` su `ShowCardActivity` | Chi prende il telefono vede i codici ma non può modificare, cancellare o condividere; codice fiscale mai senza sblocco; una tessera o un modulo aperti prima non finiscono sopra il blocco. |
| Cestino e «Annulla» | Elimina sposta la tessera nel **cestino per 30 giorni** (`Card.trashedAt`, `Card.TRASH_DAYS`), con la conferma di prima (testo nuovo); nella lista una barra "Annulla" per 10 s dopo Elimina o Archivia dalla tessera (`Undo` in `Trash.kt`, `SnackbarHost` della lista, verde scuro con "Annulla" corallo); pagina `TrashActivity` (`ui.trash.TrashScreen`) dal menu ⋮ della lista, **solo se il cestino non è vuoto**, con Ripristina, "Elimina per sempre" e "Svuota il cestino" (scelte dell'utente del 19/12/2026). Il cestino va anche nella sincronizzazione (stesse regole delle modifiche: vince `updatedAt`), **non nel backup**; ripristinando un backup una tessera del cestino presente nel backup torna attiva, con "Sostituisci tutte" il cestino si svuota. Scadute: cancellate all'avvio e all'apertura del cestino (`purgeExpiredTrash`), con le immagini | Una tessera eliminata per errore in cassa si recupera; niente dipendenze né dati nuovi fuori dal telefono. |
| Moduli | Un solo modulo `:app` | Progetto piccolo, multi-modulo non porta benefici. |
| Varianti | Dimensione `store`: `github` (APK delle GitHub Releases, con il controllo aggiornamenti) e `play` (AAB per Google Play, senza; e senza il link al repo GitHub nella riga "Versione" delle impostazioni, che lì mostra solo "Licenza GPL-3.0": `BuildConfig.SOURCE_LINK`, scelta dell'utente del 10/12/2026). Stesso `applicationId`, stesso `versionCode`, stessa firma | Si passa da un canale all'altro senza disinstallare e senza perdere le tessere. |

## Idee da tenere da conto

Approvate come idea dall'utente il 23/12/2026, **non ancora fatte** né decise nei dettagli:

- **Il tuo anno in tessere**: riepilogo di fine anno (es. quante volte ogni tessera, la più trascurata)
  come immagine da condividere, calcolato solo sul telefono. Oggi c'è solo il totale (`useCount`):
  servono conteggi per mese, da iniziare a salvare prima del riepilogo (da gennaio 2027 per averne uno
  completo a fine 2027). È un dato nuovo: informativa e file in `compat/` da aggiornare. Nell'unione tra
  telefoni `SyncMerge` tiene il massimo di `useCount`, non la somma: da decidere come unire i mesi.
- **Grafica di Carnevale** (coriandoli, come le feste di Natale): da fare **all'avvicinarsi del
  Carnevale** (scelta dell'utente), non prima. Nel 2027 giovedì grasso è il 4 febbraio e martedì grasso il
  9 (rito ambrosiano: fino a sabato 13). La data cambia ogni anno con la Pasqua, quindi `ui.Festive`, che oggi
  guarda solo mese e giorno, dovrà calcolarla. Altre feste (Ferragosto, Halloween) semmai dopo.

## Struttura prevista

```
CantaCard/
├── CLAUDE.md
├── catalog/
│   └── stores.json            # sorgente unica del catalogo: inclusa negli asset dell'APK
│                              # (srcDir Gradle) e servita raw da GitHub per l'aggiornamento
├── places/
│   └── places.txt             # punti vendita OSM, farmacie e biblioteche (tessere vicine): solo
│                              # servito raw, MAI nell'APK
├── tools/
│   ├── osm/                   # punti vendita da OSM e All The Places (extract, atp, merge, match, check_places)
│   ├── sitecheck/             # verifica dei siti delle catene candidate (check.py), misura e colore
│   │                          # delle icone dei negozi (icons.py, icons_diff.py, icons-state.json)
│   └── screenshots/           # screenshot del Play su emulatore, con tessere inventate (take.sh, cards.py)
├── play/                      # Google Play: procedura (README), testi della scheda, grafica, screenshot
├── .github/workflows/         # build.yml (test e build), emulator.yml (test sull'emulatore, a mano e
│                              # prima della release), release.yml, osm-places.yml (il 2 e il 16,
│                              # apre una PR), site-check.yml, icons-check.yml (il 9
│                              # e il 23, apre una PR)
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── res/values/strings.xml   # tutte le stringhe UI, in italiano
│       └── java/dev/cantacard/
│           ├── CantaCardApp.kt      # Application + container dipendenze
│           ├── MainActivity.kt      # lista, aggiunta, impostazioni
│           ├── ShowCardActivity.kt  # visualizzazione tessera
│           ├── data/                # Card, CardRepository (JSON), Catalog, Backup (zip)
│           ├── barcode/             # generazione e scansione (ZXing)
│           ├── image/               # favicon fetcher, ridimensionamento WebP, loader, crop
│           ├── ui/                  # schermate Compose, tema
│           ├── nearby/              # tessere vicine: posizione, punti vendita OSM, riga "Qui vicino"
│           ├── shortcuts/           # app shortcuts dinamiche
│           └── widget/              # widget RemoteViews
├── gradle/libs.versions.toml
└── build.gradle.kts / settings.gradle.kts / gradlew
```

## Modello dati

- `Card`: `id` (UUID), `name`, `storeId?`, `number`, `format` (nome dell'enum ZXing, es. `"EAN_13"`,
  mai l'ordinal), `color`, `image?` (nome file), `favorite`, `lastUsed`, `useCount`, `createdAt`, `note?`, `updatedAt` (ultima modifica dell'utente: salvataggio e preferita, non l'apertura in cassa; 0 = sconosciuta).
  Dalla 0.2.0: `backImage?` (foto del retro, `files/images/<id>-back-<versione>.webp`, nel backup
  `images/<id>-back.webp`), `expiry?` (data ISO `yyyy-MM-dd`), `labels` (lista, senza doppioni),
  `archived`, `rank?` (ordine personalizzato). Dalla 0.4.0: `places` (luoghi imparati, oggetti
  `{"lat","lon","n","day"}`) e `placesReset` (epoch day dell'ultimo "Dimentica i luoghi"). Dalla 0.4.3:
  `siteIcon` (l'immagine è l'icona scaricata dal sito, `"siteIcon": true`). Dalla versione dopo la 0.4.19:
  `trashedAt` (nel cestino da quel momento, epoch ms; nel cestino la tessera è anche `archived`, così le
  versioni precedenti la mostrano tra le archiviate invece che tra le attive). Scritti nel JSON solo se diversi dal default: le
  versioni precedenti li ignorano. **Ogni cambio di formato: aggiungere i file della nuova versione
  in `src/test/resources/compat/` e i test in `DataCompatibilityTest`, senza togliere i vecchi.**
- Salvataggio: `files/cards.json` = `{"version": 1, "cards": [...], "deleted": [{"id", "at"}]}` (cancellate, per la sincronizzazione); immagini in `files/images/<id>-<versione>.webp` (nome nuovo a ogni sostituzione, la vecchia si cancella; provvisorie in `cache/edit-images/`).
- Lettura tollerante: campi sconosciuti ignorati, campi mancanti con default, un record corrotto non
  deve bloccare gli altri.
- Si salva **sempre** il formato del codice oltre al numero.

## Funzioni

1. **Lista tessere**: griglia/lista con immagine o iniziale colorata, ricerca, preferite in cima,
   poi ordinamento per uso recente.
2. **Visualizzazione**: codice grande su sfondo bianco con quiet zone abbondante, luminosità al massimo
   (`WindowManager.LayoutParams.screenBrightness = 1f`, nessun permesso) e `FLAG_KEEP_SCREEN_ON`
   finché è aperta, numero leggibile sotto.
3. **Aggiunta**: negozio da catalogo con ricerca (stile Google Wallet) con voce "Altro negozio" sempre
   visibile; poi scansione offline o inserimento manuale con scelta del formato. Il formato rilevato
   dalla scansione prevale su quello suggerito dal catalogo. **Doppioni** (dalla 0.1.6, richiesta
   dell'utente): prima di salvare, se c'è già una tessera con lo stesso numero (spazi e maiuscole
   ignorati) per lo stesso negozio (stesso `storeId`, oppure stesso nome per "Altro negozio"),
   il dialogo "Tessera già presente" chiede "Aggiungi comunque" / "Annulla" (`CardQuery.findDuplicate`).
   In modifica avvisa solo se è la modifica a creare il doppione. Dalla 0.5.0 una
   UPC-A vale come l'EAN-13 con lo `0` davanti (`CardQuery.numberKey`, usato anche per le tessere
   ricevute e «Più tessere da una foto»): le tessere salvate prima della 0.4.18 si riconoscono senza
   modificarle.
4. **Immagine**, in ordine di preferenza:
   1. icona dal sito del negozio, scaricata una volta alla scelta: prima l'eventuale `icon` del
      catalogo, poi manifest PWA → apple-touch-icon →
      `link rel="icon"` → `/favicon.ico` (solo HTTPS, timeout brevi, limite di dimensione, SVG scartati);
   2. foto del fronte della tessera con ritaglio;
   3. galleria tramite Photo Picker (nessun permesso storage);
   4. immagine condivisa da altre app (`ACTION_SEND` `image/*`);
   5. ripiego: iniziale su colore scelto dall'utente.

   Sempre ridimensionata a ~256 px WebP e salvata in locale.
   **Vietato**: scraping di Google ed endpoint favicon non ufficiali (Google s2, DuckDuckGo, ecc.).
5. **Backup/ripristino** via Storage Access Framework (l'utente sceglie dove: Drive, OneDrive, ...).
   File `.zip` con `cantacard.json` (`formatVersion`, `exportedAt`, tessere) + `images/<id>.webp`.
   Il ripristino deve gestire versioni future del formato senza crash (campi sconosciuti ignorati,
   errori isolati per singola tessera, avviso se `formatVersion` è più recente).
6. **Accesso rapido**: app shortcuts dinamiche per le preferite, poi widget.

## Catalogo negozi

- `catalog/stores.json`: `{"version": N, "stores": [{ "id", "name", "aliases": [], "domain",
  "color": "#RRGGBB", "format", "countries": ["IT"], "icon"? }]}`.
- `icon` (facoltativo, dalla versione 5, scelta dell'utente): indirizzo HTTPS di un'immagine del logo
  **sul sito del negozio** (stesso dominio o sottodominio, mai servizi di terzi; SVG accettati dalla versione 17 del catalogo, disegnati dall'app), provato
  prima della ricerca automatica; serve per i siti che dichiarano solo icone SVG. Bordi trasparenti
  tagliati e logo centrato su un quadrato trasparente (resta un'icona nel tondo bianco, non una foto).
  Stessa cache per dominio delle altre icone. Un indirizzo non valido viene ignorato (il test
  `bundledCatalogIsValid` lo segnala). Prima solo CTS (`cts_logo_350x100.png`, l'`og:image` del sito), dalla versione 13 altri 11 negozi, dalla 14 altri 5.
  Le versioni dell'app prima della 0.1.6 ignorano il campo.
  Un `.svg` è accettato solo se l'indirizzo chiede la conversione (`format=png`/`jpg`/`webp`, come
  Shopify: Benetton, Dan John, Flying Tiger), dalla 0.4.13; prima l'app li scartava. I test dichiarano
  `catalog/stores.json` come input (in `app/build.gradle.kts`): prima un catalogo cambiato non
  rifaceva i test (presi dalla cache), così il catalogo versione 14 era passato su main con il test rotto.
- Incluso nell'APK; aggiornamento opzionale scaricando lo stesso file raw da questo repo GitHub.
  Si usa la copia con `version` più alta tra inclusa e scaricata; senza rete si usa sempre la copia locale.
- Prima versione: 40–50 catene italiane (supermercati, profumerie, elettronica, abbigliamento,
  carburanti). **Se un dominio o un formato non è certo, lasciarlo vuoto/segnalarlo: mai inventarlo.**
- Ampliamento (versione 3, scelta dell'utente): 27 catene regionali e di settore aggiunte solo se il dominio risponde con il sito della catena **e** il sito cita la tessera fedeltà (es. Il Castoro "Fidelity Card", Pewex "Carta IN", Oasi Tigre "Carta Unika", Sigma "Prèmiaty"). Scartate per dominio incerto o irraggiungibile: Sisa, Tosano, Elite, Tuodì, U2, Sidis, Mercatò, Scarpe&Scarpe; GameStop Italia ora è GameLife. Colori: da `theme-color` o dai colori più usati nel sito; dove non c'era un colore chiaro (Ethos, Kiabi) grigio neutro `#37474F`.
- Versione 4 (13/11/2026, elenco dell'utente, stesse regole): PittaRosso, Action (carta cliente digitale nell'app), UCI Cinemas (myUCI), Sport85 (85FAN), Stroili, Nuvolari, Casabalò e le insegne del consorzio romano GROS con tessera verificata (CTS, PIM, IperTriscount, DEM, MA, Sacoph, Idromarket; con Castoro e Pewex hanno l'alias "Gros"). Scartate: Top Supermercati (aggiunto poi nella versione 6), Effepiù e Ipercarni (GROS, nessuna tessera citata nel sito), Scarpe&Scarpe (certificato del sito non verificabile), Stellazeta (nessun sito ufficiale trovato; `stellazeta.com` rimanda a un altro sito). Panorama era già alias di Pam, Conbipel già presente.
- Versione 5 (14/11/2026): `icon` per CTS, il cui sito offre il logo solo come SVG (anche come
  `/favicon.ico`). KIKO, Piazza Italia e Pittarello restano senza: nessun PNG del logo sul loro sito.
  Nella stessa versione colori corretti per 25 negozi il cui colore non corrispondeva al logo
  (segnalazione dell'utente), confrontandolo con il colore calcolato dall'icona del sito con lo
  stesso algoritmo dell'app: Esselunga, Pam, Despar, Famila, Alì, A&O, Dok, Pan, Idromarket, Tigotà,
  Acqua & Sapone, Ethos, Bottega Verde, Yves Rocher, Unieuro, Trony, OVS, Upim, Tezenis, Conbipel,
  Sport85, Risparmio Casa, Action, Casabalò, Enilive. Lasciati com'erano i loghi a due colori in cui il
  colore del catalogo c'è già (Lidl, Conad, MD, Pewex, UCI, DEM, Sigma, Oasi Tigre) e quelli non
  verificabili (sito che non risponde a un client generico o icona solo SVG/WebP: Bennet, Aldi, Unes,
  Iperal, Sole 365, CTS, Sephora, Douglas, KIKO, Marionnaud, H&M, Decathlon, Piazza Italia, Kiabi,
  Pittarello, PittaRosso, Leroy Merlin, Bricocenter) o dubbi (Stroili, Kasanova, Arcaplanet, Sacoph,
  Decò, Toys Center). `formerColors`: i colori precedenti di un negozio, così una tessera salvata col
  vecchio colore automatico resta "automatica" e segue quello nuovo (**quando si cambia un colore,
  aggiungere il vecchio a `formerColors`**). Le versioni precedenti dell'app ignorano il campo.
- Versione 6 (07/12/2026, richiesta dell'utente): Top Supermercati (insegna GROS, alias "Top" e
  "Gros"), dominio `topsupermercati.it` (sito ufficiale trovato con la ricerca web; non raggiungibile
  dall'ambiente cloud, quindi colore grigio neutro `#37474F` da verificare: il colore vero arriva
  comunque dall'icona del sito). La "Fidelity Card" risulta da DoveConviene, non dal sito.
  Verificato nella versione 7 con `tools/sitecheck`: il sito cita il "Programma fedeltà", colore
  dall'icona `#E40F1B` (il grigio in `formerColors`).
- Versione 7 (07/12/2026, catene trovate nei dati OSM, stesse regole, verificate con
  `tools/sitecheck` su GitHub Actions): Todis (`todis.it`, "App Todis" è il programma fedeltà), Prix
  (`prixquality.com`, "carta Fedeltà Digitale" nell'app) e Sisa (`supersisa.com`, sito indicato
  dall'utente, "Sorrisi Card"; il dominio nudo risponde 403, `www.` sì) e ARD Discount
  (`arddiscount.it`; la tessera è nell'app, come Action: confermato dall'utente), colore dall'icona del
  sito con l'algoritmo dell'app. Scartate: In's Mercato e Dpiù (**non hanno una tessera fedeltà**,
  confermato dall'utente; il sito di Dpiù ha anche un certificato non verificabile).
- Versione 8 (09/12/2026, richiesta dell'utente): Maury's (grandi magazzini non alimentari), dominio
  `maurys.it` indicato dall'utente e verificato con `tools/sitecheck` ("sito ufficiale Maury's", cita
  la "Maury's Fidelity App"; alias `Maury's Fidelity`, in `SKIP` di `tools/osm/match.py`). Colore
  blu (scelta dell'utente) preso dall'icona del sito, `#093167`. I punti vendita
  arrivano da soli con il prossimo `places/places.txt` (workflow `osm-places.yml`).
- Versione 9 (10/12/2026, segnalata da un tester): Opportunity (detersivi e casalinghi, negozi in
  Campania e Lazio, anche in franchising), dominio `opportunityitalia.it` (confermato dall'utente) e
  verificato con `tools/sitecheck` (pagina "Fidelity card", punti "OPPOPUNTI"; nei negozi affiliati
  punti e premi valgono solo dove è stata fatta la tessera). Alias `Opportunity Italia`. Colore
  dall'icona del sito, `#1B477E` (l'utente lo voleva "blu non troppo scuro"). In `tools/osm/match.py`
  "opportunity" è in `EXACT_ONLY`: a Napoli esiste anche "Opportunity Shop", che non è certo sia
  la stessa catena.
- Versione 10 (10/12/2026, richiesta dell'utente): 44 catene dai marchi OSM più diffusi non ancora
  nel catalogo (`tools/osm/report.md`), siti verificati con `tools/sitecheck` (su Actions e, con la
  rete completa dell'ambiente cloud, anche dalla sessione). Domini dalla ricerca web (Ekom
  `ekomdiscount.it`, Mercatò `mymercato.it`) o provati e confermati dal titolo della pagina.
  **A** (il sito cita tessera o programma fedeltà): Mercatò, Giunti al Punto (GiuntiCard), L'Isola dei
  Tesori (Isola Club), Thun (THUN Lovers), Caddy's, Primigi, NAU!, Brico OK (Club Card), L'Erbolario,
  Motivi, Oltre, Dan John, Primadonna, Calliope. **B** (programma citato, non è certo che ci sia una
  tessera da mostrare in cassa): Carpisa, Geox, Foot Locker, GrandVision, Liu Jo, Deichmann, Pepco,
  Flying Tiger Copenhagen, Ekom. **D** (il sito non cita nessuna tessera, **aggiunte per scelta
  dell'utente**, eccezione alla regola della versione 3): Original Marines, Happy Casa, TEDi, Jean
  Louis David, Shell, Europam, Luisa Spagnoli, NKD, Wycon. Colore dall'icona del sito; grigio neutro
  `#37474F` per i loghi in bianco e nero o solo SVG (Brico OK, Motivi, Oltre, Dan John, Primadonna,
  Calliope, Carpisa, Geox, Foot Locker, Liu Jo, Flying Tiger, Luisa Spagnoli, Wycon; Motivi e Oltre
  hanno in `/favicon.ico` un'icona verde vecchia del gruppo, non il logo). Nuovi gruppi nel file:
  ottica e servizi (GrandVision, NAU!, Jean Louis David). In `tools/osm/match.py`: nomi di programmi
  in `SKIP`, nomi brevi o generici in `EXACT_ONLY` (es. "mercato", "oltre", "shell").
  **C** (sito che rifiuta un client
  generico, quindi tessera non verificata e niente icona nell'app; **aggiunte per scelta
  dell'utente**, tutte in grigio neutro): Goldenpoint, Salmoiraghi & Viganò, Pandora, Swarovski,
  Timberland, Tally Weijl, Bluespirit, Guess (403), Bata, AW LAB (nessuna risposta), Tamoil e
  Scarpe&Scarpe (certificato non verificabile). Repsol esclusa: la rete italiana è stata venduta a
  Tamoil nel 2021 (in OSM restano distributori col vecchio marchio).
- Versione 11 (10/12/2026, richiesta dell'utente): **"Altre tessere"**, voci che non sono negozi
  (`"generic": true`, dominio vuoto, quindi nessuna icona dal sito; colore scelto da noi; alias anche
  in inglese per la ricerca): `tesserasanitaria` (formato `CODE_39`: il codice a barre sul retro
  della tessera sanitaria è il codice fiscale in Code 39; `personal`, `places: pharmacy`),
  `ricetta` (promemoria della ricetta elettronica; `personal`, `places: pharmacy`), `biblioteca`
  (`places: library`), `palestra`, `musei`, `universita` (`personal`), `donatore` (`personal`),
  `associazione`. Campi nuovi, ignorati dalle versioni precedenti dell'app (che mostrano queste voci
  in mezzo ai negozi): `generic` (sezione "Altre tessere"), `personal` (avviso su "Condividi"),
  `places` (categoria di luoghi in `places.txt`, `[a-z0-9_]+`, mai uguale a un id: lo controllano
  `bundledCatalogIsValid` e `match.py`; categorie note in `CATEGORIES` di `tools/osm/match.py` ed
  `extract.py`). In `tools/osm/match.py` le voci `generic` non si abbinano per nome ("Farmacia",
  "AVIS" non sono insegne). **Nessun logo ufficiale** per la tessera sanitaria: oltre alla regola
  "nessun logo nell'APK", l'emblema della Repubblica e i marchi del Ministero/Sistema TS non sono
  usabili da un'app privata. Al loro posto (11/12/2026, richiesta dell'utente) un **simbolo disegnato
  da noi**: campo `symbol` (`[a-z0-9_]+`), oggi solo `"health"` = cuore celeste con croce bianca
  arrotondata (`res/drawable/symbol_health.xml`; non la croce rossa, emblema protetto).
  `image.StoreSymbols` lo disegna a 256 px e il modulo lo salva come icona della tessera quando si
  sceglie la voce (come l'icona dal sito, `siteIcon`), così compare anche in widget, scorciatoie,
  backup, sincronizzazione e nelle versioni dell'app che non conoscono il campo; nella scelta del
  negozio è su un tondo chiaro del colore della voce. Un simbolo sconosciuto all'app resta
  l'iniziale; `bundledCatalogIsValid` controlla che quelli del catalogo siano inclusi. Colore della
  tessera sanitaria **celeste `#3591D5`** (scelta dell'utente, come la tessera vera; verde
  `#2E7D32` in `formerColors`).
- Versione 12 (13/12/2026, segnalazione dell'utente: Sisa mostrava il logo di Sigma): dominio di Sisa
  portato a `www.supersisa.com`. Il dominio nudo `supersisa.com` reindirizza (301) a
  `www.supersigma.com`, anche per `/favicon.ico`, e il fetcher seguiva il redirect scaricando l'icona
  di Sigma; `www.supersisa.com` risponde con le sue icone (`cropped-sisa-appicon-*`). Cambiando il
  dominio cambia anche la chiave della cache: le tessere Sisa con l'icona del sito si correggono da
  sole all'apertura (`SiteIconRefresher`), insieme al colore automatico.
- Versione 13 (13/12/2026, richiesta dell'utente: icone a bassa definizione): `icon` per 11 negozi la
  cui icona automatica era piccola (sotto 32 px) o media (32–95 px): Dok, Carpisa, Tezenis, Sacoph,
  Crai, Happy Casa, Motivi, Oltre, Opportunity, Stroili (favicon 196 px: l'app prendeva quella da
  48 px) e Toys Center (apple-touch 152 px invece di 60 px). Negozi trovati con
  `tools/sitecheck/icons.py` (job "icons" del workflow "Verifica siti catene", avviato a mano: rifà
  le scelte del fetcher per ogni negozio del catalogo e propone immagini del sito che possono fare
  da logo); **ogni logo scelto guardandolo**, perché le immagini trovate in automatico sono spesso
  banner o altri marchi (Unes "24 giorni vincenti", Esselunga "Olivia", Dok "Così Comodo", logo
  bianco di Original Marines). Scartati: Despar e Iper (logo su server di terzi), Primigi (logo del
  50° anniversario), Idromarket (logo insieme ad altri), Deichmann (striscia troppo sottile). Restano
  con l'icona piccola, senza un logo sul sito: Esselunga, Despar, Penny, Tigros, Iper, Calzedonia,
  Intimissimi, Sport85, Yves Rocher, Mondadori, Giunti al Punto, Original Marines. Gli indirizzi
  di Demandware e di Next.js (Tezenis, Motivi, Oltre, Stroili, Crai) contengono una versione che
  può cambiare: se non rispondono più, l'app torna alla ricerca automatica (rifare il controllo).
- Versione 14 (14/12/2026, richiesta dell'utente): `icon` per 5 negozi con il sito su **Shopify**
  (immagini in `/cdn/shop/files/`, sul dominio del negozio). Il server delle immagini di Shopify
  ridimensiona su richiesta (`width=N`, mai oltre l'originale) e converte gli SVG in PNG
  (`format=png`): Terranova (icona "TRN", `width=256`, prima 32 px), Wycon ("W", 200 px, prima 32),
  Flying Tiger (scritta "flying tiger copenhagen" dall'SVG; scelta tra scritta e "t" con gli occhi
  fatta da noi, l'utente non ha indicato preferenze), Benetton (riquadro verde dall'SVG) e Dan John
  (scritta dall'SVG). Restano senza un logo usabile: solo SVG su siti non Shopify (Esselunga, Penny,
  Sport85, Yves Rocher, IKEA, Kasanova, Thun: servirebbe una libreria SVG, ~100 KB, non decisa),
  solo icona piccola (Tigros, Calzedonia, Mondadori, Giunti al Punto, Yamamay, Decò), logo su
  server di terzi (Iper, Despar), solo logo bianco (Original Marines), icone dichiarate ma
  inesistenti (Pam, 404). Idea per l'app, non fatta: per gli indirizzi `/cdn/shop/` chiedere
  `width=256` al posto della copia piccola dichiarata, tornando all'indirizzo originale se non risponde.
  (La libreria SVG "non decisa" qui sopra è stata sostituita dal lettore proprio della versione 17.)
- Versione 15 (16/12/2026, richiesta dell'utente): Giorgelle ("Negozio di bellezza", profumerie ai
  Castelli Romani: Ariccia, Genzano, Albano, Frascati, Morena e Pomezia, elencati nel sito), dominio
  `giorgelle.it` trovato con la ricerca web e confermato dal sito (`giorgelle.com` e
  `profumeriagiorgelle.it` non rispondono). Il sito al 16/12/2026 è una pagina "Coming Soon" col
  volantino di Natale e **non cita una tessera fedeltà**: aggiunta per scelta dell'utente, come le
  catene **D** della versione 10. `icon` = logo PNG del sito (1012×272; la favicon da 256 px ha il
  logo piccolo in mezzo a margini bianchi), su un indirizzo di asset che può cambiare quando il sito
  nuovo sarà online (in quel caso l'app torna alla ricerca automatica: rifare il controllo). Colore
  dal logo con l'algoritmo dell'app, `#F92F37`. Alias `Profumeria Giorgelle`. Nella stessa versione
  (richiesta dell'utente) Sorelle Ramonda (abbigliamento), sito `www.sorelleramonda.com` (il dominio
  nudo reindirizza lì; `.it` non risponde); la home non cita una tessera fedeltà, aggiunta per scelta
  dell'utente; icona automatica "SR" 84×84 (`sr-apple-touch-icon.png`), colore `#E30713`; alias `Ramonda`.
- Versione 16 (16/12/2026, richiesta dell'utente; la 15 era già su `main`): Nuna Lie (abbigliamento donna), sito `nunalie.it` (Shopify), che cita il
  "Programma fedeltà Nuna Lie Awards" (`/pages/programma-fedelta-nuna-lie-awards`) e "Trova un
  negozio". `icon` = favicon "N" chiesta con `width=256` (Shopify la dà a 180 px invece di 32); il
  rosa del fondo è poco saturo e l'algoritmo dell'app non ne ricava un colore, quindi vale quello del
  catalogo, `#E2BEC0` (tessera chiara, testo scuro). Alias `Nunalie`, `Nuna Lie Awards`.
- Versione 17 (16/12/2026, richiesta dell'utente; preparata come "15" e "16" su un branch mentre su `main`
  uscivano le 15 e 16 qui sopra, poi unite): `icon` **SVG** (disegnati dall'app, vedi "Loghi
  SVG" nelle decisioni) per Esselunga (`/media/icons/LOGO%20ESSE.svg`), Penny, IKEA, Kasanova,
  Sport85 e Yves Rocher, e PNG convertiti da Shopify per KIKO (`us.kikocosmetics.com`, il sito
  italiano non è su Shopify) e Pittarello (la "P" nel tondo rosso). Ogni logo provato con il
  lettore dell'app (in locale, su JVM) e confrontato con Chromium. Indirizzi senza il numero di
  versione dove il sito lo permette (Kasanova, Sport85). Kasanova: dominio portato a
  `kasanova.com` (`kasanova.it` reindirizza lì, e il logo deve stare sul dominio del negozio).
  Colori allineati al logo: Esselunga **blu `#00205B`** (prima rosso `#E22D33`, dalla favicon; ora
  il logo è la scritta blu; scelta dell'utente del 16/12/2026: logo nitido con le tessere blu,
  invece della favicon piccola con le tessere rosse) e Yves Rocher `#014F2E`, i vecchi in `formerColors`. Restano esclusi
  Piazza Italia (logo solo dentro la pagina, nessun file) e Thun (logo bianco, invisibile sul tondo
  bianco). Gli altri negozi "solo SVG" della versione 14 andranno guardati uno per uno.
- Sempre nella versione 17 (16/12/2026, richiesta dell'utente: giro sulle icone piccole con
  `tools/sitecheck/icons.py`, ogni logo guardato e, se SVG, disegnato col lettore dell'app): `icon`
  per Aldi (apple-touch 180 px), Bata (favicon 96 px, prima 16; indirizzo Demandware con versione),
  Calliope e Yamamay (SVG convertiti da Shopify), Ethos (PNG nero 500×145), Idromarket
  (android-chrome 512 px), Salmoiraghi & Viganò (apple-touch 180 px), Calzedonia, la Feltrinelli,
  Sephora e Piazza Italia (SVG; Piazza Italia ha la "Z" in `/favicon.svg`). Bata: colore dal logo
  `#E00117` (il grigio in `formerColors`). Aldi resta `#1C2C6C` nel catalogo, ma il logo del sito ha
  solo le strisce celesti, quindi le tessere con l'icona diventano celesti (già così con la favicon
  di prima). Senza soluzione: AW LAB (logo solo dentro la pagina), Despar e Iper (server di terzi),
  Intimissimi e Original Marines (logo bianco), Deichmann, Decò, Mondadori, Tigros, Pam, Giunti al
  Punto (nessuna immagine più grande di 57 px), Primigi (logo del 50°), Pan (solo altri marchi). I
  siti che rifiutano la sessione cloud (403: Coop, Carrefour, H&M, Decathlon, Kiabi, Leroy Merlin,
  Pandora, Sigma, Timberland, Zara, …) vanno guardati dal job "icons" su Actions o dall'emulatore.
- Versione 18 (17/12/2026, richiesta dell'utente su segnalazione di altri): **Dpiù**, scartato nella
  versione 7 perché senza tessera. Ora la tessera esiste almeno in parte: l'app **IDLA** (App Store
  `id1598558139`) tiene sul telefono la carta dei supermercati Dpiù da mostrare in cassa, ma è
  confermata solo per i negozi della zona di Livorno (Livorno, Cecina, San Pietro in Palazzi), non
  per tutta la catena. Dominio `dpiu.it` (stesso del controllo di dicembre); il certificato del sito
  continua a non essere verificabile, quindi niente icona nell'app, come Tamoil e Scarpe&Scarpe
  (gruppo **C** della versione 10). Colore = rosso della "D" del logo (dall'immagine mandata
  dall'utente), `#E00817`. Alias `Dpiu`, `D più`, `IDLA` (in `SKIP` di `tools/osm/match.py`). 157 negozi in OSM (`tools/osm/report.md`).
- Versione 19 (17/12/2026, sito indicato dall'utente): dominio di Dpiù portato a `d-piu.com`
  (titolo "Homepage - DPiù", ricerca dei punti vendita; il dominio nudo va su `www.`), al posto di
  `dpiu.it`, che ha un certificato non valido. `icon` = apple-touch 152×152 del sito (la "D" rossa
  su tondo giallo e fondo blu): ora la tessera ha il logo. La home non cita una tessera: resta valida
  la nota della versione 18 (app IDLA, zona di Livorno). Colore del catalogo invariato (`#E00817`).
- Versione 20 (17/12/2026, scelta dell'utente): Dpiù **blu `#025CA8`** (il fondo dell'icona del sito,
  stesso valore calcolato dall'algoritmo dell'app), il rosso della "D" in `formerColors`.
- Versione 21 (17/12/2026, richiesta dell'utente: "aggiungi tutti"): 82 catene trovate nella lista
  dei negozi dell'app di Klarna (video mandati dall'utente, usati **solo per i nomi**: niente copiato
  da Klarna), ognuna cercata sul proprio sito con `tools/sitecheck/check.py` dalla sessione cloud.
  Gruppi come nella versione 10. **A** (il sito cita una tessera da mostrare): Contè Supermercati,
  EMI Supermercati (Club EMI), Eurospesa, Determarket, Croff, Boots (My Boots), Alphega Farmacia,
  Idea Bellezza, Sensation Profumerie, Nashi Argan (NashiLovers Club, "loyalty card in cassa"), Città
  del sole, Bimbostore (`bimbostore.com`), CMP, Replay, Ubik (Ubik Card), Zoomiguana
  (`zoomiguana.com`), Viridea, Rossopomodoro (RP Card). **B** (programma citato, tessera da mostrare
  non certa): Autogrill, Chef Express, Burger King, Old Wild West, La Piadineria, Poke House
  (`poke-house.com`), Pizzium, Signorvino, Bofrost, Computer Discount, Fiorella Rubino, Paul & Shark,
  Petit Bateau, Promod, Librerie Coop, PAYBACK. **C** (sito che rifiuta un client generico, 403;
  dominio dei marchi noti, tessera non verificata, grigio neutro): Basko, Boggi Milano, Diesel, Furla,
  Hugo Boss, Rinascente, Sandro Ferrone, Tommy Hilfiger (`tommy.com`), Limoni, Dr. Max, Comet, Chicco,
  Metro, McDonald's, LEGO Store, Tecnomat (alias Bricoman, l'insegna di prima), Pennyblack, MAX&Co.,
  Okaidi, Jeckerson e Brums (`brums.com`, sito confermato con la ricerca web; non risponde alla
  sessione). **D** (il sito risponde ma non cita tessere): Eataly, bonprix, CafèNoir, Camomilla
  Italia, Coccinelle, Dorabella, Elena Mirò, Deborah Milano, Conforama, Bricofer, JYSK, Grancasa,
  Intersport, Giocheria, Io Bimbo, Lindt, Sisley, Stefanel, O bag, Pompea, Scarpamondo, Zucchi,
  Migross, Italmark, Sogegross, Unigross ed Emmezeta Moda (`emmezetamoda.it`, sito indicato
  dall'utente: la vecchia Emmezeta della casa, ora abbigliamento, 7 negozi; `emmezeta.it` è un'altra
  azienda). Colore dall'icona del sito con l'algoritmo dell'app (la più grande dichiarata), grigio
  `#37474F` per il gruppo C e per i siti con icone solo SVG o senza colore; nessun `icon` (ricerca
  automatica). **Escluse**: Leclerc, Liolà, Longoni Sport, Cineplexx, Curves, Pimkie, Esprit (dominio
  italiano non confermato né dal sito né dalla ricerca web), Bricoman (ora Tecnomat), Emisfero
  (`emisfero.it` è un sito di annunci), catene chiuse in Italia (Auchan, Billa, Camaieu, Blockbuster),
  voci che non sono negozi (compagnie aeree, treni, lotterie, Telepass, centri commerciali, outlet) e
  negozi singoli. In `tools/osm/match.py`: nomi dei programmi in `SKIP`, nomi brevi o comuni in
  `EXACT_ONLY` (es. "metro", "comet", "conte", "boots", "lego").
- Versione 22 (17/12/2026, richiesta dell'utente: loghi più grandi per le catene della versione 21):
  giro con `tools/sitecheck/icons.py` sugli 82 negozi nuovi (47 con icona di almeno 96 px, 14 tra 32 e
  95, 2 piccole, 19 senza; 18 di queste sono siti che rifiutano la sessione cloud, gruppo **C**, da
  guardare su Actions o dall'emulatore), ogni logo guardato e gli SVG disegnati col lettore
  dell'app (compilato nella sessione con il compilatore Kotlin di Gradle, confrontato con Chromium).
  `icon` per Boots (PNG 300 px: l'app prendeva l'apple-touch da 57), Alphega e CMP (SVG; per CMP
  l'indirizzo Magento senza `version…`), Dorabella ("D" di Shopify con `width=256`), Intersport
  (simbolo SVG convertito da Shopify; colore portato dal grigio, in `formerColors`, al blu del logo
  `#164196`), Pompea e Zucchi (scritta PNG). Scartati: loghi troppo stretti e larghi (Coccinelle
  10:1, Sisley 8:1, Elena Mirò 6,6:1, Bricofer 6:1, Fiorella Rubino 5,6:1), loghi bianchi (Idea
  Bellezza, Signorvino) e Migross (nessun logo sul sito, solo icone di sezione).
- Versione 23 (17/12/2026, richiesta dell'utente): **Limoni tolta**, nome alternativo di Douglas
  (alias `Limoni`, `Profumerie Limoni`): `limoni.it` reindirizza a `www.douglas.it` (Limoni è stata
  assorbita da Douglas) e l'app ne prendeva già il logo. Le tessere salvate con `storeId` `limoni`
  (catalogo 21–22, solo il 17/12/2026) restano com'erano, senza negozio del catalogo. In
  `tools/osm/match.py` "limoni" resta in `EXACT_ONLY`: i negozi OSM chiamati "Limoni" vanno a Douglas.
  Nello stesso giro sui siti che rifiutano la sessione cloud (17/12/2026): il blocco è per indirizzo
  (centri dati, anche GitHub Actions), non per User-Agent; dal telefono probabilmente rispondono.
  Con lo User-Agent dell'app rispondono anche dalla sessione Furla, Hugo Boss, Limoni, Rinascente,
  Zara, Douglas, Unes, Iperal e Sole 365: nessun `icon` nuovo (Furla: scritta 5:1; Unes e
  Rinascente: solo banner; Zara: nessun file del logo; gli altri hanno già un'icona grande).
- Versione 24 (18/12/2026, richiesta dell'utente): controllo di tutte le 229 voci con un sito usando
  il codice dell'app sull'emulatore (`SiteIconFetcher` + `IconColors`, Activity provvisoria di debug,
  non nel repo). Colori portati a quello calcolato dall'icona (vecchi in `formerColors`): Aldi
  `#57C4F0`, Unes `#E84E0F`, Iperal `#3372B2`, Sacoph `#173E8B`, Decathlon `#3643BA` (logo del 2024),
  Kiabi `#050138`, Tally Weijl `#EC83B2`, AW LAB `#0062AE`, Basko `#F7CE02`, Diesel `#E4032E`, Tommy
  Hilfiger `#00174F`, Dr. Max `#71BB21`, Comet `#F7E10E`, Chicco `#193586`, Metro `#13397C`,
  McDonald's `#264F36` (il verde dell'icona italiana), LEGO `#ED0103`, Pennyblack `#522E32`, MAX&Co.
  `#FB3A13`, Okaidi `#16216A`. Lasciati i loghi a due colori (Conad, MD, UCI). Senza icona
  nell'app: Expert (al controllo precedente c'era), Trony, Scarpe&Scarpe, Bluespirit, Bricocenter,
  Tamoil, Tecnomat, Brums, Conforama. Icone di 16 px ingrandite: Despar, Tigros, Ekom, Original
  Marines, AW LAB, Giunti al Punto, Brico io, Basko, Furla, Coccinelle, Migross; altre 24 tra 26 e 64 px.
- Versione 25 (18/12/2026, richiesta dell'utente): Rinascimento (abbigliamento donna), sito
  `rinascimento.com` (Shopify; `rinascimento.it` non risponde), che ha la pagina "Fidelity Card"
  (`/pages/fidelity-card`: punti "online e in negozio", livelli White/Silver/Gold/Diamond), quindi
  gruppo **A**. `icon` = monogramma "RR" nero dall'SVG del sito convertito da Shopify
  (`format=png&width=256`); logo in bianco e nero, quindi grigio neutro `#37474F`. Da non confondere
  con Rinascente (grandi magazzini, già nel catalogo). 50 negozi in OSM (`tools/osm/report.md`).
- Versione 26 (18/12/2026, richiesta dell'utente: "aggiungi A B e C"): 28 catene tra le 53 con più
  negozi in OSM che non erano nel catalogo, trovate incrociando i marchi OSM non abbinati
  (`tools/osm/report.md`), il Name Suggestion Index e Wikidata (elenco e verifica in
  `tools/sitecheck/candidati-2026-12-18.md`); siti provati dal PC con `tools/sitecheck/check.py` e
  `curl`. Gruppi come nella versione 10. **A**: Naïma (Carta Fedeltà), Sì con te (Special Card,
  supermercati nelle Marche), Splendidi e Splendenti (`splendidiesplendenti.it`, Carta Fedeltà con
  EAN-13), Giap (distributori, carta punti Giaplus). **B**: Lovable, Twinset, Camicissima,
  Doppelgänger, Bijou Brigitte (BB-Club), Falconeri, Napapijri, Nike, Nespresso, The Space Cinema,
  Prink. **C** (siti che rifiutano un client generico, grigio neutro; dominio dei marchi noti o dalla
  ricerca web): Max Mara, Marella, Adidas, Mango, Stradivarius, Bershka, Pull & Bear, Levi's, Calvin
  Klein, GameLife (alias GameStop: GameStop Italia ora è GameLife), Würth (anche per professionisti),
  Costantin (distributori, `costantin.com` dalla ricerca web) e Gulliver (supermercati in Piemonte,
  Liguria, Lombardia ed Emilia, **dominio vuoto**: sito ufficiale non trovato). Colore dall'icona del
  sito con l'algoritmo dell'app, grigio `#37474F` per il gruppo C e per i loghi senza colore; nessun
  `icon`. U2 non aggiunta: è già alias di Unes ("U2 Supermercato", in `SKIP` di `tools/osm/match.py`).
  Scartate per ora: le catene **D** (tessera non trovata: Poltronesofà, Buffetti, dm, Alcott, Globo,
  Equivalenza, KiK, …) e i distributori con sole carte carburante per aziende (Retitalia, Beyfin, San
  Marco Petroli). In `tools/osm/match.py` i nomi dei programmi in `SKIP`.
- Logo del catalogo cambiato (13/12/2026, richiesta dell'utente; versione portata a **0.4.12**
  (versionCode 23) con la voce in `News.entries` (loghi più nitidi e logo di Sisa), note in
  `.github/release-notes/v0.4.12.md` e `play/release-notes/0.4.12.txt`; **uscita il 13/12/2026**
  (pre-release su GitHub e AAB per il test chiuso), mai provata su emulatore o telefono, build e test solo su Actions): prima un `icon` nuovo nel catalogo si vedeva nella scelta del negozio solo dopo
  i 30 giorni della cache. Ora `SiteIconCache` scrive accanto a ogni icona `<dominio>.webp.src` con
  l'indirizzo del logo del catalogo usato (vuoto = ricerca automatica; le copie senza `.src` contano
  come ricerca automatica): se il catalogo indica un logo diverso, la copia non è più recente e si
  riscarica (`SiteIconCache.fresh`/`sameSource`, usati da `StoreLogos` e dal modulo). Anche
  `SiteIconRefresher` all'apertura di una tessera riscarica subito, senza aspettare la settimana, ma
  **una volta sola per indirizzo** (chiave `icon:<dominio>` nelle preferenze `site_icon_refresh`), così
  un logo che non risponde non fa riprovare a ogni apertura. Vale anche al contrario (logo tolto dal
  catalogo). Nessun permesso, connessione o dato nuovo: l'informativa non cambia.
- Stato attuale: `format` vuoto per tutti i negozi (nessuno certo; vale quello scansionato); solo la
  tessera sanitaria ha `CODE_39`. `domain` vuoto per
  Maxi Zoo (confluita in Arcaplanet, sito che non risponde) ed Esso (in Italia nessun sito; la
  fedeltà passa da PAYBACK). Trony = `trony.it` dalla versione 2. I colori sono approssimati dal sito o
  dal marchio. Chi aggiorna il catalogo deve alzare `version`; il test `bundledCatalogIsValid` lo valida.

## Permessi

`CAMERA` (scansione e foto), `INTERNET` (icone, catalogo, controllo aggiornamenti e posizioni dei
negozi, sempre opzionali) e, dalla 0.4.0, `ACCESS_FINE_LOCATION` + `ACCESS_COARSE_LOCATION` (tessere
vicine, chieste solo quando l'utente le attiva; mai `ACCESS_BACKGROUND_LOCATION`). Nessun permesso storage. **Mai `REQUEST_INSTALL_PACKAGES`**: con la 0.1.2, che lo usava
per installare gli aggiornamenti, Play Protect segnalava l'app come dannosa (tolto nella 0.1.3).

## Modo di lavorare

- Fasi piccole e funzionanti, **un commit per fase**:
  1. scheletro + modello dati → 2. visualizzazione → 3. aggiunta/scansione → 4. catalogo →
  5. immagini → 6. backup → 7. shortcut/widget.
- Prima di ogni fase: descrivere in breve cosa si farà. Fermarsi e chiedere quando c'è una scelta
  non già decisa qui.
- Testo UI in italiano, sempre in `res/values/strings.xml` (mai stringhe hardcoded nei composable).
- Dopo ogni fase controllare la dimensione dell'APK release.

## Ambiente di sviluppo (Windows)

- Android Studio 2025.3 installato; JDK: usare la JBR di Studio
  (`JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"`, `java` non è nel PATH).
- SDK in `%LOCALAPPDATA%\Android\Sdk` (platform 36 / 36.1, build-tools 36.1.0), AVD `Medium_Phone_API_36.1`.
- `local.properties` (non versionato) contiene `sdk.dir=C:/Users/Utente/AppData/Local/Android/Sdk`.
- Build da riga di comando: `./gradlew testGithubDebugUnitTest assembleGithubDebug assembleGithubRelease bundlePlayRelease`
  (APK in `app/build/outputs/apk/github/<tipo>/`, AAB in `app/build/outputs/bundle/playRelease/`).
- Firma della release: chiave vera creata dall'utente il 13/11/2026, **fuori dal repo** in
  `%USERPROFILE%\cantacard-keys\` (`cantacard-release.jks`, alias `cantacard`, RSA 4096, CN=LoLler111,
  validità 10000 giorni) con `keystore.properties` (password: non leggerlo mai, la usa solo Gradle;
  percorso alternativo con la variabile `CANTACARD_SIGNING`). Senza quel file la release si firma con
  la chiave di debug e Gradle avvisa: quell'APK non va mai distribuito. Impronte del certificato
  (servono per OAuth/Play): SHA-1 `6c:ae:06:2b:7f:dd:4d:71:f1:b8:81:56:9a:dc:98:dd:61:8a:86:e1`,
  SHA-256 `46:21:95:2d:9c:35:0b:f3:6e:c9:4d:22:35:94:45:3b:87:45:74:96:e7:73:67:8c:b8:ea:10:e9:0e:80:a6:e5`.
  Google Play (Play App Signing): **si carica questa stessa chiave come chiave di firma** (scelta
  dell'utente del 08/12/2026, con `pepk.jar`, vedi `play/README.md`) e fa anche da chiave di
  caricamento: APK di GitHub e app del Play hanno la stessa firma.
- Le build di debug mostrano nella lista vuota il pulsante "Aggiungi tessere di prova".
- Azioni dei workflow (aggiornate l'11/12/2026, richiesta dell'utente, tutte su Node 24): checkout v7,
  setup-java v6, setup-python v7, upload-artifact v7, upload-pages-artifact v5, deploy-pages v5.
  **`gradle/actions/setup-gradle` resta alla v5**: dalla v6 la cache è un componente proprietario
  con termini d'uso commerciali da accettare (non MIT); passare alla v6 solo se l'utente lo decide.
