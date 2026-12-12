# Test di BuzClient

## Automatici

```powershell
.\gradlew.bat :client:test :client:testMediaBridge
```

- **Java (JUnit 5)**: normalizzatore metadati (33 casi reali YouTube / Spotify / Apple Music), parser LRC
  (tempi multipli, offset, parola per parola, righe malformate), punteggio Jaro-Winkler per LRCLIB, cache dei
  testi (LRU, scadenza "non trovato"), riempimento karaoke, modello del protocollo, stima della posizione,
  contrasto colori, ancore HUD, statistiche, config, account.
- **Rust (`cargo test`)**: parsing dei messaggi, forma dei messaggi in uscita, conversione dei tempi di Windows,
  nomi delle app, elaborazione copertine.
- `.\gradlew.bat build` esegue entrambi (`check` dipende da `testMediaBridge`).

### Testi su LRCLIB (rete)

```powershell
.\gradlew.bat :client:test -Pbuz.network=true --tests "*LrclibLiveTest"
```
Cerca 10 brani noti (Rick Astley, Queen, The Weeknd, Ed Sheeran, Dua Lipa, Måneskin, Coldplay, Eagles,
Michael Jackson, Nirvana) e controlla che arrivi il testo **sincronizzato**, con la frase attesa nelle prime
righe e i tempi dentro la durata del brano. Ultimo risultato: 10/10.

## Bridge a mano

```powershell
.\media-bridge\target\release\buz-media-bridge.exe --dump
```
Avvia della musica e controlla che arrivino `track`, `artwork` e `playback`. Il bridge si chiude dopo 15 s
senza input: è il comportamento voluto (premi Invio ogni tanto per tenerlo aperto).

## Screenshot automatici

```powershell
$env:BUZ_DEBUG_SCREEN = "music"; .\gradlew.bat :client:runClient
```
Salva in `client/run/screenshots/` le immagini `buz-debug-music-title`, `-hud`, `-pause`, `-compact`, `-menu`.
Questa modalità **legge soltanto**: non manda comandi alle app che stanno suonando.

## Checklist in gioco (musica)

Con `.\gradlew.bat :client:runClient` (o il client installato):

- [ ] Avvia Spotify → il widget compare entro 1 s con copertina, titolo, artista e barra.
- [ ] Pausa da Spotify → il widget diventa semitrasparente e l'icona torna "play" entro 1 s.
- [ ] Esc (menu di pausa) → il widget è sopra il menu; ⏭ cambia brano in Spotify; parte l'avviso del nuovo brano.
- [ ] Trascina la barra → Spotify salta a quel punto e la barra non torna indietro.
- [ ] Tieni premuto **Alt sinistro** in gioco → compare il cursore, i pulsanti funzionano, rilasciando Alt si torna a giocare.
- [ ] **Ctrl+P** play/pausa, **Ctrl+→/←** brano successivo/precedente, **Ctrl+Maiusc+→/←** ±10 s,
      **Ctrl+M** mostra/nasconde il widget, **Ctrl+K** cambia layout. Ctrl+P non apre "Interazioni sociali".
- [ ] Stessa cosa con **Apple Music** (album separato dall'artista) e con **YouTube** nel browser
      ("Artista - Titolo (Official Video)" diventa titolo e artista puliti).
- [ ] Con due app aperte, la rotella sul widget passa dall'una all'altra.
- [ ] Un'app che non supporta un comando (es. shuffle nel browser) → pulsante grigio, o avviso "X non supporta…".
- [ ] Chiudi il player → il widget sparisce (o mostra "Niente in riproduzione" se impostato).
- [ ] Termina `buz-media-bridge-*.exe` dal Task Manager → il widget torna entro qualche secondo.
- [ ] Chiudi Minecraft con Alt+F4 → dopo 15 s nessun processo `buz-media-bridge` resta attivo.
- [ ] Cambia GUI scale / schermo intero → il widget resta al suo posto (spostabile dall'editor HUD).
- [ ] Copertina dai colori scuri → l'accento del widget resta leggibile.

## Checklist testi

- [ ] Brano noto in Spotify/Apple Music → entro 1–2 s compaiono le tre righe nella scheda; la riga centrale
      cambia insieme al canto.
- [ ] Attiva **Testo karaoke** → la riga sopra la hotbar si colora mentre viene cantata, la successiva è più
      piccola, il cambio riga scorre in modo morbido.
- [ ] Menu di pausa (o Alt tenuto) + tasti a destra della P (**è** / **+**, cioè [ e ] sulla tastiera USA) → il
      testo si sposta di 100 ms e compare "Offset testo". Riaprendo il brano l'offset è ricordato.
- [ ] Brano senza testo → "Testo non disponibile"; "Apri cartella" apre `config/buzclient/lyrics/`; un file
      `Artista - Titolo.lrc` messo lì viene usato al cambio brano successivo.
- [ ] Brano strumentale → "♪ Strumentale".
- [ ] Disattiva **Testi online** e scollega la rete → nessun errore, solo cache e file locali.
- [ ] Salta 5 brani di fila velocemente → parte solo la ricerca dell'ultimo brano.

## Checklist generale

- [ ] Editor HUD: tutti i moduli trascinabili, posizioni salvate alla riapertura.
- [ ] Con Sodium + Lithium + ImmediatelyFast + EntityCulling → nessun crash né conflitto mixin.
