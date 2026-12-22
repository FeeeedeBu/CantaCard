# Pubblicazione su Google Play

Tutto quello che serve per la Play Console: testi della scheda (`listing-it.md`, `listing-en.md`),
grafica (`graphics/`) e qui sotto i passaggi e le risposte ai questionari.

Decisioni (dell'utente, 08/12/2026): account sviluppatore **personale** `LoLler111`, non commerciante,
email pubblica `cantacard.app@gmail.com`; **Play App Signing con la chiave attuale** (la stessa
dell'APK di GitHub, che fa anche da chiave di caricamento): app del Play e APK di GitHub hanno la
stessa firma e si passa dall'una all'altro senza perdere le tessere.

## La build per il Play

- Variante **`play`** (`app/build.gradle.kts`): uguale alla `github` ma senza il controllo
  aggiornamenti su GitHub Releases (`BuildConfig.UPDATE_CHECK = false`), vietato dalle norme del Play.
- L'AAB lo fa il workflow **Release** (`.github/workflows/release.yml`): firmato con la chiave vera,
  certificato controllato, poi lasciato come artifact `CantaCard-<versione>-play` nella pagina del
  run (Actions → Release → run → Artifacts). Con "Crea anche la release su GitHub" spento fa solo
  l'AAB, senza tag né release.
- In locale: `./gradlew bundlePlayRelease` → `app/build/outputs/bundle/playRelease/app-play-release.aab`.
- Ogni AAB caricato deve avere un `versionCode` mai usato prima sul Play.

## Primo caricamento

1. Play Console → **Crea app**: nome "CantaCard", lingua predefinita Italiano, App, Senza costi;
   accettare le dichiarazioni.
2. **Configura l'app** (le voci della dashboard): vedi "Risposte ai questionari" qui sotto.
3. **Test → Test interno → Crea nuova release**. Alla prima release la Console chiede la chiave di
   firma dell'app: scegliere **"Usa una chiave diversa" / "Esporta e carica una chiave da un archivio
   Java"** (non "Lascia che Google crei una chiave").
   - Scaricare dalla Console `pepk.jar` e la chiave pubblica di crittografia (`encryption_public_key.pem`).
   - Sul PC, nella cartella `%USERPROFILE%\cantacard-keys\` (dove c'è `cantacard-release.jks`), in
     PowerShell:
     ```
     & "C:\Program Files\Android\Android Studio\jbr\bin\java.exe" -jar pepk.jar `
       --keystore=cantacard-release.jks --alias=cantacard --output=cantacard-play.zip `
       --include-cert --rsa-aes-encryption --encryption-key-path=encryption_public_key.pem
     ```
     Chiede la password del keystore e della chiave (sono la stessa, keystore PKCS12).
   - Caricare `cantacard-play.zip` nella Console, poi **cancellarlo** (contiene la chiave cifrata per
     Google: non va mai nel repo né altrove).
   - Dopo, in Integrità dell'app → Firma dell'app, il certificato della chiave di firma deve avere
     SHA-256 `46:21:95:2d:9c:35:0b:f3:6e:c9:4d:22:35:94:45:3b:87:45:74:96:e7:73:67:8c:b8:ea:10:e9:0e:80:a6:e5`.
4. Caricare l'AAB scaricato dagli artifact del workflow, note sulla versione da `listing-it.md`.
5. **Test chiuso** (obbligatorio per gli account personali): almeno **12 tester iscritti senza
   interruzioni per 14 giorni**. Test → Test chiuso → crea un canale, aggiungi una lista di email
   (account Google dei tester), promuovi la release dal test interno, poi manda ai tester il link di
   partecipazione. Meglio 15–20 persone, per non scendere sotto 12 se qualcuno esce.
6. Dopo i 14 giorni: Dashboard → **Richiedi l'accesso alla produzione** (questionario su come è andato
   il test), poi revisione di Google.

## Risposte ai questionari (Configura l'app)

- **Norme sulla privacy**: https://loller111.github.io/CantaCard/privacy.html (inglese:
  `/en/privacy.html`). Le pagine si pubblicano da `docs/` solo dopo il merge su `main`.
- **Accesso all'app**: tutte le funzionalità sono disponibili senza accesso o credenziali.
- **Annunci**: l'app non contiene annunci.
- **Classificazione dei contenuti** (IARC): categoria "Utilità, produttività, comunicazione o altro";
  no a violenza, sesso, linguaggio, droghe, gioco d'azzardo; nessuna interazione tra utenti, nessuna
  condivisione della posizione con altri utenti, nessun acquisto digitale. Risultato atteso: PEGI 3.
- **Pubblico di destinazione**: 13–15, 16–17, 18+ (non sotto i 13: niente norme per le famiglie).
  L'app non è pensata per attirare bambini.
- **App di notizie**: no. **App governativa**: no. **Funzionalità finanziarie**: nessuna.
  **App per la salute**: nessuna.
- **Sicurezza dei dati**: "La tua app raccoglie o condivide uno dei tipi di dati utente richiesti?"
  → **No**. Motivo: tutto resta sul telefono; la posizione si usa solo sul dispositivo; backup e
  sincronizzazione vanno solo dove l'utente sceglie con il selettore di Android; le richieste di rete
  (icone dai siti dei negozi, catalogo e posizioni dei negozi da GitHub) non contengono dati
  dell'utente. Account: l'app non permette di creare account.
- **Categoria**: Shopping. **Tag**: a scelta tra quelli proposti (es. tessere fedeltà, portafoglio).
- **Dettagli di contatto**: email `cantacard.app@gmail.com`, sito https://loller111.github.io/CantaCard/.

## Grafica

- `graphics/icon-512.png`: icona 512×512 (PNG a 32 bit; Google applica la maschera arrotondata).
- `graphics/feature-it.png`, `graphics/feature-en.png`: grafica in evidenza 1024×500 senza trasparenza.
- Rigenerarle con `node play/graphics/render.js play/graphics`, poi ImageMagick:
  `convert icon-512.raw.png -define png:color-type=6 icon-512.png` e
  `convert feature-it.raw.png -alpha off -define png:color-type=2 feature-it.png` (idem `en`).
- **Screenshot**: `screenshots/it-*.png` e `screenshots/en-*.png`, 1080×1920 (9:16), nell'ordine in cui
  caricarli: lista, tessera col codice a barre, tessera col QR, "Più tessere da una foto", modulo, "Qui
  vicino", impostazioni. Rifatti con la 0.5.0 il 22/12/2026. Si rigenerano con
  `tools/screenshots/take.sh` (istruzioni in cima al file), **solo su un emulatore** e con `-read-only`;
  servono Python e Pillow. Solo **negozi inventati** (`cards.py`) e niente rete, mai loghi o nomi di
  catene vere; data del 20 novembre, così non c'è la grafica delle feste.

## Aggiornamenti successivi

Alzare `versionCode`/`versionName`, avviare il workflow Release, caricare l'AAB dagli artifact nel
canale giusto. In seguito si potrà caricare in automatico dal workflow con un account di servizio
della Play Developer API (chiave JSON nei segreti del repo, messa solo dall'utente).
