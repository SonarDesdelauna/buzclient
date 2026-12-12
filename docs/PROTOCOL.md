# Protocollo del bridge musica (v1)

`buz-media-bridge.exe` è un piccolo processo Rust che legge le **System Media Transport Controls** (SMTC) di
Windows, cioè gli stessi dati che Windows mostra nel riquadro multimediale del volume. Funziona con Spotify,
Apple Music, i browser (YouTube, SoundCloud…), VLC e ogni app che si registra in SMTC. **Non serve nessun
account** e il bridge non apre porte di rete.

## Trasporto

- Il client avvia il bridge come processo figlio (`ProcessBuilder`), senza finestra console.
- **stdout del bridge → client**: un oggetto JSON per riga (NDJSON), UTF-8.
- **client → stdin del bridge**: stesso formato.
- stderr viene scartato. Le righe che non sono JSON valido vengono ignorate da entrambi i lati.
- I campi sconosciuti vanno ignorati: versioni future possono aggiungerne senza cambiare `version`.

## Ciclo di vita

1. All'avvio il bridge invia `hello`, poi lo stato completo (`sessions`, `track`, `artwork`, `playback`).
2. Dopo, invia messaggi **solo quando qualcosa cambia** (eventi SMTC), più un `playback` di correzione al
   massimo ogni secondo mentre è in riproduzione. Un controllo ogni 400 ms copre le app che non mandano eventi.
3. Il client invia `ping` ogni **5 s**. Se il bridge non riceve nulla per **15 s** si chiude da solo: così non
   resta orfano se Minecraft crasha.
4. Se il bridge termina, il client lo riavvia con attesa crescente **1, 2, 4, 8… fino a 60 s**; se era rimasto
   attivo almeno 30 s l'attesa riparte da 1 s.

## Messaggi bridge → client

```json
{"type":"hello","version":1,"platform":"windows"}
```

```json
{"type":"sessions","current":"Spotify.exe","list":[
  {"id":"Spotify.exe","app":"Spotify","status":"playing"},
  {"id":"chrome","app":"Google Chrome","status":"paused"}]}
```
`current` è la sessione **seguita** (quella scelta con `select`, altrimenti quella corrente di Windows, altrimenti
la prima in riproduzione). `status`: `playing`, `paused`, `stopped`, `changing`, `opened`, `closed`.

```json
{"type":"track","session":"Spotify.exe","title":"…","artist":"…","album":"…","albumArtist":"…",
 "durationMs":215000,"artworkHash":"a1b2c3d4e5f60718"}
```
Metadati **grezzi**, come li dà l'app: la pulizia (feat., "(Official Video)", "Artista — Album" di Apple Music…)
la fa il client (`MetadataNormalizer`). `durationMs` = 0 se sconosciuta, `artworkHash` = `null` se non c'è
copertina. `{"type":"track","session":null}` = niente da mostrare.

```json
{"type":"artwork","hash":"a1b2c3d4e5f60718","pngBase64":"iVBORw0…","dominantColor":"#3A7BD5"}
```
PNG **256×256** (ritaglio centrale), inviato **una volta per hash**. `dominantColor` è la media dei pixel pesata
sulla saturazione: il client lo rende leggibile sullo sfondo del widget prima di usarlo come accento.

```json
{"type":"playback","session":"Spotify.exe","status":"playing","positionMs":42150,
 "updatedAtEpochMs":1732272000000,"shuffle":false,"repeat":"none",
 "controls":{"play":true,"pause":true,"next":true,"previous":true,"seek":true,"shuffle":true,"repeat":true}}
```
`positionMs` era valida all'istante `updatedAtEpochMs` (millisecondi Unix): il client stima la posizione attuale
come `positionMs + (adesso − updatedAtEpochMs)` mentre è in riproduzione. Differenze oltre 1,5 s sono trattate
come salto, quelle minori sono corrette in 300 ms (`PositionTracker`). `repeat`: `none`, `track`, `list`.
`controls` dice quali comandi l'app accetta: i pulsanti non disponibili vengono mostrati in grigio.

```json
{"type":"result","reqId":7,"ok":true}
{"type":"result","reqId":8,"ok":false,"error":"unsupported"}
```
Esito di un `cmd`. Errori: `unsupported` (l'app ha rifiutato), `no_session`, oppure il messaggio di Windows.

```json
{"type":"error","message":"SMTC non disponibile: …"}
```
Problema generale (registrato nel log, nessun effetto sullo stato).

## Messaggi client → bridge

```json
{"type":"cmd","reqId":7,"session":"Spotify.exe","action":"seek","value":120000}
```
`action`: `toggle`, `play`, `pause`, `next`, `previous`, `seek`, `shuffle`, `repeat`.
- `session` è facoltativa: senza, il comando va alla sessione seguita; se indicata ma non più aperta, la risposta è `no_session` (nessun ripiego su un'altra app).
- `seek`: `value` = posizione in ms dall'inizio del brano.
- `shuffle`: `value` 0/1 facoltativo (senza = inverte).
- `repeat`: `value` 0 nessuna / 1 brano / 2 playlist facoltativo (senza = ciclo nessuna → playlist → brano).

```json
{"type":"select","session":"chrome"}
{"type":"select","session":null}
```
Segue una sessione precisa (rotella sul widget); `null` torna a quella corrente di Windows.

```json
{"type":"ping"}
```

## Debug

`buz-media-bridge.exe --dump` apre una console e stampa i messaggi (le copertine in forma abbreviata).
È solo lettura finché non si scrivono comandi su stdin.

## Distribuzione

L'exe è dentro il jar in `assets/buzclient/native/windows-x64/` insieme a `buz-media-bridge.exe.sha256`.
Al primo avvio viene copiato in `config/buzclient/native/buz-media-bridge-<inizio hash>.exe`; prima di ogni
avvio l'hash del file viene ricontrollato e, se non corrisponde, il bridge **non** viene eseguito.
