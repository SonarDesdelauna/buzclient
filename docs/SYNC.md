# BuzClient Sync — vedere emote e cosmetici degli altri

Progetto, non ancora costruito. Scopo: se due giocatori hanno BuzClient e si vedono in gioco, ognuno vede i
cosmetici e le emote dell'altro. Tutto il resto del client continua a funzionare anche se questo servizio è spento.

## Come funziona, in breve

```
 BuzClient (tu)                Server BuzClient Sync              BuzClient (amico)
     │  1. collegamento (WebSocket cifrato)  │                              │
     │──────────────────────────────────────►│                              │
     │  2. "dimostra di essere tu"           │                              │
     │◄──────────────────────────────────────│                              │
     │  3. prova tramite Mojang (vedi sotto) │                              │
     │──────────────────────────────────────►│── chiede a Mojang: è vero? ─►│
     │  4. "indosso cappello X, ali Y"       │                              │
     │──────────────────────────────────────►│                              │
     │                                       │◄── "vicino a me ci sono      │
     │                                       │     questi UUID: ..."         │
     │                                       │── "quello lì indossa X, Y" ─►│
     │  5. "ballo l'emote Z, ora"            │                              │
     │──────────────────────────────────────►│── "quello lì balla Z" ──────►│
```

## 1. Identità: chi sei, senza dare a noi il tuo token

È lo stesso metodo che usano tutti i server Minecraft in modalità online:

1. Il server Sync manda al client un codice casuale (`challenge`).
2. Il client chiama **Mojang** (`sessionserver.mojang.com/session/minecraft/join`) con il suo token e un hash del
   codice. Il token va solo a Mojang, come quando entri in un server.
3. Il server Sync chiede a **Mojang** (`.../session/minecraft/hasJoined?username=…&serverId=…`) se quel giocatore ha
   davvero fatto il passaggio 2. Mojang risponde con nome e UUID.

Risultato: il server Sync sa con certezza quale account Minecraft è collegato, ma non vede mai password né token.
Nessuno può far ballare o vestire l'account di un altro. Chi non possiede Minecraft non passa il controllo.

## 2. Cosa riceve e cosa manda il server

Messaggi JSON piccoli, solo valori da elenchi chiusi (niente testo libero, quindi niente chat o insulti da moderare):

| Dal client | Significato | Controlli |
|---|---|---|
| `hello {version}` | inizio | versione del protocollo |
| `auth {name}` | ho fatto il passaggio con Mojang | verifica `hasJoined` |
| `look {cosmetics: [id…]}` | cosa indosso | solo id del catalogo, al massimo 1 per slot |
| `emote {id}` | sto iniziando un'emote | solo id del catalogo, al massimo 1 ogni 2 s |
| `watch {add: [uuid…], remove: [uuid…]}` | giocatori BuzClient che vedo vicino | al massimo 200 alla volta |

| Dal server | Significato |
|---|---|
| `challenge {code}` | codice per il passaggio con Mojang |
| `ready` | identità confermata |
| `state {uuid, cosmetics, emote?, since?}` | aspetto attuale di un giocatore che guardi |
| `emote {uuid, id}` | un giocatore che guardi ha iniziato un'emote |

Il client manda `watch` con gli UUID dei giocatori che compaiono nel mondo vicino a lui. **Non manda l'indirizzo del
server Minecraft**: al servizio basta sapere quali UUID ti interessano. Così il server Sync non sa dove giochi.

## 3. Dati e privacy

- Tenuti in memoria finché sei collegato: UUID, nome, cosmetici indossati, emote in corso, chi stai guardando.
- Salvati su disco: niente. Alla disconnessione si cancella tutto.
- Nessun registro con indirizzi IP oltre a quelli tecnici del fornitore di hosting.
- Nel client: interruttore **"Condividi cosmetici ed emote"** nelle impostazioni. Al primo avvio si chiede, con una
  frase chiara; se dici no il client non si collega mai.
- La pagina della privacy del sito (oggi dice "BuzClient non ha server suoi") va aggiornata **prima** di accendere
  il servizio.

## 4. Dove gira il server

Consigliato: **Cloudflare Workers con Durable Objects** (TypeScript).
- Le connessioni WebSocket restano aperte senza costi mentre sono ferme ("hibernation").
- Il piano gratuito basta per centinaia di giocatori insieme; oltre, pochi euro al mese.
- Niente macchina da tenere aggiornata.
- Serve un account Cloudflare a tuo nome: lo crei tu, io non creo account.

Alternativa: un piccolo server virtuale (circa 4-5 €/mese) con un programma in Rust. Più controllo, ma va aggiornato e
sorvegliato.

## 5. Nel client

- Nuovo `SyncClient` in un thread a parte: si collega, si ricollega da solo con attesa crescente (1 s, 2 s, 4 s… fino a
  1 min), e non blocca mai il gioco.
- Ogni tick: confronta i giocatori visibili con l'ultimo `watch` e manda solo le differenze.
- `CosmeticLayer` e `EmotePlayer` disegnano anche gli altri giocatori usando lo stato ricevuto (oggi disegnano solo te).
- Le emote degli altri partono quando arriva il messaggio e si fermano dopo 5 secondi o quando quel giocatore si muove,
  come le tue.
- I cosmetici degli altri si vedono solo se anche tu hai acceso lo scambio.
- La 1.8.9 (dalla 0.1.9) usa lo stesso server (`legacy/.../sync/LegacySync.java`). Non ha la chiave della chat già
  pronta: la chiede a Mojang (`POST api.minecraftservices.com/player/certificates`, col token solo verso Mojang) e poi
  firma il codice come le altre versioni. Le braccia e le gambe nei balletti restano dritte.

## 6. Abusi

- Limiti per connessione: 10 messaggi al secondo, 1 emote ogni 2 secondi; chi esagera viene scollegato.
- Una sola connessione per account; una nuova chiude quella vecchia.
- Gli id sconosciuti vengono scartati, quindi un client modificato non può inventare cosmetici.

## 7. Fasi

1. Server: identità con Mojang, `look`, `watch`, `state`. Prova con due account di test.
2. Client 26.3 e 1.21.11: interruttore, collegamento, disegno dei cosmetici degli altri.
3. Emote degli altri.
4. Pagina privacy aggiornata, poi accensione e pubblicazione.
5. 1.8.9: fatto nella 0.1.9.

## Stato

- Fase 1 fatta: il server è in `sync/` (`src/protocol.ts` la logica, `src/index.ts` la parte Cloudflare).
  - `npm test` in `sync/`: test della logica con Node, senza installare niente.
  - `npx wrangler dev`: server in locale. Il file `.dev.vars` (mai pubblicato) accetta account finti `Test…`.
  - `src/catalog.json` lo scrive il test `SyncCatalogTest` del client (`BUZ_WRITE_CATALOG=1`) e lo stesso test fallisce
    se l'elenco è vecchio.
- Fase 2 fatta (e quasi tutta la 3): il client 26.3 e 1.21.11 si collega (`sync/SyncClient.java`), manda cosmetici,
  emote e giocatori visibili, e disegna cosmetici ed emote degli altri. Interruttore "Condividi cosmetici ed emote"
  nelle impostazioni, spento di base; la domanda al primo avvio compare solo quando il servizio ha un indirizzo.
  - L'indirizzo è vuoto finché il server non è online: allora il client non si collega mai.
    Per le prove: `BUZ_SYNC_URL=ws://localhost:8787/v1` e `BUZ_DEV_NAME=TestAlice` per il gioco di sviluppo.
- Per metterlo online serve il tuo account Cloudflare: `npx wrangler login`, poi `npx wrangler deploy` (lo fai tu).

## Identità dalla 0.1.6

Mojang risponde 403 alle richieste `hasJoined` che partono da Cloudflare, quindi il controllo del punto 1 non funziona
lì. Dalla 0.1.6 il client manda invece la chiave pubblica della chat (quella che Mojang dà a ogni account) con la firma
di Mojang (UUID + scadenza + chiave), e firma il codice ricevuto con la sua chiave privata. Il server controlla le due
firme con le chiavi pubbliche di Mojang (`src/mojang-keys.json`, da `api.minecraftservices.com/publickeys`) senza
chiamare Mojang. Il token non viene usato.

## Amici (dalla 0.1.12)

Lo stesso server tiene anche gli amici. Si collegano il gioco (`client: "game"`) e il launcher (`client: "launcher"`):
un account può avere una connessione per tipo; cosmetici ed emote vengono solo da quella del gioco.

| Dal client | Significato |
|---|---|
| `auth {…, client, mc}` | come prima, più il tipo di client e la versione di Minecraft |
| `presence {where, mc, server?}` | `menu`, `single` o `server` (indirizzo solo se condiviso; mai Realms né LAN) |
| `friend_add {uuid, name}` | richiesta d'amicizia; l'UUID lo chiede a Mojang chi aggiunge |
| `friend_accept {uuid}` / `friend_remove {uuid}` | accetta; toglie, rifiuta o annulla |
| `invite {uuid}` | invita un amico nel server in cui sei (al massimo uno ogni 3 s) |
| `dm {to, text}` | messaggio a un amico (al massimo 256 caratteri, senza colori); se è offline aspetta sul server |
| `forget` | cancella dal server nome, amici e richieste |

| Dal server | Significato |
|---|---|
| `friends {friends: [{uuid, name, status, online?, mc?, where?, server?}]}` | elenco completo (dopo l'accesso e a ogni cambio) |
| `friend {…}` | un amico è cambiato (online, server…) |
| `invite {uuid, name, server, mc}` / `dm {from, name, text, at?}` / `dm_sent {to, text, ok, queued?}` | inviti e messaggi |
| `notice {key, uuid?}` | esito di un'azione (`invite_sent`, `offline`, `too_many`, `forgotten`…) |

- Su disco (SQLite del Durable Object): tabella `players` (UUID, nome, ultimo accesso) e `links` (a→b = "a vuole b";
  amici se c'è anche b→a). Gli inviti non si salvano. I messaggi per un amico offline restano nella tabella `mail` finché non si collega (poi si cancellano), al massimo 50 per giocatore e per 30 giorni; `forget` cancella anche quelli.
- Stato online e server solo tra amici; chi ha solo una richiesta vede nome e stato della richiesta.
- Il nome mandato con `auth` lo sceglie il client: per le richieste ricevute il gioco e il launcher mostrano il nome che
  dà Mojang per quell'UUID (con "(?)" se Mojang non risponde).
- Al massimo 100 amici.
- 1.8.9: solo elenco e stato (`FriendsScreen`, dal guardaroba); aggiungere, scrivere ed entrare si fa dal launcher.
