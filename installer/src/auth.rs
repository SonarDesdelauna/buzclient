//! Accesso con l'account Microsoft (nel browser, con ritorno al launcher e PKCE) e account salvati.
//!
//! La password si scrive solo sul sito di Microsoft: qui arrivano dei token, che restano su questo PC cifrati da Windows.
//! Poi il giro è quello di `MicrosoftAuth.java` nella mod: Microsoft → Xbox Live → XSTS → Minecraft.

use crate::net::{agent as plain_agent, write_atomic};
use crate::win;
use base64::Engine;
use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use serde_json::{Value, json};
use sha2::{Digest, Sha256};
use std::io::{Read, Write};
use std::net::{Ipv4Addr, TcpListener, TcpStream};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering::Relaxed};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

/// App "BuzClient" registrata su Azure: è un identificativo pubblico, non un segreto.
const CLIENT_ID: &str = "f2635b45-26f9-4ac7-9e21-8e60245f0f9b";
const OAUTH: &str = "https://login.microsoftonline.com/consumers/oauth2/v2.0";
const SCOPE: &str = "XboxLive.signin offline_access";
const DAY: u64 = 86_400;
/// Dopo 30 giorni dall'accesso si chiede di rifarlo.
const SESSION: u64 = 30 * DAY;

#[derive(Debug, PartialEq)]
pub enum Error {
    /// Serve rifare l'accesso.
    Relogin(String),
    /// I server non si raggiungono proprio: di solito manca internet.
    Offline(String),
    Other(String),
}

impl Error {
    pub fn message(self) -> String {
        match self {
            Error::Relogin(m) | Error::Offline(m) | Error::Other(m) => m,
        }
    }
}

fn other(m: &str) -> Error {
    Error::Other(m.into())
}

#[derive(Clone, PartialEq)]
pub struct Account {
    pub uuid: String,
    pub name: String,
    pub token: String,
    expires: u64,
    refresh: String,
    login: u64,
}

impl Account {
    /// Solo per le prove con il server Sync locale (che accetta i nomi "Test…" senza Mojang): un account finto.
    pub fn debug(name: &str) -> Self {
        let uuid: String = name.bytes().map(|b| format!("{b:02x}")).collect::<String>();
        let uuid = std::env::var("BUZ_DEBUG_UUID").unwrap_or_else(|_| format!("{uuid:0<32}")[..32].to_string());
        Self { uuid, name: name.into(), token: String::new(), expires: u64::MAX, refresh: String::new(), login: now() }
    }
}

/// Accesso in corso: la pagina da aprire e la porta, raggiungibile solo da questo PC, su cui il browser riporta la risposta.
pub struct Login {
    pub url: String,
    listener: TcpListener,
    redirect: String,
    verifier: String,
    state: String,
}

fn now() -> u64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map_or(0, |d| d.as_secs())
}

// ------------------------------------------------------------------ rete

fn read(resp: Result<ureq::http::Response<ureq::Body>, ureq::Error>) -> Result<(u16, Value), Error> {
    let mut resp = resp.map_err(|e| Error::Offline(lf!("Non riesco a collegarmi ai server di accesso. Controlla internet e riprova ({e}).", "Can't reach the sign-in servers. Check your internet and try again ({e}).")))?;
    let body = resp.body_mut().with_config().limit(1024 * 1024).read_to_string().unwrap_or_default();
    Ok((resp.status().as_u16(), serde_json::from_str(&body).unwrap_or(Value::Null)))
}

/// Qui anche le risposte di errore hanno un contenuto da leggere.
fn form(url: &str, fields: &[(&str, &str)]) -> Result<(u16, Value), Error> {
    read(plain_agent().post(url).config().http_status_as_error(false).build().send_form(fields.iter().copied()))
}

fn post(url: &str, body: &Value) -> Result<(u16, Value), Error> {
    let req = plain_agent().post(url).config().http_status_as_error(false).build();
    read(req.header("Content-Type", "application/json").header("Accept", "application/json").send(body.to_string()))
}

fn str_of<'a>(v: &'a Value, key: &str) -> Option<&'a str> {
    v[key].as_str().filter(|s| !s.is_empty())
}

pub fn begin() -> Result<Login, Error> {
    let local = |e: std::io::Error| Error::Other(lf!("Non riesco a preparare l'accesso ({e}).", "Can't prepare the sign-in ({e})."));
    let listener = TcpListener::bind((Ipv4Addr::LOCALHOST, 0)).map_err(local)?;
    listener.set_nonblocking(true).map_err(local)?;
    let redirect = format!("http://localhost:{}", listener.local_addr().map_err(local)?.port());
    let random = || win::random().map(|b| URL_SAFE_NO_PAD.encode(b)).map_err(Error::Other);
    let (verifier, state) = (random()?, random()?);
    let challenge = URL_SAFE_NO_PAD.encode(Sha256::digest(verifier.as_bytes()));
    let url = format!(
        "{OAUTH}/authorize?client_id={CLIENT_ID}&response_type=code&redirect_uri={}&scope={}&state={state}\
         &code_challenge={challenge}&code_challenge_method=S256&prompt=select_account",
        redirect.replace(':', "%3A").replace('/', "%2F"),
        SCOPE.replace(' ', "%20")
    );
    Ok(Login { url, listener, redirect, verifier, state })
}

/// Aspetta che il giocatore completi l'accesso nel browser. `None` se ha annullato.
pub fn wait_login(login: &Login, cancel: &AtomicBool) -> Result<Option<Account>, Error> {
    let Some(code) = wait_code(login, cancel)? else { return Ok(None) };
    let fields = [
        ("grant_type", "authorization_code"),
        ("client_id", CLIENT_ID),
        ("code", &code),
        ("redirect_uri", &login.redirect),
        ("code_verifier", &login.verifier),
        ("scope", SCOPE),
    ];
    let (_, v) = form(&format!("{OAUTH}/token"), &fields)?;
    match (str_of(&v, "access_token"), str_of(&v, "refresh_token")) {
        (Some(access), Some(refresh)) => to_minecraft(access, refresh, now()).map(Some),
        _ => Err(Error::Other(lf!("Accesso non riuscito ({}). Riprova.", "Sign-in failed ({}). Try again.", v["error"].as_str().unwrap_or(l!("risposta vuota", "empty response"))))),
    }
}

fn wait_code(login: &Login, cancel: &AtomicBool) -> Result<Option<String>, Error> {
    let end = now() + 15 * 60;
    while now() < end {
        if cancel.load(Relaxed) {
            return Ok(None);
        }
        let Ok((mut stream, _)) = login.listener.accept() else {
            std::thread::sleep(Duration::from_millis(100));
            continue;
        };
        // richieste estranee (icona del sito, altri programmi) non hanno il nostro `state`: si ignorano
        let answer = read_target(&mut stream).and_then(|t| parse_answer(&t, &login.state));
        let (status, title, text) = match &answer {
            Some(Ok(_)) => ("200 OK", l!("Fatto!", "Done!"), l!("Puoi chiudere questa pagina e tornare a BuzClient.", "You can close this page and go back to BuzClient.")),
            Some(Err(_)) => ("200 OK", l!("Accesso annullato", "Sign-in cancelled"), l!("Torna a BuzClient per riprovare.", "Go back to BuzClient to try again.")),
            None => ("404 Not Found", "BuzClient", ""),
        };
        let page = format!(
            "<!doctype html><html lang=it><meta charset=utf-8><title>BuzClient</title>\
             <body style=\"background:#14161e;color:#fff;font-family:sans-serif;text-align:center;padding-top:20vh\">\
             <h1 style=\"color:#ffb020\">{title}</h1><p>{text}</p>"
        );
        let _ = write!(stream, "HTTP/1.1 {status}\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{page}", page.len());
        match answer {
            Some(Ok(code)) => return Ok(Some(code)),
            Some(Err(e)) if e == "access_denied" => return Err(other(l!("Accesso annullato nella pagina di Microsoft.", "Sign-in cancelled on Microsoft's page."))),
            Some(Err(e)) => return Err(Error::Other(lf!("Microsoft ha rifiutato l'accesso ({e}).", "Microsoft refused the sign-in ({e})."))),
            None => {}
        }
    }
    Err(other(l!("È passato troppo tempo: premi Accedi per riprovare.", "It took too long: press Sign in to try again.")))
}

/// Indirizzo chiesto dal browser ("/?code=…").
fn read_target(stream: &mut TcpStream) -> Option<String> {
    stream.set_nonblocking(false).ok()?;
    stream.set_read_timeout(Some(Duration::from_secs(2))).ok()?;
    stream.set_write_timeout(Some(Duration::from_secs(2))).ok()?;
    let (mut data, mut buf) = (Vec::new(), [0u8; 4096]);
    while !data.windows(4).any(|w| w == b"\r\n\r\n") && data.len() < 64 * 1024 {
        match stream.read(&mut buf) {
            Ok(n) if n > 0 => data.extend_from_slice(&buf[..n]),
            _ => break,
        }
    }
    let text = String::from_utf8_lossy(&data);
    text.strip_prefix("GET ")?.split(' ').next().map(String::from)
}

fn parse_answer(target: &str, state: &str) -> Option<Result<String, String>> {
    let query = target.strip_prefix("/?")?;
    let get = |key: &str| query.split('&').filter_map(|p| p.split_once('=')).find(|(k, _)| *k == key).map(|(_, v)| percent_decode(v));
    if get("state")? != state {
        return None;
    }
    get("code").map(Ok).or_else(|| get("error").map(Err))
}

fn percent_decode(s: &str) -> String {
    let mut out = Vec::new();
    let mut bytes = s.bytes();
    while let Some(b) = bytes.next() {
        let digit = |b: Option<u8>| b.and_then(|b| (b as char).to_digit(16));
        match b {
            b'%' => match (digit(bytes.next()), digit(bytes.next())) {
                (Some(h), Some(l)) => out.push((h * 16 + l) as u8),
                _ => return String::new(),
            },
            b'+' => out.push(b' '),
            b => out.push(b),
        }
    }
    String::from_utf8(out).unwrap_or_default()
}

/// Account pronto per giocare, e se si gioca offline: rinnova il token quando è vecchio.
///
/// Offline vale solo per un account già salvato: ci arriva solo chi ha fatto l'accesso e possiede Minecraft.
pub fn fresh(account: &Account) -> Result<(Account, bool), Error> {
    fresh_with(account, renew)
}

fn fresh_with(account: &Account, renew: impl Fn(&Account) -> Result<Account, Error>) -> Result<(Account, bool), Error> {
    if now() >= account.login + SESSION {
        return Err(Error::Relogin(l!("Sono passati 30 giorni dall'ultimo accesso: rientra con Microsoft.", "It's been 30 days since your last sign-in: sign in with Microsoft again.").into()));
    }
    let left = account.expires.saturating_sub(now());
    if left > 12 * 3600 {
        return Ok((account.clone(), false));
    }
    match renew(account) {
        // internet a singhiozzo: se il token vale ancora un po', si gioca lo stesso
        Err(Error::Offline(_) | Error::Other(_)) if left > 600 => Ok((account.clone(), false)),
        Err(Error::Offline(_)) => Ok((account.clone(), true)),
        r => r.map(|a| (a, false)),
    }
}

fn renew(account: &Account) -> Result<Account, Error> {
    let fields = [("grant_type", "refresh_token"), ("client_id", CLIENT_ID), ("refresh_token", account.refresh.as_str()), ("scope", SCOPE)];
    let (_, v) = form(&format!("{OAUTH}/token"), &fields)?;
    match str_of(&v, "access_token") {
        Some(access) => to_minecraft(access, str_of(&v, "refresh_token").unwrap_or(&account.refresh), account.login),
        None if matches!(v["error"].as_str(), Some("invalid_grant" | "interaction_required")) => {
            Err(Error::Relogin(l!("L'accesso non è più valido: rientra con Microsoft.", "Your sign-in has expired: sign in with Microsoft again.").into()))
        }
        None => Err(other(l!("Microsoft non risponde come dovrebbe. Riprova tra poco.", "Microsoft isn't responding properly. Try again soon."))),
    }
}

fn to_minecraft(access: &str, refresh: &str, login: u64) -> Result<Account, Error> {
    let (_, xbl) = post(
        "https://user.auth.xboxlive.com/user/authenticate",
        &json!({"Properties": {"AuthMethod": "RPS", "SiteName": "user.auth.xboxlive.com", "RpsTicket": format!("d={access}")},
            "RelyingParty": "http://auth.xboxlive.com", "TokenType": "JWT"}),
    )?;
    let hash = xbl.pointer("/DisplayClaims/xui/0/uhs").and_then(Value::as_str);
    let (Some(xbl_token), Some(hash)) = (str_of(&xbl, "Token"), hash) else {
        return Err(other(l!("Xbox Live non risponde. Riprova tra poco.", "Xbox Live isn't responding. Try again soon.")));
    };
    let (_, xsts) = post(
        "https://xsts.auth.xboxlive.com/xsts/authorize",
        &json!({"Properties": {"SandboxId": "RETAIL", "UserTokens": [xbl_token]}, "RelyingParty": "rp://api.minecraftservices.com/", "TokenType": "JWT"}),
    )?;
    let Some(xsts_token) = str_of(&xsts, "Token") else { return Err(xsts_error(&xsts)) };
    let (status, mc) = post(
        "https://api.minecraftservices.com/authentication/login_with_xbox",
        &json!({"identityToken": format!("XBL3.0 x={hash};{xsts_token}")}),
    )?;
    let Some(token) = str_of(&mc, "access_token") else { return Err(minecraft_error(status)) };
    let expires = now() + mc["expires_in"].as_u64().unwrap_or(DAY);

    let req = plain_agent().get("https://api.minecraftservices.com/minecraft/profile").config().http_status_as_error(false).build();
    let (status, profile) = read(req.header("Authorization", format!("Bearer {token}")).call())?;
    if status == 404 {
        return Err(other(l!("Questo account non ha Minecraft: Java Edition. Accedi con l'account con cui hai comprato il gioco.", "This account doesn't own Minecraft: Java Edition. Sign in with the account you bought the game with.")));
    }
    let (Some(uuid), Some(name)) = (str_of(&profile, "id"), str_of(&profile, "name")) else {
        return Err(other(l!("Non riesco a leggere il profilo di Minecraft. Riprova tra poco.", "Can't read the Minecraft profile. Try again soon.")));
    };
    Ok(Account { uuid: uuid.replace('-', ""), name: name.into(), token: token.into(), expires, refresh: refresh.into(), login })
}

fn xsts_error(v: &Value) -> Error {
    other(match v["XErr"].as_u64() {
        Some(2148916233) => l!("Questo account Microsoft non ha un profilo Xbox: crealo gratis su xbox.com e riprova.", "This Microsoft account has no Xbox profile: create one for free on xbox.com and try again."),
        Some(2148916238) => l!("È l'account di un minore: un adulto deve aggiungerlo a una famiglia Microsoft, poi riprova.", "This is a child account: an adult must add it to a Microsoft family, then try again."),
        _ => l!("Xbox Live ha rifiutato l'accesso. Riprova tra poco.", "Xbox Live refused the sign-in. Try again soon."),
    })
}

fn minecraft_error(status: u16) -> Error {
    other(match status {
        403 => l!("L'accesso a Microsoft è riuscito, ma Mojang non ha ancora approvato BuzClient. Appena arriva l'approvazione funzionerà da solo.", "Microsoft sign-in worked, but Mojang hasn't approved BuzClient yet. It will work by itself once approved."),
        429 => l!("Troppi tentativi ravvicinati: aspetta qualche minuto e riprova.", "Too many attempts: wait a few minutes and try again."),
        _ => l!("I server di Minecraft non rispondono. Riprova tra poco.", "Minecraft's servers aren't responding. Try again soon."),
    })
}

// ------------------------------------------------------------------ account salvati

pub struct Accounts {
    file: PathBuf,
    list: Vec<Account>,
    selected: usize,
}

impl Accounts {
    pub fn load(data: &Path) -> Self {
        let file = data.join("accounts.dat");
        let root: Value = std::fs::read(&file).ok().and_then(|b| win::unprotect(&b).ok()).and_then(|b| serde_json::from_slice(&b).ok()).unwrap_or(Value::Null);
        let list: Vec<Account> = root["accounts"].as_array().into_iter().flatten().filter_map(parse).collect();
        let selected = (root["selected"].as_u64().unwrap_or(0) as usize).min(list.len().saturating_sub(1));
        Self { file, list, selected }
    }

    fn save(&self) -> Result<(), String> {
        let list: Vec<Value> = self
            .list
            .iter()
            .map(|a| json!({"uuid": a.uuid, "name": a.name, "token": a.token, "expires": a.expires, "refresh": a.refresh, "login": a.login}))
            .collect();
        write_atomic(&self.file, &win::protect(json!({"selected": self.selected, "accounts": list}).to_string().as_bytes())?)
    }

    pub fn list(&self) -> &[Account] {
        &self.list
    }

    pub fn selected(&self) -> Option<&Account> {
        self.list.get(self.selected)
    }

    pub fn select(&mut self, i: usize) -> Result<(), String> {
        self.selected = i.min(self.list.len().saturating_sub(1));
        self.save()
    }

    /// Aggiunge l'account, o aggiorna quello già salvato con lo stesso profilo.
    pub fn put(&mut self, account: Account, select: bool) -> Result<(), String> {
        let i = match self.list.iter().position(|a| a.uuid == account.uuid) {
            Some(i) => {
                self.list[i] = account;
                i
            }
            None => {
                self.list.push(account);
                self.list.len() - 1
            }
        };
        if select {
            self.selected = i;
        }
        self.save()
    }

    pub fn remove(&mut self, i: usize) -> Result<(), String> {
        self.list.remove(i);
        if self.selected > i || self.selected == self.list.len() {
            self.selected = self.selected.saturating_sub(1);
        }
        self.save()
    }
}

fn parse(v: &Value) -> Option<Account> {
    let s = |k| str_of(v, k).map(String::from);
    Some(Account { uuid: s("uuid")?, name: s("name")?, token: s("token")?, expires: v["expires"].as_u64()?, refresh: s("refresh")?, login: v["login"].as_u64()? })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn account(name: &str, login: u64, expires: u64) -> Account {
        Account { uuid: format!("id-{name}"), name: name.into(), token: "segreto".into(), expires, refresh: "rinnovo".into(), login }
    }

    #[test]
    fn accounts_are_saved_encrypted_and_switchable() {
        let dir = std::env::temp_dir().join(format!("buz-accounts-{}", std::process::id()));
        let mut a = Accounts::load(&dir);
        assert!(a.selected().is_none());
        a.put(account("A", 1, 2), true).unwrap();
        a.put(account("B", 1, 2), true).unwrap();
        a.put(account("A", 5, 6), false).unwrap();
        let raw = std::fs::read(dir.join("accounts.dat")).unwrap();
        assert!(!raw.windows(7).any(|w| w == b"segreto"));
        let mut b = Accounts::load(&dir);
        assert_eq!(b.list().len(), 2);
        assert_eq!(b.selected().unwrap().name, "B");
        assert_eq!(b.list()[0].login, 5);
        b.remove(0).unwrap();
        assert_eq!(b.selected().unwrap().name, "B");
        b.remove(0).unwrap();
        assert!(b.selected().is_none());
        std::fs::write(dir.join("accounts.dat"), b"rotto").unwrap();
        assert!(Accounts::load(&dir).list().is_empty());
        std::fs::remove_dir_all(&dir).unwrap();
    }

    #[test]
    fn session_lasts_thirty_days() {
        let n = now();
        assert!(fresh(&account("A", n - DAY, n + DAY)).is_ok());
        assert!(matches!(fresh(&account("A", n - 31 * DAY, n + DAY)), Err(Error::Relogin(_))));
    }

    #[test]
    fn saved_account_plays_offline_until_the_session_ends() {
        let n = now();
        let offline = |_: &Account| Err(Error::Offline(String::new()));
        let old = account("A", n - 5 * DAY, n - 4 * DAY);
        assert!(matches!(fresh_with(&old, offline), Ok((a, true)) if a.name == "A"));
        assert!(matches!(fresh_with(&account("A", n - DAY, n + 3600), offline), Ok((_, false))));
        assert!(matches!(fresh_with(&account("A", n - 31 * DAY, n - 30 * DAY), offline), Err(Error::Relogin(_))));
        // se i server rispondono di no, non si passa offline
        assert!(fresh_with(&old, |_| Err(other("no"))).is_err());
        assert!(fresh_with(&old, |_| Err(Error::Relogin(String::new()))).is_err());
    }

    #[test]
    fn missing_approval_is_explained() {
        assert!(minecraft_error(403).message().contains("approvato"));
        assert!(xsts_error(&json!({"XErr": 2148916233u64})).message().contains("xbox.com"));
    }

    #[test]
    fn browser_answer_is_received_and_strangers_are_ignored() {
        let login = begin().map_err(Error::message).unwrap();
        assert!(login.url.contains("redirect_uri=http%3A%2F%2Flocalhost%3A") && !login.url.contains(' '));
        let address = login.listener.local_addr().unwrap();
        let state = login.state.clone();
        let browser = std::thread::spawn(move || {
            let ask = |target: &str| {
                let mut s = TcpStream::connect(address).unwrap();
                write!(s, "GET {target} HTTP/1.1\r\nHost: localhost\r\n\r\n").unwrap();
                let mut answer = String::new();
                s.read_to_string(&mut answer).unwrap();
                answer
            };
            assert!(ask("/favicon.ico").contains("404"));
            assert!(ask("/?code=falso&state=altro").contains("404"));
            ask(&format!("/?code=M.C5%21a%2Ab&state={state}"))
        });
        let code = wait_code(&login, &AtomicBool::new(false)).map_err(Error::message).unwrap();
        assert_eq!(code.unwrap(), "M.C5!a*b");
        assert!(browser.join().unwrap().contains("Fatto!"));
        assert_eq!(parse_answer("/?error=access_denied&state=s", "s"), Some(Err("access_denied".into())));
        assert!(wait_code(&login, &AtomicBool::new(true)).is_ok_and(|c| c.is_none()));
    }

    /// Controlla che Microsoft riconosca l'app, senza accedere: `cargo test real_app -- --ignored`
    #[test]
    #[ignore]
    fn real_app_is_known() {
        let fields = [("grant_type", "refresh_token"), ("client_id", CLIENT_ID), ("refresh_token", "finto"), ("scope", SCOPE)];
        assert_eq!(form(&format!("{OAUTH}/token"), &fields).unwrap().1["error"], "invalid_grant");
    }
}
