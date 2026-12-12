# Privacy del widget musica

- Il widget legge **solo** i dati che Windows già mostra nel riquadro multimediale: titolo, artista, album,
  durata, posizione, stato di riproduzione, copertina e il nome dell'app che suona.
- Nessun account da collegare (Spotify, Apple, Google…) e nessun token.
- Il bridge `buz-media-bridge.exe` **non usa la rete**: parla con Minecraft solo tramite stdin/stdout del
  processo, senza porte aperte.
- Su disco finiscono solo l'eseguibile del bridge (`config/buzclient/native/`) e la cache dei testi (vedi sotto).
  Copertine e metadati restano in memoria (le ultime 8 copertine) e spariscono alla chiusura del gioco.
- I comandi (play, pausa, brano successivo…) partono solo da un tuo clic o da una tua scorciatoia.
- Per spegnere tutto: disattiva il modulo **In riproduzione** nel menu (Shift destro). Il bridge si chiude
  entro 15 s.

## Testi (LRCLIB)

L'unica connessione a internet della funzione musica è la ricerca dei testi su [LRCLIB](https://lrclib.net),
un archivio pubblico e gratuito di testi sincronizzati:

- vengono inviati **solo titolo, artista, album e durata** del brano, con User-Agent `BuzClient/<versione>`;
  nessun nome utente, account, IP del server o altro dato personale;
- al massimo una ricerca per cambio brano, dopo 800 ms (saltando di brano in brano non parte niente);
- i risultati (anche "non trovato", per 7 giorni) restano in `config/buzclient/lyrics-cache/`, massimo 50 MB;
- con **Testi online** disattivato (impostazioni di *In riproduzione*) non parte nessuna richiesta: si usano
  solo la cache e i file `.lrc` messi a mano in `config/buzclient/lyrics/<Artista> - <Titolo>.lrc`.

Il brano che ascolti non viene mai condiviso con il server di gioco né con altri giocatori.
