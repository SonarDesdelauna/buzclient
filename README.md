# BuzClient

**English:** BuzClient is a free, open-source Fabric client for Minecraft Java Edition with its own launcher and
installer: redesigned UI, HUD modules, friends and chat, and a "Now Playing" widget with synced lyrics. No cheats.
Licensed under the MIT License (the bundled Inter font is under the SIL Open Font License 1.1). Download: https://sonardesdelauna.github.io/buzclient/

Build (Windows, JDK 25, Rust stable): `./gradlew build :installer:dist` → `dist/BuzClient-Installer-<version>.exe`

---

<img src="branding/logo-256.png" width="128" align="right" alt="Logo BuzClient">

Client PvP/QoL per Minecraft (Fabric) con HUD personalizzabile e il widget musicale **Now Playing**, che legge
la musica di Windows senza collegare account e mostra i testi sincronizzati.

> BuzClient non è affiliato a Mojang Studios o Microsoft.

## Stato: Fase 5 completata

| Cosa | Dove |
|---|---|
| Mod Fabric (Minecraft 26.3, Java 25) | `client/` |
| Event bus, moduli, impostazioni, config a profili, tasti rapidi | `client/src/main/java/dev/buzclient/core/` |
| 19 moduli HUD + overlay saturazione | `client/src/main/java/dev/buzclient/module/hud/` |
| Widget musica **In riproduzione** | `client/src/main/java/dev/buzclient/module/music/`, `.../music/` |
| Bridge SMTC di Windows (Rust, 650 KB) | `media-bridge/`, [docs/PROTOCOL.md](docs/PROTOCOL.md) |
| Testi sincronizzati: parser LRC, LRCLIB, cache | `client/src/main/java/dev/buzclient/lyrics/` |
| Menu mod (**Shift destro**), editor HUD, schermata principale, account | `client/src/main/java/dev/buzclient/gui/` |
| Login Microsoft (30 giorni, token cifrati) | `client/src/main/java/dev/buzclient/auth/`, [docs/ACCOUNT.md](docs/ACCOUNT.md) |
| Installer e launcher Windows (Rust, un solo .exe) | `installer/` |
| Logo (PNG, ICO) + script che lo ricava da `logo-source.png` | `branding/`, `tools/make_logo.py` |

### Novità della Fase 2

- **Menu mod**: pannello scuro con schede *Mods / Settings*, profili a sinistra (crea, rinomina, elimina),
  filtri per categoria, ricerca, schede dei moduli con pillola ON/OFF. Ogni modulo ha la sua pagina con
  interruttori, slider, scelta tasto, selettore colore completo (tonalità, saturazione, alpha, hex) e reset.
- **Editor HUD** (pulsante *Edit HUD*): trascina gli elementi con calamita su bordi, centro e altri elementi,
  rotellina per la scala, tasto destro per le impostazioni, `Ctrl+Z / Ctrl+Y`, `G` per la griglia, `Alt` per spostare senza calamita.
- **Schermata principale BuzClient**: sfondo sfocato, logo al centro, Singleplayer / Multiplayer,
  account in alto a sinistra, chiusura in alto a destra, barra di icone in basso (mod, editor HUD, opzioni, lingua).
- **Impostazioni predefinite al primo avvio**: narratore disattivato e musica a 0% (le applicano sia la mod
  sia l'installer; dopo puoi cambiarle liberamente).
- **Login con account Microsoft**: rimani collegato per 30 giorni, poi devi accedere di nuovo.
  Funziona solo dopo aver configurato un client ID Azure approvato: vedi [docs/ACCOUNT.md](docs/ACCOUNT.md).
- Debug visivo: con `BUZ_DEBUG_SCREEN=cycle` la build di sviluppo apre tutte le schermate e ne salva uno screenshot.

### Novità della Fase 3: moduli HUD

Tutti si attivano dal menu (Shift destro), si spostano e scalano con *Edit HUD* e le impostazioni restano salvate nel profilo.
Attivi di default: Watermark, FPS, Coordinate, Keystrokes, Armatura, Effetti.

| Modulo | Cosa mostra | Opzioni principali |
|---|---|---|
| FPS | FPS correnti | solo FPS / FPS + 1% low / completo (min, media, 1% low degli ultimi 5 s) |
| CPS | clic al secondo (finestra mobile di 1 s) | sinistro, destro o entrambi |
| Keystrokes | WASD, LMB/RMB con CPS, spazio, animati | dimensione, colori normale/premuto, angoli, durata animazione |
| Ping | latenza dalla lista giocatori, "—" in singleplayer | colore per soglia |
| Coordinate | XYZ e direzione con asse | bioma, chunk |
| Bussola | barra orizzontale con punti cardinali | larghezza, gradi visibili, gradi numerici |
| Armatura | pezzi indossati + oggetto in mano | verticale/orizzontale, valore o percentuale, colore per soglia |
| Effetti | icona, livello, tempo; lampeggio negli ultimi 10 s | nascondi le icone di Minecraft, nome |
| Contatore oggetti | frecce, perle, mele d'oro, pozioni, totem, blocchi | quali contare, nascondi se zero |
| Orologio | ora reale e/o del mondo | 12/24 h, giorno |
| Server | indirizzo e giocatori online | nascondi indirizzo (streaming) |
| Combo / Reach | colpi consecutivi e distanza dell'ultimo colpo | solo visualizzazione, calcolate lato client |
| Velocità | blocchi al secondo | includi asse verticale |
| Memoria | RAM usata / massima | percentuale, valori o entrambi |
| Saturazione | riempimento dorato sopra la barra della fame | colore, valori numerici |
| Scoreboard | scoreboard laterale spostabile | nascondi numeri rossi, sfondi |
| Bossbar | bossbar spostabile e scalabile | — |

Scoreboard, Bossbar ed Effetti sostituiscono gli elementi originali solo quando sono attivi; disattivati torna la versione di Minecraft.
Combo e Reach confermano un colpo solo quando il bersaglio mostra l'animazione di danno, non modificano la reach e non inviano pacchetti.

Per provarli in un mondo di prova: `BUZ_DEBUG_SCREEN=world ./gradlew :client:runClient` crea un mondo piatto, attiva tutti i
moduli, prepara armatura, effetti, scoreboard e bossbar e salva gli screenshot in `client/run/screenshots/`.

### Novità della Fase 4: musica

Il widget **In riproduzione** (categoria Musica, attivo di default) mostra cosa suona in Windows: Spotify,
Apple Music, YouTube e gli altri siti nel browser, VLC… Legge le *System Media Transport Controls* di Windows
(gli stessi dati del riquadro multimediale del volume) tramite un piccolo programma Rust incluso nella mod:
**nessun account da collegare, nessuna connessione a internet**, nessuna porta aperta. Vedi [docs/PRIVACY.md](docs/PRIVACY.md).

- Due layout, **scheda** (copertina grande, barra, tempi, pulsanti) e **compatto**; colore d'accento preso
  dalla copertina e reso sempre leggibile; semitrasparente in pausa; titoli lunghi che scorrono.
- Titoli ripuliti: "Artista - Titolo (Official Video) [4K]" diventa titolo e artista; "feat.", "- Topic",
  "VEVO" e "Artista — Album" di Apple Music sono gestiti.
- Pulsanti ⏮ ⏯ ⏭, casuale e ripeti (in grigio se l'app non li supporta), barra trascinabile per spostarsi nel
  brano, rotella per passare da un'app all'altra.
- Si usa dal **menu di pausa**, dalla **chat** o tenendo premuto **Alt destro** in gioco. Nella schermata
  iniziale compare un mini lettore in basso a sinistra.
- Avviso a comparsa al cambio di brano.

| Scorciatoia | Azione |
|---|---|
| Ctrl+P | play / pausa |
| Ctrl+→ / Ctrl+← | brano successivo / precedente |
| Ctrl+Maiusc+→ / ← | avanti / indietro di 10 s |
| Ctrl+M | mostra / nasconde il widget |
| Ctrl+K | cambia layout |
| Alt destro (tenuto; Alt sinistro se il freelook è spento o usa un altro tasto) | cursore libero per usare i pulsanti |

Le scorciatoie funzionano solo in gioco senza menu aperti e non vengono passate a Minecraft (Ctrl+P non apre
"Interazioni sociali"). Si disattivano dalle impostazioni del widget.

Solo Windows 10/11 x64: su altri sistemi il widget resta nascosto. Il bridge viene estratto in
`config/buzclient/native/`, controllato con SHA-256 a ogni avvio, riavviato da solo se si chiude e si spegne
entro 15 s se Minecraft si chiude male. Checklist di prova: [docs/TESTING.md](docs/TESTING.md).

### Novità della Fase 5: testi sincronizzati

- La scheda del widget mostra **tre righe** (precedente, attuale evidenziata, successiva) che seguono il brano.
- Nuovo modulo **Testo karaoke** (categoria Musica, da attivare): sottotitolo sopra la hotbar, la riga attiva si
  colora da sinistra a destra mentre viene cantata (parola per parola se il file lo prevede), passaggio
  morbido fra le righe. Spostabile e scalabile dall'editor HUD.
- Fonti, in ordine: file `config/buzclient/lyrics/<Artista> - <Titolo>.lrc`, cache locale, poi
  [LRCLIB](https://lrclib.net) (corrispondenza esatta, altrimenti ricerca con punteggio Jaro-Winkler + durata;
  sotto 0,85 meglio niente che il testo sbagliato). Strumentali indicati con "♪ Strumentale".
- Sincronia: **offset globale** nelle impostazioni (per le cuffie Bluetooth) e **offset per brano** con i tasti
  a destra della P (è / +, cioè [ / ] sulla tastiera USA) nel menu di pausa o tenendo Alt: ±100 ms, ricordato.
- Testo non trovato: pulsanti **Cerca di nuovo** e **Apri cartella**.
- **Testi online** si può disattivare; verso LRCLIB vanno solo titolo, artista, album e durata
  ([docs/PRIVACY.md](docs/PRIVACY.md)).

## Installare (giocatori)

1. Avvia `dist/BuzClient-Installer-0.1.1.exe` e premi **Installa BuzClient**.
2. Apri **BuzClient** dal desktop o dal menu Start.
3. Premi **Accedi**, entra con l'account Microsoft che ha Minecraft: Java Edition e poi premi **Gioca**.

Non serve nessun altro launcher né Java. Al primo avvio BuzClient scarica circa 700 MB dai server ufficiali di
Mojang, Fabric e Modrinth, controllando l'impronta di ogni file; dalle volte successive scarica solo ciò che manca.

Dove stanno le cose:
- `%LOCALAPPDATA%\Programs\BuzClient`: l'app;
- `%LOCALAPPDATA%\BuzClient`: file del gioco, Java, impostazioni del launcher (`launcher.json`), account cifrati con DPAPI
  (`accounts.dat`) e registro dell'ultima partita (`game.log`);
- `.minecraft\buzclient`: mondi, mod, screenshot e impostazioni di Minecraft, separati da altre installazioni.

La casella "Aggiungi BuzClient anche al launcher ufficiale" crea la versione `BuzClient-26.3` e il profilo in
`launcher_profiles.json` (con backup), per chi vuole usare anche quello.
"Disinstalla" toglie app, file scaricati, account e mod, ma lascia mondi e impostazioni.

## Compilare (sviluppatori)

Requisiti: JDK 25, Rust (toolchain MSVC). Gradle si scarica da solo tramite il wrapper.

```powershell
./gradlew :client:test           # test unitari della mod
./gradlew :client:testMediaBridge # test Rust del bridge musica (inclusi anche in ./gradlew build)
./gradlew :client:test -Pbuz.network=true --tests "*LrclibLiveTest"   # 10 brani veri su LRCLIB
./gradlew :client:runClient      # avvia Minecraft di sviluppo con BuzClient
./gradlew :installer:dist        # mod + test Rust + dist/BuzClient-Installer-<versione>.exe
python tools/make_logo.py        # rigenera il logo in tutte le dimensioni
python tools/make_title_themes.py # ridisegna i temi della schermata principale
```

Le versioni (Minecraft, Fabric, BuzClient) si cambiano solo in `gradle.properties`: anche l'installer le legge da lì.

Test dell'installer senza interfaccia (su una cartella di prova):

```powershell
installer/target/release/buzclient-installer.exe --headless install C:\percorso\prova
```

L'esito viene scritto in `C:\percorso\prova\buzclient-installer.log`.

## Note rispetto al prompt originale

- **Minecraft 26.3 / Java 25**: è l'ultima versione stabile supportata da Fabric. Dalla 26.x il gioco
  non è più offuscato, quindi si usano direttamente i nomi ufficiali Mojang (niente Yarn).
- **Gradle in Groovy DSL** invece di Kotlin DSL, per restare allineati al template ufficiale Fabric.
- **Installer e launcher in Rust (egui)** invece di Tauri: un singolo exe che non richiede Java.
- In 26.x l'input non passa più da GLFW: i tasti usano le costanti di `InputConstants`.
- **Ctrl+K** per cambiare layout del widget invece di Ctrl+L: L è il tasto dei Progressi in Minecraft.
- Il bridge è compilato solo per **Windows x64**: la versione ARM64 prevista dal prompt non è ancora inclusa.
- Tasti dell'offset testo: si usa la **posizione** dei tasti [ ] (è / + sulla tastiera italiana), perché sul
  layout italiano [ e ] richiedono AltGr.
- Il bridge combina gli eventi di Windows con un controllo ogni 400 ms, perché alcune app (soprattutto i
  browser) non segnalano ogni cambiamento.

## Architettura del core

- **EventBus**: niente reflection. Gli handler si registrano con una lambda per tipo di evento, con priorità.
  Se un handler lancia un'eccezione viene registrata nel log, senza bloccare gli altri.
- **Module / ModuleManager**: ogni modulo ha un `id` stabile, una categoria, uno stato on/off, un tasto
  opzionale e una lista di `Setting` (Bool, Number, Color, Mode). Ogni modifica avvia il salvataggio automatico.
- **HudModule / HudPosition**: posizione = ancora (9 punti) più scostamento in percentuale dello schermo, quindi
  regge i cambi di risoluzione e di GUI scale. Se un modulo HUD va in errore viene disattivato invece di far crashare il gioco.
- **ConfigManager**: profili JSON in `config/buzclient/`, salvataggio 1 s dopo l'ultima modifica e alla chiusura,
  scrittura atomica, backup automatico dei file danneggiati, `configVersion` con migrazioni,
  import/export di un profilo come stringa `BUZ1:...`.
