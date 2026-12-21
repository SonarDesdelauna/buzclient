//! Amici di BuzClient nel launcher: lo stesso server Sync del gioco (docs/SYNC.md, "Amici"), collegato come "launcher".
//! Un thread tiene aperto il WebSocket; la finestra legge lo stato condiviso e manda comandi su un canale.
//!
//! Identità come nel gioco: Mojang dà al giocatore una chiave per la chat, firmata da Mojang; il launcher firma il
//! codice del server con quella chiave. Il token va solo a Mojang (per chiedere la chiave), mai al server BuzClient.

use crate::auth::Account;
use crate::net;
use base64::Engine;
use base64::engine::general_purpose::STANDARD as B64;
use rsa::pkcs8::DecodePrivateKey;
use rsa::signature::{SignatureEncoding, Signer};
use serde_json::{Value, json};
use std::collections::HashMap;
use std::io::ErrorKind;
use std::sync::mpsc::{self, Receiver, Sender};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

const URL: &str = "wss://buzclient-sync.windowshot-exe.workers.dev/v1";
const CERTIFICATES: &str = "https://api.minecraftservices.com/player/certificates";
pub const MAX_DM: usize = 256;

#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Status {
    Friend,
    Incoming,
    Outgoing,
}

#[derive(Clone, Debug, PartialEq)]
pub struct Friend {
    pub uuid: String,
    pub name: String,
    pub status: Status,
    pub online: bool,
    pub mc: Option<String>,
    /// "menu", "single", "server", "launcher", o None se offline.
    pub place: Option<String>,
    pub server: Option<String>,
}

impl Friend {
    pub fn can_join(&self) -> bool {
        self.status == Status::Friend && self.online && self.place.as_deref() == Some("server") && self.server.is_some()
    }

    /// Dove si trova, in parole.
    pub fn where_text(&self) -> String {
        let mc = self.mc.as_deref().unwrap_or("");
        match self.status {
            Status::Incoming => l!("Vuole essere tuo amico", "Wants to be your friend").into(),
            Status::Outgoing => l!("Richiesta mandata", "Request sent").into(),
            Status::Friend if !self.online => "Offline".into(),
            Status::Friend => match self.place.as_deref() {
                Some("launcher") => l!("Nel launcher", "In the launcher").into(),
                Some("single") => format!("In single player · {mc}"),
                Some("server") => match &self.server {
                    Some(s) => format!("{s} · {mc}"),
                    None => lf!("In un server · {mc}", "On a server · {mc}"),
                },
                _ => lf!("Nel menu · {mc}", "In the menu · {mc}"),
            },
        }
    }
}

#[derive(Clone, Debug, PartialEq)]
pub struct Message {
    pub mine: bool,
    pub text: String,
    pub at: f64,
    pub delivered: bool,
}

#[derive(Clone, Debug, PartialEq)]
pub struct Invite {
    pub server: String,
    pub mc: Option<String>,
}

/// Un avviso da mostrare (richiesta, invito, messaggio…).
#[derive(Clone, Debug, PartialEq)]
pub struct Toast {
    pub title: String,
    pub text: String,
    pub uuid: Option<String>,
}

#[derive(Default)]
pub struct State {
    pub connected: bool,
    pub loaded: bool,
    /// Perché non è collegato, se si sa.
    pub problem: Option<String>,
    friends: Vec<Friend>,
    pub chats: HashMap<String, Vec<Message>>,
    pub invites: HashMap<String, Invite>,
    pub unread: HashMap<String, usize>,
    /// Nomi veri, chiesti a Mojang, di chi ci manda una richiesta (il nome del server lo sceglie l'altro client).
    pub real_names: HashMap<String, String>,
    pub toasts: Vec<(f64, Toast)>,
    /// Esito dell'ultima azione (aggiungi amico…), con vero se è un errore.
    pub status_line: Option<(String, bool, f64)>,
    /// Giocatori BuzClient collegati adesso: (in gioco, solo nel launcher). Solo numeri, dal server.
    pub online: Option<(u64, u64)>,
    /// Dove si salvano le chat dell'account collegato (cifrate per l'utente di Windows).
    chat_file: Option<std::path::PathBuf>,
}

impl State {
    /// Carica le chat salvate per questo account (una volta, quando ci si collega la prima volta).
    fn load_chats(&mut self, path: std::path::PathBuf) {
        if self.chat_file.as_ref() == Some(&path) {
            return;
        }
        self.chats.clear();
        if let Some(v) = std::fs::read(&path).ok().and_then(|b| crate::win::unprotect(&b).ok()).and_then(|b| serde_json::from_slice::<Value>(&b).ok())
            && let Some(map) = v.as_object()
        {
            for (uuid, list) in map {
                let msgs: Vec<Message> = list
                    .as_array()
                    .map(|a| {
                        a.iter()
                            .filter_map(|m| Some(Message { mine: m["mine"].as_bool()?, text: m["text"].as_str()?.to_string(), at: m["at"].as_f64()?, delivered: m["delivered"].as_bool().unwrap_or(true) }))
                            .collect()
                    })
                    .unwrap_or_default();
                self.chats.insert(uuid.clone(), msgs);
            }
        }
        self.chat_file = Some(path);
    }

    fn save_chats(&self) {
        let Some(path) = &self.chat_file else { return };
        let map: serde_json::Map<String, Value> = self
            .chats
            .iter()
            .map(|(k, v)| (k.clone(), Value::Array(v.iter().map(|m| json!({"mine": m.mine, "text": m.text, "at": m.at, "delivered": m.delivered})).collect())))
            .collect();
        if let Ok(data) = crate::win::protect(&serde_json::to_vec(&Value::Object(map)).unwrap_or_default()) {
            if let Some(dir) = path.parent() {
                let _ = std::fs::create_dir_all(dir);
            }
            let tmp = path.with_extension("tmp");
            if std::fs::write(&tmp, data).is_ok() {
                let _ = std::fs::rename(&tmp, path);
            }
        }
    }
}

fn now() -> f64 {
    std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map_or(0.0, |d| d.as_secs_f64())
}

fn parse(o: &Value) -> Option<Friend> {
    let status = match o["status"].as_str()? {
        "friend" => Status::Friend,
        "incoming" => Status::Incoming,
        "outgoing" => Status::Outgoing,
        _ => return None,
    };
    let online = o["online"].as_bool().unwrap_or(false);
    let s = |k: &str| o[k].as_str().map(str::to_string);
    Some(Friend { uuid: s("uuid")?, name: s("name").unwrap_or_else(|| "?".into()), status, online, mc: s("mc"), place: if online { s("where") } else { None }, server: s("server") })
}

impl State {
    /// Richieste ricevute, poi amici (online prima), poi richieste mandate.
    pub fn list(&self) -> Vec<Friend> {
        let mut out = self.friends.clone();
        let rank = |s: Status| match s {
            Status::Incoming => 0,
            Status::Friend => 1,
            Status::Outgoing => 2,
        };
        out.sort_by_key(|f| (rank(f.status), !f.online, f.name.to_lowercase()));
        out
    }

    pub fn get(&self, uuid: &str) -> Option<&Friend> {
        self.friends.iter().find(|f| f.uuid == uuid)
    }

    /// Nome da mostrare: per le richieste ricevute quello confermato da Mojang.
    pub fn display_name(&self, f: &Friend) -> String {
        if f.status != Status::Incoming {
            return f.name.clone();
        }
        self.real_names.get(&f.uuid).filter(|n| !n.is_empty()).cloned().unwrap_or_else(|| "…".into())
    }

    /// Richieste, messaggi non letti e inviti: il numero sull'icona Amici.
    pub fn badge(&self) -> usize {
        self.friends.iter().filter(|f| f.status == Status::Incoming).count() + self.unread.values().sum::<usize>() + self.invites.len()
    }

    fn toast(&mut self, title: &str, text: String, uuid: Option<String>) {
        self.toasts.push((now(), Toast { title: title.into(), text, uuid }));
        if self.toasts.len() > 4 {
            self.toasts.remove(0);
        }
    }

    /// Applica un messaggio del server.
    pub fn apply(&mut self, m: &Value) {
        let s = |k: &str| m[k].as_str().map(str::to_string);
        match m["t"].as_str().unwrap_or("") {
            "online" => self.online = Some((m["game"].as_u64().unwrap_or(0), m["launcher"].as_u64().unwrap_or(0))),
            "friends" => {
                let before = std::mem::take(&mut self.friends);
                self.friends = m["friends"].as_array().map(|a| a.iter().filter_map(parse).collect()).unwrap_or_default();
                let keep: Vec<String> = self.friends.iter().map(|f| f.uuid.clone()).collect();
                let before_chats = self.chats.len();
                self.chats.retain(|k, _| keep.contains(k));
                if self.chats.len() != before_chats {
                    self.save_chats();
                }
                self.invites.retain(|k, _| keep.contains(k));
                self.unread.retain(|k, _| keep.contains(k));
                if self.loaded {
                    for f in self.friends.clone() {
                        let old = before.iter().find(|o| o.uuid == f.uuid);
                        if f.status == Status::Incoming && old.is_none() {
                            self.toast("Amici", l!("Hai una nuova richiesta d'amicizia", "You have a new friend request").into(), Some(f.uuid.clone()));
                        }
                        if f.status == Status::Friend && old.is_some_and(|o| o.status == Status::Outgoing) {
                            self.toast(l!("Amici", "Friends"), lf!("{} ha accettato la tua richiesta", "{} accepted your request", f.name), Some(f.uuid.clone()));
                        }
                    }
                }
                self.loaded = true;
            }
            "friend" => {
                let Some(f) = parse(m) else { return };
                let was_offline = self.get(&f.uuid).is_some_and(|o| !o.online);
                if f.online && was_offline {
                    self.toast(l!("Amici", "Friends"), lf!("{} è online", "{} is online", f.name), Some(f.uuid.clone()));
                }
                match self.friends.iter_mut().find(|o| o.uuid == f.uuid) {
                    Some(o) => *o = f,
                    None => self.friends.push(f),
                }
            }
            "invite" => {
                let (Some(uuid), Some(server)) = (s("uuid"), s("server")) else { return };
                let Some(name) = self.get(&uuid).map(|f| f.name.clone()) else { return };
                self.toast(l!("Invito", "Invite"), lf!("{name} ti invita su {server}", "{name} invites you to {server}"), Some(uuid.clone()));
                self.invites.insert(uuid, Invite { server, mc: s("mc") });
            }
            "dm" => {
                let (Some(from), Some(text)) = (s("from"), s("text")) else { return };
                let Some(name) = self.get(&from).map(|f| f.name.clone()) else { return };
                self.toast(&name, text.clone(), Some(from.clone()));
                self.push(&from, Message { mine: false, text, at: now(), delivered: true });
                *self.unread.entry(from).or_default() += 1;
            }
            "dm_sent" => {
                let (Some(to), Some(text)) = (s("to"), s("text")) else { return };
                if self.get(&to).is_some() {
                    self.push(&to, Message { mine: true, text, at: now(), delivered: m["ok"].as_bool().unwrap_or(false) });
                }
            }
            "notice" => {
                let name = s("uuid").and_then(|u| self.get(&u).map(|f| f.name.clone())).unwrap_or_default();
                let text = match m["key"].as_str().unwrap_or("") {
                    "invite_sent" => lf!("Invito mandato a {name}", "Invite sent to {name}"),
                    "offline" => lf!("{name} non è online", "{name} is not online"),
                    "too_many" => l!("Hai già il massimo di 100 amici", "You already have the maximum of 100 friends").into(),
                    "not_found" => l!("Giocatore non trovato", "Player not found").into(),
                    "forgotten" => l!("I tuoi dati amici sono stati cancellati", "Your friends data has been deleted").into(),
                    "invite_no_server" => l!("Per invitare devi essere in un server", "You must be on a server to invite").into(),
                    _ => return,
                };
                self.status_line = Some((text, false, now()));
            }
            _ => {}
        }
    }

    fn push(&mut self, uuid: &str, msg: Message) {
        let list = self.chats.entry(uuid.to_string()).or_default();
        list.push(msg);
        if list.len() > 100 {
            list.remove(0);
        }
        self.save_chats();
    }
}

/// Testo come lo accetta il server: niente caratteri di controllo né colori, al massimo 256 caratteri.
pub fn clean(text: &str) -> String {
    let s: String = text.chars().filter(|c| !c.is_control() && *c != '\u{a7}').collect();
    s.trim().chars().take(MAX_DM).collect()
}

enum Command {
    Send(Value),
    Add(String),
    Account(Option<Account>),
}

/// Il collegamento: si crea una volta, poi si cambia account con `set_account`.
pub struct Friends {
    pub state: Arc<Mutex<State>>,
    tx: Sender<Command>,
}

impl Friends {
    pub fn start(repaint: eframe::egui::Context, data: std::path::PathBuf) -> Self {
        let state = Arc::new(Mutex::new(State::default()));
        let (tx, rx) = mpsc::channel();
        let shared = state.clone();
        std::thread::spawn(move || run(rx, shared, repaint, data));
        Self { state, tx }
    }

    pub fn set_account(&self, account: Option<Account>) {
        let _ = self.tx.send(Command::Account(account));
    }

    fn send(&self, m: Value) {
        let _ = self.tx.send(Command::Send(m));
    }

    pub fn add(&self, name: &str) {
        let _ = self.tx.send(Command::Add(name.trim().to_string()));
    }

    pub fn accept(&self, uuid: &str) {
        self.send(json!({"t": "friend_accept", "uuid": uuid}));
    }

    pub fn remove(&self, uuid: &str) {
        self.send(json!({"t": "friend_remove", "uuid": uuid}));
    }

    pub fn message(&self, uuid: &str, text: &str) {
        let text = clean(text);
        if !text.is_empty() {
            self.send(json!({"t": "dm", "to": uuid, "text": text}));
        }
    }

    pub fn forget(&self) {
        self.send(json!({"t": "forget"}));
    }
}

fn url() -> String {
    std::env::var("BUZ_SYNC_URL").ok().filter(|s| !s.is_empty()).unwrap_or_else(|| URL.into())
}

/// Thread del collegamento: si ricollega da solo con attesa crescente, e si ferma senza account.
fn run(rx: Receiver<Command>, state: Arc<Mutex<State>>, repaint: eframe::egui::Context, data: std::path::PathBuf) {
    let mut account: Option<Account> = None;
    let mut wait = Duration::from_secs(1);
    loop {
        // senza account si aspetta il prossimo comando
        while account.is_none() {
            match rx.recv() {
                Ok(Command::Account(a)) => account = a,
                Ok(_) => {}
                Err(_) => return,
            }
        }
        let acc = account.clone().unwrap();
        // le chat restano anche quando il launcher si riavvia
        state.lock().unwrap().load_chats(data.join("chats").join(format!("{}.bin", acc.uuid.chars().filter(|c| c.is_ascii_alphanumeric()).collect::<String>())));
        let result = session(&acc, &rx, &state, &repaint, &mut account);
        {
            let mut s = state.lock().unwrap();
            s.connected = false;
            s.loaded = false;
            if let Err(e) = &result {
                s.problem = Some(e.clone());
            }
        }
        repaint.request_repaint();
        if account.as_ref().map(|a| &a.uuid) != Some(&acc.uuid) {
            // cambiato account (o uscito): si ricomincia subito
            let mut s = state.lock().unwrap();
            *s = State::default();
            wait = Duration::from_secs(1);
            continue;
        }
        if result.is_ok() {
            wait = Duration::from_secs(1);
        }
        // attesa crescente, ma un cambio d'account la interrompe
        let until = Instant::now() + wait;
        while Instant::now() < until {
            match rx.recv_timeout(until - Instant::now()) {
                Ok(Command::Account(a)) => {
                    account = a;
                    break;
                }
                Ok(_) | Err(mpsc::RecvTimeoutError::Timeout) => {}
                Err(mpsc::RecvTimeoutError::Disconnected) => return,
            }
        }
        wait = (wait * 2).min(Duration::from_secs(60));
    }
}

type Socket = tungstenite::WebSocket<tungstenite::stream::MaybeTlsStream<std::net::TcpStream>>;

fn set_timeout(ws: &mut Socket) {
    use tungstenite::stream::MaybeTlsStream;
    let t = Some(Duration::from_millis(150));
    match ws.get_mut() {
        MaybeTlsStream::Plain(s) => {
            let _ = s.set_read_timeout(t);
        }
        MaybeTlsStream::Rustls(s) => {
            let _ = s.get_mut().set_read_timeout(t);
        }
        _ => {}
    }
}

/// Un collegamento, fino a quando si chiude o cambia l'account.
fn session(acc: &Account, rx: &Receiver<Command>, state: &Arc<Mutex<State>>, repaint: &eframe::egui::Context, account: &mut Option<Account>) -> Result<(), String> {
    let (mut ws, _) = tungstenite::connect(url()).map_err(|e| lf!("BuzClient Sync non raggiungibile: {e}", "BuzClient Sync unreachable: {e}"))?;
    set_timeout(&mut ws);
    let mut ready = false;
    let mut asked: Option<Instant> = None;
    loop {
        // ogni 30 secondi: quanti giocatori BuzClient sono online
        if ready && asked.is_none_or(|t| t.elapsed() >= Duration::from_secs(30)) {
            asked = Some(Instant::now());
            ws.send(tungstenite::Message::text(json!({"t": "online"}).to_string())).map_err(|e| e.to_string())?;
        }
        match ws.read() {
            Ok(tungstenite::Message::Text(text)) => {
                let m: Value = serde_json::from_str(text.as_str()).unwrap_or(Value::Null);
                match m["t"].as_str() {
                    Some("challenge") => {
                        let auth = sign(acc, m["code"].as_str().unwrap_or(""))?;
                        ws.send(tungstenite::Message::text(auth.to_string())).map_err(|e| e.to_string())?;
                    }
                    Some("ready") => {
                        ready = true;
                        let mut s = state.lock().unwrap();
                        s.connected = true;
                        s.problem = None;
                    }
                    _ => {
                        let names = {
                            let mut s = state.lock().unwrap();
                            s.apply(&m);
                            s.list().into_iter().filter(|f| f.status == Status::Incoming && !s.real_names.contains_key(&f.uuid)).map(|f| (f.uuid, f.name)).collect::<Vec<_>>()
                        };
                        check_names(names, state.clone(), repaint.clone());
                    }
                }
                repaint.request_repaint();
            }
            Ok(tungstenite::Message::Close(_)) => return Ok(()),
            Ok(_) => {}
            Err(tungstenite::Error::Io(e)) if matches!(e.kind(), ErrorKind::WouldBlock | ErrorKind::TimedOut) => {}
            Err(tungstenite::Error::ConnectionClosed | tungstenite::Error::AlreadyClosed) => return Ok(()),
            Err(e) => return Err(lf!("collegamento chiuso: {e}", "connection closed: {e}")),
        }
        // comandi dalla finestra
        loop {
            match rx.try_recv() {
                Ok(Command::Account(a)) => {
                    let same = a.as_ref().map(|x| &x.uuid) == Some(&acc.uuid);
                    *account = a;
                    if !same {
                        let _ = ws.close(None);
                        return Ok(());
                    }
                }
                Ok(Command::Send(m)) if ready => ws.send(tungstenite::Message::text(m.to_string())).map_err(|e| e.to_string())?,
                Ok(Command::Send(_)) => {}
                Ok(Command::Add(name)) => {
                    let result = lookup(&name, &acc.uuid);
                    let mut s = state.lock().unwrap();
                    match result {
                        Ok((uuid, real)) if ready => {
                            drop(s);
                            ws.send(tungstenite::Message::text(json!({"t": "friend_add", "uuid": uuid, "name": real}).to_string())).map_err(|e| e.to_string())?;
                            state.lock().unwrap().status_line = Some((lf!("Richiesta mandata a {real}.", "Request sent to {real}."), false, now()));
                        }
                        Ok(_) => s.status_line = Some((l!("Non sei collegato agli amici.", "You're not connected to friends.").into(), true, now())),
                        Err(e) => s.status_line = Some((e, true, now())),
                    }
                    repaint.request_repaint();
                }
                Err(mpsc::TryRecvError::Empty) => break,
                Err(mpsc::TryRecvError::Disconnected) => return Ok(()),
            }
        }
        let _ = ws.flush();
    }
}

/// UUID e nome esatto di un account Minecraft, chiesti a Mojang dal tuo PC (solo il nome viaggia).
fn lookup(name: &str, me: &str) -> Result<(String, String), String> {
    let not_found = || lf!("Nessun account Minecraft si chiama {name}.", "No Minecraft account is called {name}.");
    if name.is_empty() || name.len() > 16 || !name.chars().all(|c| c.is_ascii_alphanumeric() || c == '_') {
        return Err(not_found());
    }
    let agent = net::agent();
    let resp = agent.get(&format!("https://api.mojang.com/users/profiles/minecraft/{name}")).config().http_status_as_error(false).build().call();
    let mut resp = resp.map_err(|_| l!("Mojang non risponde: riprova tra poco.", "Mojang isn't responding: try again soon.").to_string())?;
    if resp.status().as_u16() != 200 {
        return Err(not_found());
    }
    let v: Value = resp.body_mut().read_to_string().ok().and_then(|t| serde_json::from_str(&t).ok()).ok_or_else(not_found)?;
    let (Some(id), Some(real)) = (v["id"].as_str(), v["name"].as_str()) else { return Err(not_found()) };
    if id.eq_ignore_ascii_case(me) {
        return Err(l!("Sei tu!", "That's you!").into());
    }
    Ok((id.to_lowercase(), real.to_string()))
}

/// Chiede a Mojang il nome vero di chi ci ha mandato una richiesta.
/// Se Mojang non conosce quell'UUID (o non risponde) resta il nome dato, segnato come non confermato.
fn check_names(people: Vec<(String, String)>, state: Arc<Mutex<State>>, repaint: eframe::egui::Context) {
    if people.is_empty() {
        return;
    }
    for (u, _) in &people {
        state.lock().unwrap().real_names.insert(u.clone(), String::new());
    }
    std::thread::spawn(move || {
        for (u, claimed) in people {
            let url = format!("https://sessionserver.mojang.com/session/minecraft/profile/{u}");
            let name = net::get_json(&net::agent(), &url).ok().and_then(|v| v["name"].as_str().map(str::to_string));
            let shown = name.unwrap_or_else(|| format!("{claimed} (?)"));
            state.lock().unwrap().real_names.insert(u, shown);
            repaint.request_repaint();
        }
    });
}

/// Messaggio "auth": chiave della chat (da Mojang, col token) e firma del codice con la sua chiave privata.
fn sign(acc: &Account, code: &str) -> Result<Value, String> {
    // solo prove, col server locale: nessuna chiave, il server di prova accetta i nomi "Test…"
    if acc.token.is_empty() && acc.name.starts_with("Test") && std::env::var_os("BUZ_SYNC_URL").is_some() {
        return Ok(json!({"t": "auth", "name": acc.name, "client": "launcher"}));
    }
    let resp = net::agent()
        .post(CERTIFICATES)
        .header("Authorization", &format!("Bearer {}", acc.token))
        .send_empty()
        .map_err(|e| format!("Mojang non dà la chiave dell'account: {e}"))?;
    let mut resp = resp;
    let text = resp.body_mut().read_to_string().map_err(|e| format!("risposta di Mojang interrotta: {e}"))?;
    let body: Value = serde_json::from_str(&text).map_err(|e| format!("risposta di Mojang non valida: {e}"))?;
    let pem = |k: &str| -> Result<Vec<u8>, String> {
        let text = body["keyPair"][k].as_str().ok_or("chiave mancante")?;
        let b64: String = text.lines().filter(|l| !l.starts_with("-----")).collect::<String>().split_whitespace().collect();
        B64.decode(b64).map_err(|e| e.to_string())
    };
    let private = pem("privateKey")?;
    let public = pem("publicKey")?;
    let key = rsa::PrivateKey::from_pkcs8_der(&private).map_err(|e| format!("chiave dell'account non valida: {e}"))?;
    let signer = rsa::pkcs1v15::SigningKey::<sha2::Sha256>::new(key);
    let sig = signer.sign(code.as_bytes()).to_bytes();
    let expires = body["expiresAt"].as_str().and_then(parse_time).ok_or("scadenza della chiave non valida")?;
    Ok(json!({
        "t": "auth",
        "name": acc.name,
        "client": "launcher",
        "uuid": acc.uuid.replace('-', ""),
        "key": B64.encode(public),
        "expires": expires,
        "keySig": body["publicKeySignatureV2"].as_str().unwrap_or_default(),
        "sig": B64.encode(sig),
    }))
}

/// "2026-12-12T15:04:05.123456Z" in millisecondi dal 1970.
pub fn parse_time(s: &str) -> Option<i64> {
    let (date, time) = s.split_once('T')?;
    let mut d = date.split('-').map(|x| x.parse::<i64>());
    let (y, mo, da) = (d.next()?.ok()?, d.next()?.ok()?, d.next()?.ok()?);
    let time = time.trim_end_matches('Z');
    let (time, offset) = match time.rfind(['+', '-']) {
        Some(i) => {
            let (t, o) = time.split_at(i);
            let sign = if o.starts_with('-') { -1 } else { 1 };
            let mut p = o[1..].split(':').map(|x| x.parse::<i64>().unwrap_or(0));
            (t, sign * (p.next().unwrap_or(0) * 3600 + p.next().unwrap_or(0) * 60))
        }
        None => (time, 0),
    };
    let mut t = time.split(':');
    let (h, mi) = (t.next()?.parse::<i64>().ok()?, t.next()?.parse::<i64>().ok()?);
    let sec: f64 = t.next()?.parse().ok()?;
    // giorni dal 1970 (algoritmo di Howard Hinnant)
    let y = if mo <= 2 { y - 1 } else { y };
    let era = y.div_euclid(400);
    let yoe = y - era * 400;
    let mp = (mo + 9) % 12;
    let doy = (153 * mp + 2) / 5 + da - 1;
    let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    let days = era * 146_097 + doe - 719_468;
    Some((days * 86_400 + h * 3600 + mi * 60 - offset) * 1000 + (sec * 1000.0) as i64)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn mojang_times_are_read() {
        assert_eq!(parse_time("1970-01-01T00:00:00Z"), Some(0));
        assert_eq!(parse_time("2026-12-12T15:04:05.5Z"), Some(1_797_087_845_500));
        assert_eq!(parse_time("2026-12-12T16:04:05.5+01:00"), Some(1_797_087_845_500));
    }

    #[test]
    fn the_list_and_messages_follow_the_server() {
        let mut s = State::default();
        s.apply(&json!({"t": "friends", "friends": [
            {"uuid": "b", "name": "Bob", "status": "friend", "online": true, "mc": "1.21.11", "where": "server", "server": "play.example.net"},
            {"uuid": "c", "name": "carl", "status": "outgoing"},
            {"uuid": "e", "name": "Eve", "status": "incoming"}]}));
        assert_eq!(s.list().iter().map(|f| f.uuid.as_str()).collect::<Vec<_>>(), ["e", "b", "c"]);
        assert!(s.get("b").unwrap().can_join());
        assert_eq!(s.get("b").unwrap().where_text(), "play.example.net · 1.21.11");
        assert_eq!(s.display_name(s.get("e").unwrap()), "…");
        s.apply(&json!({"t": "dm", "from": "b", "name": "Bob", "text": "ciao"}));
        s.apply(&json!({"t": "dm", "from": "x", "name": "X", "text": "spam"}));
        assert_eq!(s.chats["b"].len(), 1);
        assert_eq!(s.badge(), 2);
        s.apply(&json!({"t": "invite", "uuid": "b", "server": "mc.example.org"}));
        assert_eq!(s.invites["b"].server, "mc.example.org");
        assert_eq!(s.toasts.len(), 2);
    }

    #[test]
    fn messages_are_cleaned() {
        assert_eq!(clean("  ciao \u{a7}cBob\u{7} "), "ciao cBob");
        assert_eq!(clean(&"x".repeat(300)).len(), 256);
    }
}
