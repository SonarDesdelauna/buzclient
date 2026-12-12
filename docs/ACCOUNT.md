# Login con account Microsoft

BuzClient permette di accedere con il proprio account Microsoft dalla schermata principale
(riquadro con il nome in alto a sinistra → **Accedi con Microsoft**).

## Come funziona per il giocatore

1. Premi **Accedi con Microsoft**: si apre il browser sulla pagina di accesso di Microsoft.
2. Accedi come fai di solito: quando compare "Fatto!" puoi tornare al gioco. BuzClient **non vede mai** email e password:
   riceve solo i token che Microsoft gli consegna dopo il tuo accesso.
3. Resti collegato per **30 giorni**. I token si rinnovano da soli, ma il conto dei 30 giorni parte dal login e non si azzera.
   Dopo 30 giorni l'account viene scollegato e nella schermata principale compare "Sessione scaduta: accedi di nuovo".
4. Puoi salvare più account, passare dall'uno all'altro o tornare all'account con cui il launcher ha avviato il gioco.
   Si può cambiare account solo dalla schermata principale, non dentro un mondo.

## Giocare senza internet

Chi ha già fatto l'accesso può giocare offline con il proprio nome, nei mondi sul PC, fino alla fine dei 30 giorni.
Il gioco deve essere già stato scaricato. Per i server, quando torna internet, bisogna riavviare il gioco.
Non esiste un accesso "ospite": un account viene salvato solo dopo che Mojang ha confermato che possiede Minecraft.

I token sono salvati in `config/buzclient/accounts.json` e cifrati con DPAPI di Windows: il file è legato al tuo utente
di Windows e non si può usare copiandolo su un altro PC.

Il launcher accede allo stesso modo (`installer/src/auth.rs`) e tiene i suoi account, sempre cifrati, in
`%LOCALAPPDATA%\BuzClient\accounts.dat`. Il gioco parte già collegato con l'account scelto lì.

## Configurazione per chi distribuisce BuzClient (obbligatoria)

Microsoft e Mojang richiedono che ogni programma che fa il login a Minecraft usi un'applicazione registrata
e **approvata**. Senza questi passaggi il pulsante mostra "Login Microsoft non configurato".

1. Vai su <https://portal.azure.com> → **Microsoft Entra ID** → **Registrazioni app** → **Nuova registrazione**.
   - Nome: `BuzClient`
   - Tipi di account supportati: **Solo account Microsoft personali**
   - URI di reindirizzamento: **Client pubblico/nativo (dispositivi mobili e desktop)**, `http://localhost` (il browser riporta lì la risposta)
2. Nella pagina dell'app → **Autenticazione** → attiva **Consenti flussi client pubblici**.
3. Copia l'**ID applicazione (client)**.
4. Chiedi a Mojang di abilitare l'app per l'API Minecraft tramite il modulo ufficiale:
   <https://aka.ms/mce-reviewappid>. Finché l'approvazione non arriva, il login si ferma all'ultimo passaggio con
   "L'app Azure non è ancora approvata da Mojang".
Il client ID dell'app BuzClient è già incorporato (`AccountManager.DEFAULT_CLIENT_ID`); resta da ottenere l'approvazione di Mojang (punto 4).

5. Solo per usare un'altra app: inserisci il suo client ID in `config/buzclient/auth.json` (il file viene creato al primo avvio):

```json
{
  "clientId": "00000000-0000-0000-0000-000000000000"
}
```

Non usare il client ID di altri launcher: viola i termini di Microsoft e può essere bloccato in qualsiasi momento.

## Passaggi tecnici

Authorization code con PKCE e ritorno su `http://localhost:<porta>` (`login.microsoftonline.com/consumers`) → Xbox Live (`user.auth.xboxlive.com`) → XSTS
(`xsts.auth.xboxlive.com`) → servizi Minecraft (`api.minecraftservices.com/authentication/login_with_xbox`)
→ profilo (`/minecraft/profile`). Codice in `client/src/main/java/dev/buzclient/auth/`.
