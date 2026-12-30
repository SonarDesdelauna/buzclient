//! Il launcher: accesso con Microsoft, Gioca, impostazioni. Il lavoro lungo sta in un thread e parla con la finestra a messaggi.

use crate::app::{self, Target};
use crate::auth::{self, Account, Accounts};
use crate::game::{self, Player};
use crate::install::{self, EDITIONS, MOD_VERSION};
use crate::friends::{self, Friends};
use crate::fx;
use crate::update::{self, Release};
use crate::{ACCENT, BG, ERROR, MUTED, OK, PANEL, net, win};
use eframe::egui::{self, Align, Align2, Color32, CornerRadius, FontId, Layout, Rect, RichText, Sense, Stroke, UiBuilder, Vec2, ViewportCommand, pos2, vec2};
use serde_json::{Value, json};
use std::path::PathBuf;
use std::sync::Arc;
use std::sync::atomic::{AtomicBool, Ordering::Relaxed};
use std::sync::mpsc::{self, Receiver, Sender};

pub const TITLE: &str = "BuzClient";
pub const SIZE: Vec2 = vec2(1180.0, 700.0);
const SIDE: f32 = 220.0;


// ------------------------------------------------------------------ impostazioni

#[derive(Debug, Clone, PartialEq)]
struct Settings {
    memory_gb: u64,
    close_on_start: bool,
    /// Chiudendo la finestra il launcher resta attivo in background (amici e online); si riapre dall'icona.
    background: bool,
    /// Versione di Minecraft scelta accanto a Gioca.
    mc: &'static str,
    /// "auto" (come Windows), "it" o "en".
    language: &'static str,
    /// Versioni di Minecraft con Simple Voice Chat attiva.
    voice: Vec<String>,
    /// Sodium, Lithium e ImmediatelyFast da Modrinth (vedi `install::sync_boost`).
    boost: bool,
}

fn max_memory_gb(total_mb: u64) -> u64 {
    // a Windows e agli altri programmi ne restano almeno due
    ((total_mb + 512) / 1024).saturating_sub(2).clamp(2, 32)
}

impl Settings {
    fn load(data: &std::path::Path, total_mb: u64) -> Self {
        let v: Value = std::fs::read(data.join("launcher.json")).ok().and_then(|b| serde_json::from_slice(&b).ok()).unwrap_or(Value::Null);
        let max = max_memory_gb(total_mb);
        Self { memory_gb: v["memory_gb"].as_u64().unwrap_or(4).clamp(2, max), close_on_start: v["close_on_start"].as_bool().unwrap_or(false),
            background: v["background"].as_bool().unwrap_or(true),
            voice: v["voice_chat"].as_array().map(|a| a.iter().filter_map(|x| x.as_str().map(str::to_string)).collect()).unwrap_or_default(),
            boost: v["boost"].as_bool().unwrap_or(true),
            mc: install::edition(v["minecraft"].as_str().unwrap_or_default()).mc,
            language: match v["language"].as_str() {
                Some("en") => "en",
                Some("auto") => "auto",
                _ => "it",
            },
        }
    }

    fn save(&self, data: &std::path::Path) -> Result<(), String> {
        net::write_atomic(&data.join("launcher.json"), json!({"memory_gb": self.memory_gb, "close_on_start": self.close_on_start, "background": self.background, "minecraft": self.mc, "language": self.language, "voice_chat": self.voice, "boost": self.boost}).to_string().as_bytes())
    }
}

/// Vero quando il launcher deve chiudersi davvero (aggiornamento), anche con l'opzione background.
static QUITTING: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);

// ------------------------------------------------------------------ lavoro in sottofondo

enum Msg {
    Update(Release),
    /// L'installer nuovo è partito: il launcher si chiude e quello lo riaprirà aggiornato.
    Restart,
    LoginPage(String),
    Login(Option<Account>),
    Renewed(Account),
    Offline(String),
    Step(f32, String),
    Started,
    /// Il gioco si è chiuso; vero se senza errori.
    Exited(bool),
    Ready,
    Failed { message: String, relogin: bool },
}

#[derive(PartialEq)]
enum Job {
    Idle,
    /// Con l'indirizzo della pagina di Microsoft, appena pronto.
    Login { url: Option<String> },
    Working { fraction: f32, message: String },
    Playing,
}

#[derive(PartialEq, Clone, Copy)]
enum Page {
    None,
    Accounts,
}

/// Sezione scelta nella barra a sinistra.
#[derive(PartialEq, Clone, Copy)]
enum Tab {
    Home,
    Versions,
    Servers,
    Friends,
    Settings,
}

/// Manda messaggi alla finestra e la sveglia.
#[derive(Clone)]
struct Post(Sender<Msg>, egui::Context);

impl Post {
    fn send(&self, m: Msg) {
        let _ = self.0.send(m);
        self.1.request_repaint();
    }

    fn fail(&self, message: String) {
        self.send(Msg::Failed { message, relogin: false });
    }
}

pub struct Launcher {
    logo: egui::TextureHandle,
    /// Uno scenario per ogni versione, nello stesso ordine di EDITIONS.
    art: Vec<egui::TextureHandle>,
    /// Sfumatura da opaco a trasparente, per scurire i riquadri arrotondati senza uscire dagli angoli.
    ramp: egui::TextureHandle,
    /// Copertine ufficiali delle versioni, scaricate da Mojang.
    covers: crate::covers::Covers,
    target: Target,
    mc_dir: PathBuf,
    total_mb: u64,
    settings: Settings,
    accounts: Accounts,
    post: Post,
    rx: Receiver<Msg>,
    cancel: Arc<AtomicBool>,
    job: Job,
    page: Page,
    tab: Tab,
    update: Option<Release>,
    /// Ultimo avviso: testo, se è un errore, se c'è un log da aprire.
    notice: Option<(String, bool, bool)>,
    friends: Friends,
    faces: crate::faces::Faces,
    /// Account (UUID e token) dato al collegamento degli amici l'ultima volta.
    friends_for: Option<(String, String)>,
    friend_sel: Option<String>,
    add_name: String,
    chat_text: String,
    /// Quando si è cambiata scheda, per far entrare la pagina nuova.
    tab_at: f32,
    /// Pannello a destra della versione cliccata nella home, e quando si è aperto.
    drawer: Option<usize>,
    drawer_at: f32,
    /// Per versione: 0 controllo in corso, 1 Simple Voice Chat c'è, 2 non c'è, 3 Modrinth non risponde.
    voice_avail: std::sync::Arc<std::sync::Mutex<std::collections::HashMap<&'static str, u8>>>,
    /// Scheda Server: elenco, ricerca e filtri.
    servers: crate::servers::Directory,
    srv_search: String,
    srv_version: Option<&'static str>,
    srv_mode: Option<String>,
    srv_scroll: f32,
}

impl Launcher {
    pub fn new(cc: &eframe::CreationContext<'_>, mc_dir: PathBuf, target: Target) -> Self {
        let ctx = &cc.egui_ctx;
        let logo = crate::style(ctx);
        let (tx, rx) = mpsc::channel();
        let post = Post(tx, ctx.clone());
        let chat_dir = target.data.clone();
        let quit_ctx = ctx.clone();
        crate::tray::start(ctx.clone(), TITLE, move || {
            // chiude del tutto; se la finestra nascosta non risponde, esce comunque dopo qualche secondo
            QUITTING.store(true, Relaxed);
            quit_ctx.send_viewport_cmd(ViewportCommand::Close);
            quit_ctx.request_repaint();
            std::thread::spawn(|| {
                std::thread::sleep(std::time::Duration::from_secs(3));
                std::process::exit(0);
            });
        });
        let updates = post.clone();
        // dallo Store gli aggiornamenti arrivano dallo Store stesso
        if !win::packaged() {
            std::thread::spawn(move || {
                // senza internet, o finché non c'è nessuna versione nuova, semplicemente non si mostra nulla
                if let Some(release) = update::check(MOD_VERSION) {
                    updates.send(Msg::Update(release));
                }
            });
        }
        let notice = update::outcome(&target.data).map(|(text, error)| (text, error, false));
        let total_mb = win::total_memory_mb();
        let art = ART.iter().enumerate().map(|(i, png)| {
            let (rgba, w, h) = crate::decode_png(png);
            ctx.load_texture(format!("art-{i}"), egui::ColorImage::from_rgba_unmultiplied([w as usize, h as usize], &rgba), egui::TextureOptions::LINEAR)
        }).collect();
        let ramp: Vec<Color32> = (0..256).map(|i| Color32::from_white_alpha(((1.0 - i as f32 / 255.0).powf(1.4) * 255.0) as u8)).collect();
        let ramp = ctx.load_texture("ramp", egui::ColorImage { size: [256, 1], source_size: vec2(256.0, 1.0), pixels: ramp }, egui::TextureOptions::LINEAR);
        let covers = crate::covers::Covers::start(ctx.clone(), target.data.join("covers"), EDITIONS.iter().map(|e| e.mc).collect());
        Self {
            logo,
            art,
            ramp,
            covers,
            mc_dir,
            total_mb,
            settings: {
                let s = Settings::load(&target.data, total_mb);
                crate::i18n::apply(s.language);
                s
            },
            accounts: Accounts::load(&target.data),
            target,
            post,
            rx,
            cancel: Arc::default(),
            job: Job::Idle,
            page: Page::None,
            tab: Tab::Home,
            update: None,
            notice,
            friends: Friends::start(ctx.clone(), chat_dir),
            faces: crate::faces::Faces::new(),
            friends_for: None,
            friend_sel: None,
            add_name: String::new(),
            chat_text: String::new(),
            tab_at: 0.0,
            drawer: None,
            drawer_at: 0.0,
            voice_avail: Default::default(),
            servers: Default::default(),
            srv_search: String::new(),
            srv_version: None,
            srv_mode: None,
            srv_scroll: 0.0,
        }
        .debug_tab()
    }

    /// Solo per le prove: `BUZ_DEBUG_TAB=friends|settings` apre quella scheda; in una cartella di prova
    /// `BUZ_DEBUG_FRIENDS_AS=TestNome` entra con un account finto (per il server Sync locale).
    fn debug_tab(mut self) -> Self {
        if let (Some(_), Ok(name)) = (&self.target.test_root, std::env::var("BUZ_DEBUG_FRIENDS_AS")) {
            let _ = self.accounts.put(Account::debug(&name), true);
        }
        if let Ok(sel) = std::env::var("BUZ_DEBUG_FRIEND_SEL") {
            self.friend_sel = Some(sel);
        }
        match std::env::var("BUZ_DEBUG_TAB").as_deref() {
            Ok("friends") => self.tab = Tab::Friends,
            Ok("settings") => self.tab = Tab::Settings,
            Ok("versions") => self.tab = Tab::Versions,
            Ok("servers") => self.tab = Tab::Servers,
            Ok("drawer") => self.drawer = Some(EDITIONS.iter().position(|e| e.mc == self.settings.mc).unwrap_or(0)),
            _ => {}
        }
        // solo per le prove: mostra la barra di download a metà (per gli screenshot)
        if std::env::var("BUZ_DEBUG_PROGRESS").is_ok() {
            self.job = Job::Working { fraction: 0.13, message: lf!("Scarico Minecraft {}: {} di {} MB", "Downloading Minecraft {}: {} of {} MB", self.settings.mc, 80, 623) };
        }
        self
    }

    fn set_tab(&mut self, tab: Tab, ctx: &egui::Context) {
        if self.tab != tab {
            self.tab = tab;
            self.tab_at = fx::time(ctx);
        }
    }

    /// Il collegamento agli amici segue l'account scelto (e il suo token rinnovato).
    fn sync_friends(&mut self) {
        let now = self.accounts.selected().map(|a| (a.uuid.clone(), a.token.clone()));
        if now != self.friends_for {
            self.friends_for = now;
            self.friends.set_account(self.accounts.selected().cloned());
        }
    }

    /// Cartella con mondi e mod della versione scelta.
    fn game_dir(&self) -> PathBuf {
        self.mc_dir.join(install::edition(self.settings.mc).dir)
    }

    fn begin(&mut self, job: Job) -> (Post, Arc<AtomicBool>) {
        self.cancel = Arc::default();
        self.job = job;
        self.notice = None;
        self.page = Page::None;
        (self.post.clone(), self.cancel.clone())
    }

    fn login(&mut self) {
        let (post, cancel) = self.begin(Job::Login { url: None });
        std::thread::spawn(move || {
            let result = auth::begin().and_then(|login| {
                post.send(Msg::LoginPage(login.url.clone()));
                app::open(&login.url);
                auth::wait_login(&login, &cancel)
            });
            if cancel.load(Relaxed) {
                return;
            }
            match result {
                Ok(account) => post.send(Msg::Login(account)),
                Err(e) => post.fail(e.message()),
            }
        });
    }

    fn working(&mut self, message: &str) -> (Post, Arc<AtomicBool>) {
        self.begin(Job::Working { fraction: 0.0, message: message.into() })
    }

    fn play(&mut self) {
        self.play_into(None);
    }

    /// Gioca ed entra subito nel server di un amico (con la sua versione di Minecraft, se c'è).
    fn join(&mut self, server: String, mc: Option<String>) {
        if let Some(e) = mc.and_then(|m| EDITIONS.iter().find(|e| e.mc == m)) {
            self.settings.mc = e.mc;
            let r = self.settings.save(&self.target.data);
            self.saved(r);
        }
        self.tab = Tab::Home;
        self.play_into(Some(server));
    }

    fn play_into(&mut self, server: Option<String>) {
        let Some(account) = self.accounts.selected().cloned() else { return self.login() };
        let (post, cancel) = self.working(l!("Controllo l'account…", "Checking your account…"));
        let edition = install::edition(self.settings.mc);
        let (data, game_dir, memory) = (self.target.data.clone(), self.mc_dir.join(edition.dir), self.settings.memory_gb * 1024);
        let all_dirs: Vec<_> = install::EDITIONS.iter().map(|e| self.mc_dir.join(e.dir)).collect();
        let voice = self.settings.voice.iter().any(|v| v == edition.mc);
        let boost = self.settings.boost;
        std::thread::spawn(move || {
            let (account, offline) = match auth::fresh(&account) {
                Ok(a) => a,
                Err(auth::Error::Relogin(message)) => return post.send(Msg::Failed { message, relogin: true }),
                Err(e) => return post.fail(e.message()),
            };
            if offline {
                post.send(Msg::Offline(account.name.clone()));
            } else {
                post.send(Msg::Renewed(account.clone()));
            }
            let report = |f: f32, m: &str| post.send(Msg::Step(f, m.into()));
            let started = game::prepare(&data.join("game"), edition.mc, edition.loader_meta, false, &cancel, &report).and_then(|ready| {
                install::prepare_game_dir(&game_dir, edition, false, &|_, m| report(1.0, m))?;
                install::sync_voice_chat(&game_dir, edition, voice, &|_, m| report(1.0, m))?;
                install::sync_boost(&game_dir, edition, boost, &|_, m| report(1.0, m));
                // server e impostazioni comuni dalla versione usata per ultima
                crate::shared::sync(&game_dir, &all_dirs, edition.mc == "1.8.9");
                if cancel.load(Relaxed) {
                    return Err(net::CANCELLED.into());
                }
                report(1.0, l!("Avvio Minecraft…", "Starting Minecraft…"));
                let player = Player { name: account.name, uuid: account.uuid, token: account.token, server };
                ready.launch(&player, &game_dir, memory, &data.join("game.log"))
            });
            match started {
                Ok(mut child) => {
                    post.send(Msg::Started);
                    let ok = child.wait().is_ok_and(|s| s.success());
                    post.send(Msg::Exited(ok));
                }
                Err(e) if offline && e != net::CANCELLED => {
                    post.fail(l!("Senza internet si gioca solo se il gioco è già stato scaricato: collegati e premi Gioca una volta.", "Without internet you can only play if the game is already downloaded: connect and press Play once.").into())
                }
                Err(e) => post.fail(e),
            }
        });
    }

    /// Scarica la versione nuova e la fa installare; il launcher si chiude e si riapre aggiornato.
    fn update_now(&mut self) {
        let Some(release) = self.update.clone() else { return };
        let (post, _) = self.working(&lf!("Scarico BuzClient {}…", "Downloading BuzClient {}…", release.version));
        let (data, mc_dir, target) = (self.target.data.clone(), self.mc_dir.clone(), self.target.test_root.clone());
        std::thread::spawn(move || {
            let report = |f: f32, m: &str| post.send(Msg::Step(f, m.into()));
            let target = target.map_or_else(Target::user, |r| Target::test(&r));
            let done = update::download(&release, &data, &report).and_then(|exe| {
                report(1.0, l!("Installo l'aggiornamento…", "Installing the update…"));
                update::start(&exe, &mc_dir, &target)
            });
            match done {
                Ok(()) => post.send(Msg::Restart),
                Err(e) => post.fail(e),
            }
        });
    }

    fn repair(&mut self) {
        let (post, cancel) = self.working(l!("Controllo i file del gioco…", "Checking the game files…"));
        let edition = install::edition(self.settings.mc);
        let (data, game_dir) = (self.target.data.join("game"), self.mc_dir.join(edition.dir));
        std::thread::spawn(move || {
            let report = |f: f32, m: &str| post.send(Msg::Step(f, m.into()));
            let done = game::prepare(&data, edition.mc, edition.loader_meta, true, &cancel, &report).and_then(|_| install::prepare_game_dir(&game_dir, edition, true, &|_, m| report(1.0, m)));
            match done {
                Ok(()) => post.send(Msg::Ready),
                Err(e) => post.fail(e),
            }
        });
    }

    fn saved(&mut self, r: Result<(), String>) {
        if let Err(e) = r {
            self.notice = Some((e, true, false));
        }
    }

    fn poll(&mut self, ctx: &egui::Context) {
        while let Ok(m) = self.rx.try_recv() {
            match m {
                Msg::Update(release) => {
                    self.update = Some(release);
                    // solo prove: aggiorna subito, senza clic
                    if std::env::var_os("BUZ_DEBUG_UPDATE_NOW").is_some() && self.job == Job::Idle {
                        self.update_now();
                    }
                }
                Msg::Restart => {
                    QUITTING.store(true, Relaxed);
                    ctx.send_viewport_cmd(ViewportCommand::Close);
                }
                Msg::LoginPage(url) => {
                    if let Job::Login { url: page } = &mut self.job {
                        *page = Some(url);
                    }
                }
                Msg::Login(account) => {
                    self.job = Job::Idle;
                    if let Some(a) = account {
                        self.notice = Some((lf!("Ciao {}! Sei pronto per giocare.", "Hi {}! You're ready to play.", a.name), false, false));
                        let r = self.accounts.put(a, true);
                        self.saved(r);
                        ctx.send_viewport_cmd(ViewportCommand::Focus);
                    }
                }
                Msg::Renewed(a) => {
                    let r = self.accounts.put(a, false);
                    self.saved(r);
                }
                Msg::Offline(name) => {
                    self.notice = Some((lf!("Sei senza internet: giochi offline come {name}, nei tuoi mondi. Per i server servirà riavviare il gioco con internet.", "You're offline: playing as {name} in your own worlds. For servers, restart the game with internet."), false, false));
                }
                Msg::Step(f, m) => {
                    // un messaggio in ritardo non deve far ripartire la barra dopo un annullamento
                    if let Job::Working { fraction, message } = &mut self.job {
                        (*fraction, *message) = (f, m);
                    }
                }
                Msg::Started => {
                    self.job = Job::Playing;
                    ctx.send_viewport_cmd(if self.settings.close_on_start { ViewportCommand::Close } else { ViewportCommand::Minimized(true) });
                }
                Msg::Exited(ok) => {
                    self.job = Job::Idle;
                    if !ok {
                        self.notice = Some((l!("Minecraft si è chiuso per un errore.", "Minecraft closed because of an error.").into(), true, true));
                    }
                    ctx.send_viewport_cmd(ViewportCommand::Minimized(false));
                }
                Msg::Ready => {
                    self.job = Job::Idle;
                    self.notice = Some((l!("Tutti i file del gioco sono a posto.", "All game files are fine.").into(), false, false));
                }
                Msg::Failed { message, relogin } => {
                    self.job = Job::Idle;
                    let cancelled = message == net::CANCELLED;
                    if relogin {
                        self.login();
                    }
                    self.notice = (!cancelled).then_some((message, true, false));
                }
            }
        }
    }

    // ------------------------------------------------------------------ barra laterale

    fn side(&mut self, ui: &mut egui::Ui) {
        let r = ui.max_rect();
        let ctx = ui.ctx().clone();
        let p = ui.painter().clone();
        p.rect_filled(r, 0.0, Color32::from_rgb(16, 16, 18));
        p.line_segment([r.right_top(), r.right_bottom()], Stroke::new(1.0, Color32::from_white_alpha(10)));
        let x = r.left() + 14.0;
        let w = r.width() - 28.0;
        egui::Image::new(&self.logo).paint_at(ui, Rect::from_min_size(pos2(x + 4.0, r.top() + 20.0), Vec2::splat(24.0)));
        p.text(pos2(x + 38.0, r.top() + 32.0), Align2::LEFT_CENTER, "BuzClient", FontId::proportional(17.0), Color32::WHITE);

        let badge = self.friends.state.lock().unwrap().badge();
        let mut y = r.top() + 72.0;
        let section = |y: &mut f32, text: &str| {
            p.text(pos2(x + 8.0, *y), Align2::LEFT_CENTER, text, FontId::proportional(11.0), MUTED.gamma_multiply(0.8));
            *y += 18.0;
        };
        section(&mut y, l!("GIOCA", "PLAY"));
        for (tab, icon, label) in [(Tab::Home, Icon::Home, "Home"), (Tab::Versions, Icon::Layers, l!("Versioni", "Versions")), (Tab::Servers, Icon::Globe, "Server")] {
            if self.side_row(ui, Rect::from_min_size(pos2(x, y), vec2(w, 34.0)), icon, label, self.tab == tab, 0) {
                self.set_tab(tab, &ctx);
            }
            y += 38.0;
        }
        y += 14.0;
        section(&mut y, "SOCIAL");
        if self.side_row(ui, Rect::from_min_size(pos2(x, y), vec2(w, 34.0)), Icon::People, l!("Amici", "Friends"), self.tab == Tab::Friends, badge) {
            self.set_tab(Tab::Friends, &ctx);
        }

        // in fondo: aggiornamento, account, impostazioni, cartella
        let mut y = r.bottom() - 16.0 - 34.0;
        if self.side_row(ui, Rect::from_min_size(pos2(x, y), vec2(w, 34.0)), Icon::Folder, l!("Cartella del gioco", "Game folder"), false, 0) {
            let dir = self.game_dir();
            let _ = std::fs::create_dir_all(&dir);
            app::open(&dir);
        }
        y -= 38.0;
        if self.side_row(ui, Rect::from_min_size(pos2(x, y), vec2(w, 34.0)), Icon::Gear, l!("Impostazioni", "Settings"), self.tab == Tab::Settings, 0) {
            self.set_tab(Tab::Settings, &ctx);
        }
        y -= 56.0;
        self.account_row(ui, Rect::from_min_size(pos2(x, y), vec2(w, 48.0)));
        p.line_segment([pos2(x, y - 8.0), pos2(x + w, y - 8.0)], Stroke::new(1.0, Color32::from_white_alpha(12)));
        if let Some(release) = &self.update {
            let idle = self.job == Job::Idle;
            let text = lf!("Aggiorna a {}", "Update to {}", release.version);
            let rect = Rect::from_min_size(pos2(x, y - 50.0), vec2(w, 32.0));
            let r = fx::button(ui, rect, ui.scope_id().with("update"), &text, 13.0, fx::Kind::Good, idle).on_disabled_hover_text(l!("Prima chiudi il gioco.", "Close the game first."));
            if r.clicked() {
                self.update_now();
            }
        } else {
            p.text(pos2(x + 8.0, y - 20.0), Align2::LEFT_CENTER, format!("BuzClient {MOD_VERSION}"), FontId::proportional(11.0), MUTED.gamma_multiply(0.7));
        }
    }

    /// Voce della barra laterale; vero se cliccata.
    fn side_row(&self, ui: &mut egui::Ui, rect: Rect, icon: Icon, label: &str, active: bool, badge: usize) -> bool {
        let ctx = ui.ctx().clone();
        let resp = ui.interact(rect, ui.scope_id().with(("side", label)), Sense::click());
        let hover = ctx.animate_bool_with_time(ui.scope_id().with(("side-h", label)), resp.hovered(), 0.15);
        let on = ctx.animate_bool_with_time(ui.scope_id().with(("side-a", label)), active, 0.2);
        let p = ui.painter();
        p.rect_filled(rect, 9.0, Color32::from_white_alpha((7.0 * hover + 16.0 * on) as u8));
        let color = fx::lerp(MUTED, Color32::WHITE, hover.max(on));
        paint_icon(p, icon, Rect::from_center_size(pos2(rect.left() + 20.0, rect.center().y), Vec2::splat(15.0)), color);
        p.text(pos2(rect.left() + 38.0 + 2.0 * hover, rect.center().y), Align2::LEFT_CENTER, label, FontId::proportional(14.0), color);
        if badge > 0 {
            let c = pos2(rect.right() - 16.0, rect.center().y);
            p.circle_filled(c, 9.0, ERROR);
            p.text(c, Align2::CENTER_CENTER, badge.min(99).to_string(), FontId::proportional(10.0), Color32::WHITE);
        }
        resp.clicked()
    }

    /// Faccia, nome e tipo di account; apre l'elenco degli account o l'accesso.
    fn account_row(&mut self, ui: &mut egui::Ui, rect: Rect) {
        let busy = self.job != Job::Idle;
        let name = self.accounts.selected().map(|a| a.name.clone());
        let uuid = self.accounts.selected().map(|a| a.uuid.clone()).unwrap_or_default();
        let r = ui.interact(rect, ui.scope_id().with("account"), if busy { Sense::hover() } else { Sense::click() });
        let hover = ui.ctx().animate_bool_with_time(ui.scope_id().with("account-h"), r.hovered(), 0.15);
        let p = ui.painter().clone();
        p.rect_filled(rect, 10.0, Color32::from_white_alpha((8.0 * hover) as u8));
        let avatar = Rect::from_center_size(pos2(rect.left() + 22.0, rect.center().y), Vec2::splat(30.0));
        if name.is_none() || !self.faces.paint(ui.ctx(), &p, &uuid, avatar, 7.0, Color32::WHITE) {
            p.rect_filled(avatar, 7.0, Color32::from_gray(60));
            let initial = name.as_deref().and_then(|n| n.chars().next()).map_or("?".to_string(), |c| c.to_uppercase().to_string());
            p.text(avatar.center(), Align2::CENTER_CENTER, initial, FontId::proportional(14.0), Color32::WHITE);
        }
        let tx = avatar.right() + 10.0;
        p.text(pos2(tx, rect.center().y - 8.0), Align2::LEFT_CENTER, name.as_deref().unwrap_or(l!("Accedi", "Sign in")), FontId::proportional(14.0), Color32::WHITE);
        p.text(pos2(tx, rect.center().y + 9.0), Align2::LEFT_CENTER, if name.is_some() { l!("Account Microsoft", "Microsoft account") } else { l!("Serve Minecraft: Java", "Needs Minecraft: Java") }, FontId::proportional(11.0), MUTED);
        if r.clicked() {
            if name.is_some() { self.page = Page::Accounts } else { self.login() }
        }
    }

    // ------------------------------------------------------------------ home

    fn home(&mut self, ui: &mut egui::Ui) {
        let r = ui.max_rect().shrink2(vec2(26.0, 24.0));
        let ctx = ui.ctx().clone();
        let edition = EDITIONS.iter().position(|e| e.mc == self.settings.mc).unwrap_or(0);
        let hero = Rect::from_min_size(r.min + vec2(0.0, 40.0), vec2(r.width(), (r.height() * 0.58).max(250.0)));
        let p = ui.painter().clone();
        p.add(egui::epaint::Shadow { offset: [0, 10], blur: 28, spread: 0, color: Color32::from_black_alpha(110) }.as_shape(hero, CornerRadius::same(20)));
        // lo scenario si muove piano, come una camera che scivola
        let t = fx::time(&ctx);
        let tex = &self.cover(&ctx, edition);
        let uv = cover_uv(tex.size_vec2(), hero.size(), 0.06, (t * 0.05).sin() * 0.5 + 0.5);
        p.add(egui::epaint::RectShape::filled(hero, CornerRadius::same(20), Color32::WHITE).with_texture(tex.id(), uv));
        // il riquadro è più largo dell'immagine: sopra lo sfondo tagliato si mette l'immagine intera, a tutta
        // altezza e allineata a destra, che sfuma verso sinistra (così titolo e logo della copertina non si tagliano)
        let ts = tex.size_vec2();
        let fit_w = hero.height() * ts.x / ts.y;
        if fit_w < hero.width() - 20.0 {
            let full = Rect::from_min_max(pos2(hero.right() - fit_w, hero.top()), hero.max);
            let fade = (fit_w * 0.3).min(160.0);
            // a sinistra una striscia che sfuma, poi l'immagine intera con gli angoli tondi del riquadro
            let split = full.left() + fade;
            let u = fade / fit_w;
            let mut mesh = egui::Mesh::with_texture(tex.id());
            for (x, uu, a) in [(full.left(), 0.0, 0u8), (split, u, 255u8)] {
                let c = Color32::from_white_alpha(a);
                mesh.vertices.push(egui::epaint::Vertex { pos: pos2(x, full.top()), uv: pos2(uu, 0.0), color: c });
                mesh.vertices.push(egui::epaint::Vertex { pos: pos2(x, full.bottom()), uv: pos2(uu, 1.0), color: c });
            }
            mesh.indices.extend_from_slice(&[0, 1, 2, 1, 3, 2]);
            p.add(mesh);
            let rest = Rect::from_min_max(pos2(split, full.top()), full.max);
            let round = CornerRadius { nw: 0, sw: 0, ne: 20, se: 20 };
            p.add(egui::epaint::RectShape::filled(rest, round, Color32::WHITE).with_texture(tex.id(), Rect::from_min_max(pos2(u, 0.0), pos2(1.0, 1.0))));
        }
        let left = Rect::from_min_max(hero.min, pos2(hero.left() + hero.width() * 0.6, hero.bottom()));
        self.shade(&p, hero, 20, 175, left.width() / hero.width());
        p.rect_stroke(hero, 20.0, Stroke::new(1.0, Color32::from_white_alpha(16)), egui::StrokeKind::Inside);

        let k = fx::appear(&ctx, ui.scope_id().with(("hero", edition)), 0.0);
        let tx = hero.left() + 30.0;
        let base = hero.bottom() - 34.0;
        p.text(pos2(tx, base - 160.0 + 8.0 * (1.0 - k)), Align2::LEFT_BOTTOM, "Minecraft", FontId::proportional(15.0), Color32::WHITE.gamma_multiply(0.85 * k));
        p.text(pos2(tx - 3.0, base - 92.0 + 10.0 * (1.0 - k)), Align2::LEFT_BOTTOM, self.settings.mc, FontId::proportional(64.0), Color32::WHITE.gamma_multiply(k));
        let who = self.accounts.selected().map_or(String::new(), |a| format!(" · {}", a.name));
        p.text(pos2(tx, base - 68.0), Align2::LEFT_BOTTOM, format!("{}{who}", edition_info(edition).0), FontId::proportional(13.0), Color32::WHITE.gamma_multiply(0.8 * k));
        self.play_button(ui, Rect::from_min_size(pos2(tx, base - 40.0), vec2(118.0, 40.0)));
        let link = Rect::from_min_size(pos2(tx + 132.0, base - 40.0), vec2(150.0, 40.0));
        let lr = ui.interact(link, ui.scope_id().with("choose"), Sense::click());
        let lh = ctx.animate_bool_with_time(ui.scope_id().with("choose-h"), lr.hovered(), 0.15);
        p.text(pos2(link.left() + 2.0 * lh, link.center().y), Align2::LEFT_CENTER, l!("Cambia versione  ›", "Choose version  ›"), FontId::proportional(14.0), fx::lerp(Color32::from_gray(215), Color32::WHITE, lh));
        if lr.clicked() {
            self.set_tab(Tab::Versions, &ctx);
        }

        // il giocatore in piedi sul bordo destro, un po' fuori dal riquadro
        if let Some(a) = self.accounts.selected().cloned()
            && let Some(skin) = self.faces.skin(&ctx, &a.uuid)
        {
            let h = (hero.height() + 10.0).min(hero.bottom() - ui.max_rect().top() - 30.0);
            let fig = Rect::from_min_size(pos2(hero.right() - h * 0.62 - 30.0, hero.bottom() - h - 4.0), vec2(h * 0.62, h));
            crate::skin3d::paint(ui, fig, &skin);
        }

        p.text(r.left_top(), Align2::LEFT_TOP, match self.accounts.selected() {
            Some(a) => lf!("Bentornato, {}", "Welcome back, {}", a.name),
            None => l!("Benvenuto in BuzClient", "Welcome to BuzClient").into(),
        }, FontId::proportional(20.0), Color32::WHITE);
        self.online_pill(ui, r.right_top());

        // versioni pronte, una scheda ciascuna
        let row_top = hero.bottom() + 22.0;
        p.text(pos2(r.left(), row_top), Align2::LEFT_TOP, l!("Versioni", "Versions"), FontId::proportional(13.0), MUTED);
        let gap = 12.0;
        let cw = (r.width() - gap * (EDITIONS.len() - 1) as f32) / EDITIONS.len() as f32;
        let cards = Rect::from_min_size(pos2(r.left(), row_top + 22.0), vec2(r.width(), 64.0));
        for i in 0..EDITIONS.len() {
            let card = Rect::from_min_size(cards.min + vec2((cw + gap) * i as f32, 0.0), vec2(cw, cards.height()));
            if self.edition_card(ui, card, i, true) {
                self.choose(i);
                self.drawer = Some(i);
                self.drawer_at = fx::time(&ctx);
            }
        }
        let status = Rect::from_min_max(pos2(r.left(), cards.bottom() + 14.0), r.right_bottom());
        ui.scope_builder(UiBuilder::new().max_rect(status), |ui| self.status(ui));
        if let Some(i) = self.drawer {
            self.version_drawer(ui, i);
        }
    }

    /// Il pannello che entra da destra quando clicchi una versione nella home (come nei launcher PvP): copertina,
    /// mod aggiuntive da attivare e Gioca.
    fn version_drawer(&mut self, ui: &mut egui::Ui, i: usize) {
        let ctx = ui.ctx().clone();
        let full = ui.max_rect();
        let k = fx::ease_out((fx::time(&ctx) - self.drawer_at) / 0.3);
        if k < 1.0 {
            ctx.request_repaint();
        }
        let w = 330.0;
        let panel = Rect::from_min_size(pos2(full.right() - w * k, full.top()), vec2(w, full.height()));
        // fuori dal pannello: più scuro, e un clic lo chiude
        let shade = Rect::from_min_max(full.min, pos2(panel.left(), full.bottom()));
        let outside = ui.interact(shade, ui.scope_id().with("drawer-out"), Sense::click());
        let p = ui.painter().clone();
        p.rect_filled(shade, 0.0, Color32::from_black_alpha((150.0 * k) as u8));
        if outside.clicked() {
            self.drawer = None;
        }
        // il pannello blocca i clic sotto di lui
        let _ = ui.interact(panel, ui.scope_id().with("drawer-in"), Sense::click());
        p.rect_filled(panel, 0.0, Color32::from_rgb(20, 20, 22));
        p.line_segment([panel.left_top(), panel.left_bottom()], Stroke::new(1.0, Color32::from_white_alpha(20)));
        let inner = panel.shrink(22.0);

        let close = Rect::from_center_size(pos2(inner.right() - 10.0, inner.top() + 10.0), vec2(26.0, 26.0));
        let cr = ui.interact(close, ui.scope_id().with("drawer-x"), Sense::click());
        if cr.hovered() {
            p.circle_filled(close.center(), 13.0, Color32::from_white_alpha(18));
        }
        let c = close.center();
        for d in [vec2(5.0, 5.0), vec2(5.0, -5.0)] {
            p.line_segment([c - d, c + d], Stroke::new(1.6, Color32::from_gray(220)));
        }
        if cr.clicked() {
            self.drawer = None;
        }

        let mut y = inner.top() + 40.0;
        let img = Rect::from_min_size(pos2(inner.left(), y), vec2(inner.width(), inner.width() * 0.56));
        let tex = &self.cover(&ctx, i);
        p.add(egui::epaint::RectShape::filled(img, CornerRadius::same(12), Color32::WHITE).with_texture(tex.id(), cover_uv(tex.size_vec2(), img.size(), 0.0, 0.5)));
        y = img.bottom() + 16.0;
        let (title, tag, _) = edition_info(i);
        p.text(pos2(inner.left(), y), Align2::LEFT_TOP, format!("Minecraft {}", EDITIONS[i].mc), FontId::proportional(22.0), Color32::WHITE);
        y += 30.0;
        p.text(pos2(inner.left(), y), Align2::LEFT_TOP, format!("{tag} · {title}"), FontId::proportional(13.0), MUTED);
        y += 36.0;
        p.text(pos2(inner.left(), y), Align2::LEFT_TOP, l!("Mod aggiuntive", "Extra mods"), FontId::proportional(13.0), MUTED);
        y += 22.0;
        self.voice_row(ui, Rect::from_min_size(pos2(inner.left(), y), vec2(inner.width(), 58.0)), i);

        let play = Rect::from_min_max(pos2(inner.left(), inner.bottom() - 44.0), inner.max);
        self.play_button(ui, play);
    }

    /// Riga "Simple Voice Chat" con l'interruttore: si scarica da Modrinth al prossimo avvio di quella versione.
    fn voice_row(&mut self, ui: &mut egui::Ui, rect: Rect, i: usize) {
        let ctx = ui.ctx().clone();
        let edition = &EDITIONS[i];
        let state = {
            let mut map = self.voice_avail.lock().unwrap();
            match map.get(edition.mc) {
                Some(s) => *s,
                None => {
                    map.insert(edition.mc, 0);
                    let (shared, repaint) = (self.voice_avail.clone(), ctx.clone());
                    std::thread::spawn(move || {
                        let s = match install::voice_chat_available(edition) {
                            Ok(true) => 1,
                            Ok(false) => 2,
                            Err(_) => 3,
                        };
                        shared.lock().unwrap().insert(edition.mc, s);
                        repaint.request_repaint();
                    });
                    0
                }
            }
        };
        let on = self.settings.voice.iter().any(|v| v == edition.mc);
        let usable = state == 1 || (state == 3 && on);
        let resp = ui.interact(rect, ui.scope_id().with(("voice", i)), if usable { Sense::click() } else { Sense::hover() });
        let hover = ctx.animate_bool_with_time(ui.scope_id().with(("voice-h", i)), resp.hovered() && usable, 0.15);
        let p = ui.painter().clone();
        p.rect_filled(rect, 12.0, Color32::from_white_alpha((12.0 + 10.0 * hover) as u8));
        p.rect_stroke(rect, 12.0, Stroke::new(1.0, Color32::from_white_alpha(22)), egui::StrokeKind::Inside);
        // sotto il nome solo i problemi; acceso o spento lo dice già l'interruttore
        let sub = match state {
            0 => Some(l!("Controllo su Modrinth…", "Checking Modrinth…")),
            2 => Some(l!("Non disponibile per questa versione", "Not available for this version")),
            3 if !on => Some(l!("Modrinth non risponde", "Modrinth isn't responding")),
            _ => None,
        };
        let name_color = if state == 2 { MUTED } else { Color32::WHITE };
        match sub {
            Some(sub) => {
                p.text(rect.left_top() + vec2(14.0, 12.0), Align2::LEFT_TOP, "Simple Voice Chat", FontId::proportional(14.0), name_color);
                p.text(rect.left_top() + vec2(14.0, 33.0), Align2::LEFT_TOP, sub, FontId::proportional(12.0), MUTED);
            }
            None => {
                p.text(pos2(rect.left() + 14.0, rect.center().y), Align2::LEFT_CENTER, "Simple Voice Chat", FontId::proportional(14.0), name_color);
            }
        }
        // interruttore
        let t = ctx.animate_bool_with_time(ui.scope_id().with(("voice-on", i)), on && state != 2, 0.15);
        let sw = Rect::from_center_size(pos2(rect.right() - 32.0, rect.center().y), vec2(36.0, 20.0));
        let off = Color32::from_white_alpha(if usable { 50 } else { 20 });
        p.rect_filled(sw, 10.0, fx::lerp(off, Color32::from_rgb(74, 222, 128), t));
        p.circle_filled(pos2(sw.left() + 10.0 + 16.0 * t, sw.center().y), 7.0, if usable { Color32::WHITE } else { Color32::from_gray(120) });
        if resp.clicked() && self.job == Job::Idle {
            if on {
                self.settings.voice.retain(|v| v != edition.mc);
            } else {
                self.settings.voice.push(edition.mc.to_string());
            }
            let saved = self.settings.save(&self.target.data);
            self.saved(saved);
        }
    }

    /// Pillola cliccabile per i filtri; vero se cliccata.
    fn filter_chip(ui: &mut egui::Ui, pos: egui::Pos2, text: &str, on: bool) -> (bool, f32) {
        let p = ui.painter().clone();
        let ink = if on { Color32::from_rgb(12, 12, 13) } else { Color32::from_gray(225) };
        let galley = p.layout_no_wrap(text.to_string(), FontId::proportional(12.5), ink);
        let rect = Rect::from_min_size(pos, vec2(galley.size().x + 24.0, 28.0));
        let resp = ui.interact(rect, ui.scope_id().with(("chip", text)), Sense::click());
        let fill = if on { Color32::from_gray(236) } else if resp.hovered() { Color32::from_white_alpha(26) } else { Color32::from_white_alpha(12) };
        p.rect_filled(rect, 14.0, fill);
        if !on {
            p.rect_stroke(rect, 14.0, Stroke::new(1.0, Color32::from_white_alpha(26)), egui::StrokeKind::Inside);
        }
        p.galley(pos2(rect.left() + 12.0, rect.center().y - galley.size().y / 2.0), galley, ink);
        (resp.clicked(), rect.width())
    }

    /// Scheda Server: i server che si sono candidati sul sito e sono stati approvati, con ricerca e filtri.
    fn servers_page(&mut self, ui: &mut egui::Ui) {
        use crate::servers::{List, matches, mode_name};
        let ctx = ui.ctx().clone();
        let r = ui.max_rect().shrink2(vec2(26.0, 24.0));
        let p = ui.painter().clone();
        p.text(r.left_top(), Align2::LEFT_TOP, "Server", FontId::proportional(20.0), Color32::WHITE);
        // link al sito per candidarsi
        let link_text = l!("Hai un server? Candidalo  ›", "Own a server? Add it  ›");
        let lg = p.layout_no_wrap(link_text.into(), FontId::proportional(13.0), MUTED);
        let link = Rect::from_min_size(pos2(r.right() - lg.size().x, r.top() + 4.0), lg.size());
        let lr = ui.interact(link, ui.scope_id().with("candidate"), Sense::click());
        p.galley(link.min, lg, if lr.hovered() { Color32::WHITE } else { MUTED });
        if lr.clicked() {
            app::open(crate::servers::CANDIDATE_PAGE);
        }

        // ricerca
        let search = Rect::from_min_size(pos2(r.left(), r.top() + 40.0), vec2(260.0, 32.0));
        ui.scope_builder(UiBuilder::new().max_rect(search), |ui| {
            ui.add(egui::TextEdit::singleline(&mut self.srv_search).hint_text(l!("Cerca un server o una modalità…", "Search a server or a mode…")).desired_width(260.0).char_limit(40).margin(vec2(10.0, 8.0)));
        });
        // versione
        let mut x = search.right() + 14.0;
        let y = search.top() + 2.0;
        let versions: [(Option<&'static str>, &str); 4] = [(None, l!("Tutte", "All")), (Some(EDITIONS[0].mc), EDITIONS[0].mc), (Some(EDITIONS[1].mc), EDITIONS[1].mc), (Some(EDITIONS[2].mc), EDITIONS[2].mc)];
        for (v, label) in versions {
            let (clicked, w) = Self::filter_chip(ui, pos2(x, y), label, self.srv_version == v);
            if clicked {
                self.srv_version = v;
                self.srv_scroll = 0.0;
            }
            x += w + 6.0;
        }

        let guard = self.servers.list(&ctx);
        let list = match &guard.0 {
            List::Loading => {
                drop(guard);
                p.text(pos2(r.left(), r.top() + 130.0), Align2::LEFT_TOP, l!("Carico i server…", "Loading servers…"), FontId::proportional(14.0), MUTED);
                return;
            }
            List::Failed(e) => {
                let e = e.clone();
                drop(guard);
                p.text(pos2(r.left(), r.top() + 130.0), Align2::LEFT_TOP, l!("Non riesco a caricare i server.", "Can't load the servers."), FontId::proportional(14.0), Color32::WHITE);
                p.text(pos2(r.left(), r.top() + 152.0), Align2::LEFT_TOP, e, FontId::proportional(12.0), MUTED);
                if fx::button(ui, Rect::from_min_size(pos2(r.left(), r.top() + 180.0), vec2(120.0, 32.0)), ui.scope_id().with("srv-retry"), l!("Riprova", "Retry"), 13.0, fx::Kind::Ghost, true).clicked() {
                    self.servers.refresh();
                }
                return;
            }
            List::Ready(l) => l.clone(),
        };
        drop(guard);

        // modalità presenti nell'elenco
        let mut modes: Vec<String> = Vec::new();
        for e in &list {
            for m in &e.modes {
                if !modes.contains(m) {
                    modes.push(m.clone());
                }
            }
        }
        modes.sort_by_key(|m| mode_name(m).to_string());
        let mut x = r.left();
        let mut y = search.bottom() + 12.0;
        let all = l!("Tutte le modalità", "All modes");
        let mut chips: Vec<(Option<String>, String)> = vec![(None, all.to_string())];
        chips.extend(modes.iter().map(|m| (Some(m.clone()), mode_name(m).to_string())));
        for (m, label) in chips {
            let w = Self::chip_w(ui, &label);
            if x + w > r.right() {
                x = r.left();
                y += 34.0;
            }
            let (clicked, w) = Self::filter_chip(ui, pos2(x, y), &label, self.srv_mode == m);
            if clicked {
                self.srv_mode = m;
                self.srv_scroll = 0.0;
            }
            x += w + 6.0;
        }

        let shown: Vec<_> = list.iter().filter(|e| matches(e, &self.srv_search, self.srv_version, self.srv_mode.as_deref())).cloned().collect();
        let area = Rect::from_min_max(pos2(r.left(), y + 44.0), r.max);
        if shown.is_empty() {
            let text = if list.is_empty() { l!("Ancora nessun server. Il primo può essere il tuo!", "No servers yet. Yours could be the first!") } else { l!("Nessun server con questi filtri.", "No servers match these filters.") };
            p.text(area.left_top(), Align2::LEFT_TOP, text, FontId::proportional(14.0), MUTED);
            return;
        }
        // schede, due per riga, che scorrono con la rotella
        let gap = 14.0;
        let cw = (area.width() - gap) / 2.0;
        let ch = 132.0;
        let rows = shown.len().div_ceil(2) as f32;
        let max = (rows * (ch + gap) - gap - area.height()).max(0.0);
        if ui.rect_contains_pointer(area) {
            self.srv_scroll -= ctx.input(|i| i.smooth_scroll_delta.y);
        }
        self.srv_scroll = self.srv_scroll.clamp(0.0, max);
        let clip = ui.painter().with_clip_rect(area);
        for (n, e) in shown.iter().enumerate() {
            let card = Rect::from_min_size(area.min + vec2((cw + gap) * (n % 2) as f32, (ch + gap) * (n / 2) as f32 - self.srv_scroll), vec2(cw, ch));
            if !card.intersects(area) {
                continue;
            }
            if self.server_card(ui, &clip, card, area, e) {
                self.join_listed(e);
            }
        }
    }

    fn chip_w(ui: &egui::Ui, text: &str) -> f32 {
        ui.painter().layout_no_wrap(text.to_string(), FontId::proportional(12.5), Color32::WHITE).size().x + 24.0
    }

    /// Una scheda dell'elenco server; vero se cliccata.
    fn server_card(&mut self, ui: &mut egui::Ui, p: &egui::Painter, card: Rect, area: Rect, e: &crate::servers::Entry) -> bool {
        let ctx = ui.ctx().clone();
        let resp = ui.interact(card.intersect(area), ui.scope_id().with(("srv", &e.id)), Sense::click());
        let hover = ctx.animate_bool_with_time(ui.scope_id().with(("srv-h", &e.id)), resp.hovered(), 0.15);
        let banner = if e.banner { self.servers.image(&ctx, &e.id, "banner") } else { None };
        match &banner {
            Some(tex) => {
                p.add(egui::epaint::RectShape::filled(card, CornerRadius::same(14), fx::lerp(Color32::from_gray(150), Color32::WHITE, hover)).with_texture(tex.id(), cover_uv(tex.size_vec2(), card.size(), 0.0, 0.5)));
                self.shade(p, card, 14, 200, 0.9);
            }
            None => {
                p.rect_filled(card, 14.0, Color32::from_white_alpha((12.0 + 8.0 * hover) as u8));
            }
        }
        p.rect_stroke(card, 14.0, Stroke::new(1.0, Color32::from_white_alpha((22.0 + 40.0 * hover) as u8)), egui::StrokeKind::Inside);
        let logo = Rect::from_min_size(card.min + vec2(16.0, 16.0), vec2(56.0, 56.0));
        match self.servers.image(&ctx, &e.id, "logo") {
            Some(tex) => {
                p.add(egui::epaint::RectShape::filled(logo, CornerRadius::same(10), Color32::WHITE).with_texture(tex.id(), Rect::from_min_max(pos2(0.0, 0.0), pos2(1.0, 1.0))));
            }
            None => {
                p.rect_filled(logo, 10.0, Color32::from_white_alpha(20));
            }
        }
        let tx = logo.right() + 14.0;
        p.text(pos2(tx, logo.top() + 4.0), Align2::LEFT_TOP, &e.name, FontId::proportional(17.0), Color32::WHITE);
        p.text(pos2(tx, logo.top() + 30.0), Align2::LEFT_TOP, &e.ip, FontId::proportional(12.5), Color32::from_gray(200));
        let modes = e.modes.iter().map(|m| crate::servers::mode_name(m)).collect::<Vec<_>>().join(" · ");
        p.text(pos2(card.left() + 16.0, card.bottom() - 40.0), Align2::LEFT_TOP, modes, FontId::proportional(12.5), Color32::from_gray(225));
        if !e.description.is_empty() {
            let d = p.layout(e.description.clone(), FontId::proportional(11.5), MUTED, card.width() - 32.0);
            p.galley(pos2(card.left() + 16.0, card.bottom() - 22.0), d, MUTED);
        }
        // versioni in alto a destra
        let mut x = card.right() - 12.0;
        for v in e.versions.iter().rev() {
            let g = p.layout_no_wrap(v.clone(), FontId::proportional(11.0), Color32::WHITE);
            let pill = Rect::from_min_size(pos2(x - g.size().x - 16.0, card.top() + 12.0), vec2(g.size().x + 16.0, 22.0));
            p.rect_filled(pill, 11.0, Color32::from_black_alpha(140));
            p.galley(pos2(pill.left() + 8.0, pill.center().y - g.size().y / 2.0), g, Color32::WHITE);
            x = pill.left() - 6.0;
        }
        // "Entra" al passaggio del mouse
        if hover > 0.01 {
            let b = Rect::from_min_size(pos2(card.right() - 92.0, card.bottom() - 46.0), vec2(78.0, 32.0));
            p.rect_filled(b, 16.0, Color32::WHITE.gamma_multiply(hover));
            p.text(b.center(), Align2::CENTER_CENTER, l!("Entra", "Join"), FontId::proportional(13.0), Color32::from_rgb(12, 12, 13).gamma_multiply(hover));
        }
        resp.clicked()
    }

    /// Entra in un server dell'elenco: con la versione scelta nei filtri, o quella in uso, o la prima che il server accetta.
    fn join_listed(&mut self, e: &crate::servers::Entry) {
        if self.job != Job::Idle {
            return;
        }
        let ok = |v: &str| e.versions.iter().any(|x| x == v);
        let pick = self.srv_version.filter(|v| ok(v)).or_else(|| ok(self.settings.mc).then_some(self.settings.mc)).or_else(|| EDITIONS.iter().map(|x| x.mc).find(|v| ok(v)));
        let Some(mc) = pick else { return };
        if self.settings.mc != mc {
            self.settings.mc = install::edition(mc).mc;
            let saved = self.settings.save(&self.target.data);
            self.saved(saved);
        }
        self.play_into(Some(e.ip.clone()));
    }

    /// In alto a destra nella home: quanti giocatori BuzClient sono collegati adesso, in gioco o nel launcher.
    fn online_pill(&self, ui: &egui::Ui, top_right: egui::Pos2) {
        let Some((game, launcher)) = self.friends.state.lock().unwrap().online else { return };
        let total = game + launcher;
        let text = lf!("{total} online · {game} in gioco", "{total} online · {game} in game");
        let p = ui.painter();
        let galley = p.layout_no_wrap(text, FontId::proportional(13.0), Color32::from_gray(225));
        let rect = Rect::from_min_size(top_right - vec2(galley.size().x + 34.0, 0.0), vec2(galley.size().x + 34.0, 26.0));
        p.rect_filled(rect, 13.0, Color32::from_white_alpha(14));
        p.rect_stroke(rect, 13.0, Stroke::new(1.0, Color32::from_white_alpha(22)), egui::StrokeKind::Inside);
        // pallino verde che pulsa piano
        let pulse = (fx::time(ui.ctx()) * 2.0).sin() * 0.5 + 0.5;
        let dot = pos2(rect.left() + 14.0, rect.center().y);
        p.circle_filled(dot, 4.0 + 2.5 * pulse, Color32::from_rgba_unmultiplied(74, 222, 128, (60.0 * (1.0 - pulse)) as u8));
        p.circle_filled(dot, 4.0, Color32::from_rgb(74, 222, 128));
        p.galley(pos2(rect.left() + 24.0, rect.center().y - galley.size().y / 2.0), galley, Color32::WHITE);
    }

    /// Ombra da sinistra verso destra dentro un riquadro arrotondato: piena a sinistra, sparisce a `reach` (0..1) della larghezza.
    fn shade(&self, p: &egui::Painter, rect: Rect, radius: u8, alpha: u8, reach: f32) {
        let uv = Rect::from_min_max(pos2(0.0, 0.0), pos2(1.0 / reach.max(0.05), 1.0));
        p.add(egui::epaint::RectShape::filled(rect, CornerRadius::same(radius), Color32::from_black_alpha(alpha)).with_texture(self.ramp.id(), uv));
    }

    fn choose(&mut self, i: usize) {
        if self.job == Job::Idle && self.settings.mc != EDITIONS[i].mc {
            self.settings.mc = EDITIONS[i].mc;
            let saved = self.settings.save(&self.target.data);
            self.saved(saved);
        }
    }

    /// Scheda di una versione con lo scenario dietro; `wide` per la fila della home, altrimenti verticale. Vero se cliccata.
    /// Copertina ufficiale della versione `i`, o lo scenario di BuzClient finché non c'è.
    fn cover(&mut self, ctx: &egui::Context, i: usize) -> egui::TextureHandle {
        self.covers.get(ctx, EDITIONS[i].mc).unwrap_or_else(|| self.art[i].clone())
    }

    fn edition_card(&mut self, ui: &mut egui::Ui, rect: Rect, i: usize, wide: bool) -> bool {
        let ctx = ui.ctx().clone();
        let resp = ui.interact(rect, ui.scope_id().with(("card", i, wide)), Sense::click());
        let hover = ctx.animate_bool_with_time(ui.scope_id().with(("card-h", i, wide)), resp.hovered(), 0.18);
        let on = ctx.animate_bool_with_time(ui.scope_id().with(("card-a", i, wide)), self.settings.mc == EDITIONS[i].mc, 0.2);
        let rect = rect.expand(2.0 * hover);
        let p = ui.painter().clone();
        let tex = &self.cover(&ctx, i);
        let img = if wide { rect } else { Rect::from_min_size(rect.min, vec2(rect.width(), rect.height() - 30.0)) };
        let uv = cover_uv(tex.size_vec2(), img.size(), 0.0, 0.5);
        p.add(egui::epaint::RectShape::filled(img, CornerRadius::same(12), fx::lerp(Color32::from_gray(190), Color32::WHITE, hover.max(on))).with_texture(tex.id(), uv));
        let (title, tag, _) = edition_info(i);
        if wide {
            p.rect_filled(img, 12.0, Color32::from_black_alpha(40));
            self.shade(&p, img, 12, 160, 1.0);
            p.text(img.left_top() + vec2(14.0, 14.0), Align2::LEFT_TOP, tag, FontId::proportional(17.0), Color32::WHITE);
            p.text(img.left_top() + vec2(14.0, 38.0), Align2::LEFT_TOP, format!("{} · {}", EDITIONS[i].mc, title), FontId::proportional(12.0), Color32::from_gray(210));
        } else {
            let y = img.bottom() + 15.0;
            p.text(pos2(rect.left() + 2.0, y), Align2::LEFT_CENTER, format!("Minecraft {}", EDITIONS[i].mc), FontId::proportional(14.0), Color32::WHITE);
            let c = pos2(rect.right() - 10.0, y);
            p.circle_stroke(c, 8.0, Stroke::new(1.2, fx::lerp(MUTED, Color32::WHITE, hover)));
            p.add(egui::Shape::convex_polygon(vec![c + vec2(-2.5, -4.0), c + vec2(4.0, 0.0), c + vec2(-2.5, 4.0)], fx::lerp(MUTED, Color32::WHITE, hover), Stroke::NONE));
        }
        if on > 0.01 {
            p.rect_stroke(img, 12.0, Stroke::new(2.0, Color32::WHITE.gamma_multiply(on)), egui::StrokeKind::Outside);
        }
        resp.clicked()
    }

    fn play_button(&mut self, ui: &mut egui::Ui, button: Rect) {
        let (text, enabled) = match (&self.job, self.accounts.selected()) {
            (Job::Playing, _) => (l!("In gioco", "Playing"), false),
            (Job::Working { .. }, _) => (l!("Annulla", "Cancel"), true),
            (Job::Login { .. }, _) => (l!("Accedi", "Sign in"), false),
            (Job::Idle, Some(_)) => (l!("Gioca", "Play"), true),
            (Job::Idle, None) => (l!("Accedi", "Sign in"), true),
        };
        let cancel = matches!(self.job, Job::Working { .. });
        // un id per posizione: nella home ce ne sono due (scheda e pannello laterale) e non devono confondersi
        let id = ui.scope_id().with(("play", button.min.x as i32, button.min.y as i32));
        let r = ui.interact(button, id, if enabled { Sense::click() } else { Sense::hover() });
        let ctx = ui.ctx();
        let hover = ctx.animate_bool_with_time(id.with("h"), enabled && r.hovered(), 0.15);
        let press = ctx.animate_bool_with_time(id.with("p"), r.is_pointer_button_down_on(), 0.08);
        let b = button.expand(2.0 * hover - 2.0 * press);
        let p = ui.painter();
        let (fill, ink) = if cancel { (Color32::from_white_alpha(30), Color32::WHITE) } else if enabled { (Color32::WHITE, BG) } else { (Color32::from_gray(150), BG) };
        p.rect_filled(b.translate(vec2(0.0, 4.0)), 20.0, Color32::from_black_alpha((60.0 + 40.0 * hover) as u8));
        p.rect_filled(b, 20.0, fill);
        let font = FontId::proportional(15.0);
        let tw = p.layout_no_wrap(text.into(), font.clone(), ink).size().x;
        let start = b.center().x - (tw + 18.0) / 2.0;
        if !cancel {
            let c = pos2(start + 5.0, b.center().y);
            p.add(egui::Shape::convex_polygon(vec![c + vec2(-4.0, -6.0), c + vec2(6.0, 0.0), c + vec2(-4.0, 6.0)], ink, Stroke::NONE));
        }
        p.text(pos2(start + if cancel { 9.0 } else { 18.0 }, b.center().y), Align2::LEFT_CENTER, text, font, ink);
        if r.clicked() {
            if cancel { self.cancel.store(true, Relaxed) } else { self.play() }
        }
    }

    // ------------------------------------------------------------------ versioni

    fn versions_page(&mut self, ui: &mut egui::Ui) {
        let r = ui.max_rect().shrink2(vec2(26.0, 24.0));
        let p = ui.painter().clone();
        p.text(r.left_top(), Align2::LEFT_TOP, l!("Versioni", "Versions"), FontId::proportional(20.0), Color32::WHITE);
        let side_w = 270.0;
        let grid = Rect::from_min_max(r.min + vec2(0.0, 44.0), pos2(r.right() - side_w - 22.0, r.bottom()));
        let detail = Rect::from_min_max(pos2(grid.right() + 22.0, r.top()), r.max);
        let gap = 14.0;
        // schede orizzontali, due per riga
        let cw = (grid.width() - gap) / 2.0;
        let ch = cw * 0.5 + 30.0;
        let rows = EDITIONS.len().div_ceil(2) as f32;
        for i in 0..EDITIONS.len() {
            let k = fx::appear(ui.ctx(), ui.scope_id().with(("vcard", i)), i as f32 * 0.05);
            let at = vec2((cw + gap) * (i % 2) as f32, (ch + gap) * (i / 2) as f32 + 14.0 * (1.0 - k));
            let card = Rect::from_min_size(grid.min + at, vec2(cw, ch));
            if self.edition_card(ui, card, i, false) {
                self.choose(i);
            }
        }
        p.text(pos2(grid.left(), grid.top() + (ch + gap) * rows + 8.0), Align2::LEFT_TOP,
            l!("Ogni versione ha la sua cartella con mondi, mod e impostazioni.", "Each version has its own folder with worlds, mods and settings."), FontId::proportional(12.0), MUTED);

        // dettagli della versione scelta
        p.line_segment([pos2(detail.left() - 11.0, detail.top()), pos2(detail.left() - 11.0, detail.bottom())], Stroke::new(1.0, Color32::from_white_alpha(14)));
        let i = EDITIONS.iter().position(|e| e.mc == self.settings.mc).unwrap_or(0);
        let (title, tag, about) = edition_info(i);
        let img = Rect::from_min_size(detail.min, vec2(detail.width(), detail.width() * 0.56));
        let tex = &self.cover(&ui.ctx().clone(), i);
        p.add(egui::epaint::RectShape::filled(img, CornerRadius::same(12), Color32::WHITE).with_texture(tex.id(), cover_uv(tex.size_vec2(), img.size(), 0.0, 0.5)));
        let mut y = img.bottom() + 16.0;
        p.text(pos2(detail.left(), y), Align2::LEFT_TOP, format!("Minecraft {}", EDITIONS[i].mc), FontId::proportional(22.0), Color32::WHITE);
        y += 32.0;
        p.text(pos2(detail.left(), y), Align2::LEFT_TOP, tag, FontId::proportional(13.0), Color32::from_rgb(200, 200, 210));
        y += 24.0;
        let about = p.layout(about.into(), FontId::proportional(13.0), MUTED, detail.width());
        let ah = about.size().y;
        p.galley(pos2(detail.left(), y), about, MUTED);
        y += ah + 10.0;
        p.text(pos2(detail.left(), y), Align2::LEFT_TOP, title, FontId::proportional(12.0), MUTED.gamma_multiply(0.8));
        y += 26.0;
        self.voice_row(ui, Rect::from_min_size(pos2(detail.left(), y), vec2(detail.width(), 58.0)), i);
        let play = Rect::from_min_max(pos2(detail.left(), detail.bottom() - 44.0), detail.max);
        self.play_button(ui, play);
        let st = Rect::from_min_max(pos2(detail.left(), play.top() - 64.0), pos2(detail.right(), play.top() - 8.0));
        if let Job::Working { fraction, message } = &self.job {
            p.text(st.left_top(), Align2::LEFT_TOP, message, FontId::proportional(12.0), Color32::from_gray(230));
            if *fraction > 0.0 {
                p.text(st.right_top(), Align2::RIGHT_TOP, format!("{:.0}%", fraction * 100.0), FontId::proportional(12.0), MUTED);
            }
            fx::progress(ui, Rect::from_min_size(st.left_top() + vec2(0.0, 24.0), vec2(st.width(), 6.0)), ui.scope_id().with("vprogress"), *fraction);
        }
    }

    /// Sotto il riquadro: avanzamento, avvisi o chi sta giocando.
    fn status(&mut self, ui: &mut egui::Ui) {
        ui.spacing_mut().item_spacing.y = 6.0;
        if let Job::Working { fraction, message } = &self.job {
            // testo a sinistra, percentuale a destra, barra sottile sotto
            let (row, _) = ui.allocate_exact_size(vec2(ui.available_width(), 20.0), Sense::hover());
            let p = ui.painter();
            p.text(row.left_center(), Align2::LEFT_CENTER, message, FontId::proportional(14.0), Color32::from_gray(230));
            if *fraction > 0.0 {
                p.text(row.right_center(), Align2::RIGHT_CENTER, format!("{:.0}%", fraction * 100.0), FontId::proportional(14.0), MUTED);
            }
            ui.add_space(4.0);
            let (bar, _) = ui.allocate_exact_size(vec2(ui.available_width(), 6.0), Sense::hover());
            fx::progress(ui, bar, ui.scope_id().with("progress"), *fraction);
            return;
        }
        if let Some((message, error, log)) = &self.notice {
            ui.label(RichText::new(message).size(15.0).color(if *error { ERROR } else { OK }));
            if *log && ui.button(l!("Apri il registro degli errori", "Open the error log")).clicked() {
                app::open(self.target.data.join("game.log"));
            }
            return;
        }
        let who = match (&self.job, self.accounts.selected()) {
            (Job::Playing, _) => l!("Buon divertimento!", "Have fun!").to_string(),
            (_, Some(a)) => lf!("Giochi come {}", "Playing as {}", a.name),
            _ => l!("Accedi con l'account Microsoft che ha Minecraft: Java Edition", "Sign in with the Microsoft account that owns Minecraft: Java Edition").into(),
        };
        ui.label(RichText::new(who).size(15.0).color(Color32::WHITE));
        ui.label(RichText::new(lf!("Memoria {} GB · le impostazioni sono nella rotella a sinistra", "Memory {} GB · settings are under the gear on the left", self.settings.memory_gb)).color(MUTED));
    }

    fn login_window(&mut self, ctx: &egui::Context) {
        let Job::Login { url } = &self.job else { return };
        let mut close = false;
        egui::Modal::new(egui::Id::unique("login")).frame(modal_frame()).show(ctx, |ui| {
            ui.set_width(420.0);
            ui.vertical_centered(|ui| {
                ui.label(RichText::new(l!("Accedi con Microsoft", "Sign in with Microsoft")).size(22.0).strong());
                if let Some((message, true, _)) = &self.notice {
                    ui.label(RichText::new(message).color(ERROR));
                }
                ui.add_space(6.0);
                ui.label(l!("Si è aperta una pagina nel browser: accedi lì.", "A page opened in your browser: sign in there."));
                ui.label(l!("Quando hai finito il launcher va avanti da solo.", "When you're done the launcher continues by itself."));
                ui.add_space(4.0);
                ui.spinner();
                ui.add_space(4.0);
                if let Some(url) = url && crate::primary_button(ui, l!("Riapri la pagina", "Open the page again"), true).clicked() {
                    app::open(url);
                }
                ui.add_space(4.0);
                ui.label(RichText::new(l!("La password la scrivi solo sul sito di Microsoft.", "You only type your password on Microsoft's website.")).small().color(MUTED));
                ui.add_space(6.0);
                close = ui.button(l!("Annulla", "Cancel")).clicked();
            });
        });
        if close {
            self.cancel.store(true, Relaxed);
            self.job = Job::Idle;
            self.notice = None;
        }
    }

    fn accounts_window(&mut self, ctx: &egui::Context) {
        let (mut select, mut remove, mut add) = (None, None, false);
        let modal = egui::Modal::new(egui::Id::unique("accounts")).frame(modal_frame()).show(ctx, |ui| {
            ui.set_width(380.0);
            ui.label(RichText::new("Account").size(22.0).strong());
            ui.add_space(4.0);
            let current = self.accounts.selected().map(|a| a.uuid.clone());
            for (i, a) in self.accounts.list().iter().enumerate() {
                ui.horizontal(|ui| {
                    if ui.radio(current.as_ref() == Some(&a.uuid), RichText::new(&a.name).size(16.0)).clicked() {
                        select = Some(i);
                    }
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        if ui.button(l!("Esci", "Sign out")).on_hover_text(l!("Toglie l'account da questo PC", "Removes the account from this PC")).clicked() {
                            remove = Some(i);
                        }
                    });
                });
            }
            ui.add_space(8.0);
            ui.horizontal(|ui| {
                add = ui.button(l!("Aggiungi un account", "Add an account")).clicked();
                if ui.button(l!("Chiudi", "Close")).clicked() {
                    ui.close();
                }
            });
        });
        if modal.should_close() {
            self.page = Page::None;
        }
        if let Some(i) = select {
            let r = self.accounts.select(i);
            self.saved(r);
        }
        if let Some(i) = remove {
            let r = self.accounts.remove(i);
            self.saved(r);
            if self.accounts.list().is_empty() {
                self.page = Page::None;
            }
        }
        if add {
            self.login();
        }
    }

    // ------------------------------------------------------------------ amici

    fn friends_page(&mut self, ui: &mut egui::Ui) {
        let r = ui.max_rect().shrink2(vec2(28.0, 22.0));
        let ctx = ui.ctx().clone();
        let p = ui.painter().clone();
        let k = fx::appear(&ctx, ui.scope_id().with("friends-title"), 0.05);
        fx::rising_text(&p, r.left_top(), Align2::LEFT_TOP, l!("Amici", "Friends"), FontId::proportional(22.0), Color32::WHITE, k);
        let (connected, problem) = {
            let s = self.friends.state.lock().unwrap();
            (s.connected, s.problem.clone())
        };
        // da collegati non serve scritta: si mostra solo quando c'è qualcosa che non va
        let status = match (self.accounts.selected(), connected) {
            (None, _) => Some((MUTED, l!("Accedi per vedere gli amici", "Sign in to see your friends").to_string())),
            (_, true) => None,
            (_, false) => Some((ACCENT, problem.map_or(l!("Mi collego…", "Connecting…").into(), |_| l!("Non collegato: riprovo da solo", "Not connected: retrying automatically").into()))),
        };
        if let Some((dot, label)) = status {
            let pulse = 0.6 + 0.4 * (fx::time(&ctx) * 3.0).sin().abs();
            p.circle_filled(pos2(r.left() + 100.0, r.top() + 14.0), 4.0, dot.gamma_multiply(pulse));
            p.text(pos2(r.left() + 110.0, r.top() + 14.0), Align2::LEFT_CENTER, label, FontId::proportional(13.0), MUTED);
        }

        let body = Rect::from_min_max(pos2(r.left(), r.top() + 44.0), r.max);
        let list_rect = Rect::from_min_size(body.min, vec2(300.0, body.height()));
        let detail = Rect::from_min_max(pos2(list_rect.right() + 16.0, body.top()), body.max);
        ui.scope_builder(UiBuilder::new().max_rect(list_rect), |ui| self.friend_list(ui));
        p.rect_filled(detail, 16.0, Color32::from_white_alpha(6));
        ui.scope_builder(UiBuilder::new().max_rect(detail.shrink(18.0)), |ui| self.friend_detail(ui));
    }

    fn friend_list(&mut self, ui: &mut egui::Ui) {
        let ctx = ui.ctx().clone();
        let can = self.accounts.selected().is_some();
        ui.horizontal(|ui| {
            let edit = egui::TextEdit::singleline(&mut self.add_name).hint_text(l!("Nome Minecraft dell'amico…", "Friend's Minecraft name…")).desired_width(196.0).char_limit(16).margin(vec2(10.0, 8.0));
            let r = ui.add_enabled(can, edit);
            let (rect, _) = ui.allocate_exact_size(vec2(88.0, 34.0), Sense::hover());
            let clicked = fx::button(ui, rect, ui.scope_id().with("add"), l!("Aggiungi", "Add"), 14.0, fx::Kind::Primary, can && !self.add_name.trim().is_empty()).clicked();
            if clicked || (r.lost_focus() && ui.input(|i| i.key_pressed(egui::Key::Enter)) && !self.add_name.trim().is_empty()) {
                self.friends.add(&self.add_name);
                self.add_name.clear();
            }
        });
        let (list, line, names) = {
            let mut s = self.friends.state.lock().unwrap();
            if s.status_line.as_ref().is_some_and(|(_, _, at)| friends_now() - at > 5.0) {
                s.status_line = None;
            }
            let names: Vec<String> = s.list().iter().map(|f| s.display_name(f)).collect();
            (s.list(), s.status_line.clone(), names)
        };
        if let Some((text, error, _)) = line {
            ui.label(RichText::new(text).color(if error { ERROR } else { OK }));
        }
        ui.add_space(6.0);
        if list.is_empty() {
            ui.label(RichText::new(l!("Nessun amico ancora. Scrivi qui sopra il nome Minecraft di un amico: quando usa BuzClient vedrete l'uno dove gioca l'altro, potrete scrivervi ed entrare nello stesso server.", "No friends yet. Type a friend's Minecraft name above: when they use BuzClient you'll see where each other is playing, chat and join the same server.")).color(MUTED));
            return;
        }
        egui::ScrollArea::vertical().auto_shrink([false, false]).show(ui, |ui| {
            let mut section = None;
            for (i, (f, name)) in list.iter().zip(names).enumerate() {
                if section != Some(f.status) {
                    section = Some(f.status);
                    let head = match f.status {
                        friends::Status::Incoming => l!("RICHIESTE", "REQUESTS"),
                        friends::Status::Friend => l!("AMICI", "FRIENDS"),
                        friends::Status::Outgoing => l!("IN ATTESA", "PENDING"),
                    };
                    ui.add_space(4.0);
                    ui.label(RichText::new(head).size(11.0).color(MUTED));
                }
                let k = fx::appear(&ctx, ui.scope_id().with(("row", &f.uuid)), i as f32 * 0.04);
                let (rect, resp) = ui.allocate_exact_size(vec2(ui.available_width(), 50.0), Sense::click());
                let rect = rect.translate(vec2((1.0 - k) * -16.0, 0.0));
                let sel = self.friend_sel.as_deref() == Some(f.uuid.as_str());
                let hover = ctx.animate_bool_with_time(ui.scope_id().with(("rh", &f.uuid)), resp.hovered(), 0.15);
                let selk = ctx.animate_bool_with_time(ui.scope_id().with(("rs", &f.uuid)), sel, 0.2);
                let p = ui.painter();
                p.rect_filled(rect, 12.0, fx::lerp(Color32::from_white_alpha((14.0 * hover) as u8), ACCENT.gamma_multiply(0.18), selk).gamma_multiply(k));
                if selk > 0.01 {
                    p.rect_filled(Rect::from_center_size(pos2(rect.left() + 1.5, rect.center().y), vec2(3.0, 26.0 * selk)), 2.0, ACCENT);
                }
                let avatar = pos2(rect.left() + 26.0, rect.center().y);
                let face = Rect::from_center_size(avatar, Vec2::splat(30.0));
                let painter = p.clone();
                if !self.faces.paint(&ctx, &painter, &f.uuid, face, 7.0, Color32::WHITE.gamma_multiply(k)) {
                    p.rect_filled(face, 7.0, avatar_color(&f.uuid).gamma_multiply(k));
                    let initial = name.chars().next().map_or("?".to_string(), |c| c.to_uppercase().to_string());
                    p.text(avatar, Align2::CENTER_CENTER, initial, FontId::proportional(15.0), Color32::WHITE.gamma_multiply(k));
                }
                if f.status == friends::Status::Friend {
                    let c = avatar + vec2(12.0, 12.0);
                    if f.online {
                        let t = (fx::time(&ctx) % 1.6) / 1.6;
                        p.circle_filled(c, 5.0 + 5.0 * t, OK.gamma_multiply(0.4 * (1.0 - t)));
                    }
                    p.circle_filled(c, 5.0, if f.online { OK } else { Color32::from_gray(90) });
                    p.circle_stroke(c, 5.0, Stroke::new(2.0, PANEL));
                }
                let tx = rect.left() + 52.0 + 2.0 * hover;
                // i testi lunghi si tagliano prima dei pulsanti
                let reserve = match f.status { friends::Status::Incoming => 76.0, friends::Status::Outgoing => 40.0, friends::Status::Friend => 34.0 };
                let tp = p.with_clip_rect(Rect::from_min_max(rect.min, pos2(rect.right() - reserve, rect.bottom())).intersect(p.clip_rect()));
                tp.text(pos2(tx, rect.center().y - 8.0), Align2::LEFT_CENTER, &name, FontId::proportional(15.0), Color32::WHITE.gamma_multiply(k));
                tp.text(pos2(tx, rect.center().y + 10.0), Align2::LEFT_CENTER, f.where_text(), FontId::proportional(12.0), if f.online { MUTED } else { MUTED.gamma_multiply(0.7) });
                let (unread, invited) = {
                    let s = self.friends.state.lock().unwrap();
                    (s.unread.get(&f.uuid).copied().unwrap_or(0), s.invites.contains_key(&f.uuid))
                };
                let badge = unread + invited as usize;
                if badge > 0 {
                    let c = pos2(rect.right() - 18.0, rect.center().y);
                    p.circle_filled(c, 10.0, ACCENT);
                    p.text(c, Align2::CENTER_CENTER, badge.to_string(), FontId::proportional(11.0), BG);
                }
                let mut handled = false;
                if f.status == friends::Status::Incoming {
                    let ok = Rect::from_center_size(pos2(rect.right() - 56.0, rect.center().y), vec2(30.0, 30.0));
                    if fx::button(ui, ok, ui.scope_id().with(("acc", &f.uuid)), "✓", 15.0, fx::Kind::Good, true).on_hover_text(l!("Accetta", "Accept")).clicked() {
                        self.friends.accept(&f.uuid);
                        handled = true;
                    }
                }
                if f.status != friends::Status::Friend {
                    let no = Rect::from_center_size(pos2(rect.right() - 20.0, rect.center().y), vec2(30.0, 30.0));
                    let tip = if f.status == friends::Status::Incoming { l!("Rifiuta", "Decline") } else { l!("Annulla la richiesta", "Cancel the request") };
                    if fx::button(ui, no, ui.scope_id().with(("ref", &f.uuid)), "×", 18.0, fx::Kind::Ghost, true).on_hover_text(tip).clicked() {
                        self.friends.remove(&f.uuid);
                        handled = true;
                    }
                }
                if resp.clicked() && !handled {
                    self.friend_sel = Some(f.uuid.clone());
                }
                ui.add_space(4.0);
            }
        });
    }

    fn friend_detail(&mut self, ui: &mut egui::Ui) {
        let sel = self.friend_sel.clone();
        let (friend, chat, invite) = {
            let mut s = self.friends.state.lock().unwrap();
            let f = sel.as_deref().and_then(|u| s.get(u).cloned());
            if let Some(f) = &f {
                s.unread.remove(&f.uuid);
            }
            let chat = f.as_ref().and_then(|f| s.chats.get(&f.uuid).cloned()).unwrap_or_default();
            let invite = f.as_ref().and_then(|f| s.invites.get(&f.uuid).cloned());
            (f, chat, invite)
        };
        let Some(f) = friend.filter(|f| f.status == friends::Status::Friend) else {
            let r = ui.max_rect();
            fx::floating_logo(ui, &self.logo, r.center() - vec2(0.0, 40.0), 72.0, 0.6);
            ui.painter().text(r.center() + vec2(0.0, 26.0), Align2::CENTER_CENTER, l!("Scegli un amico per scrivergli o entrare nel suo server.", "Pick a friend to chat or join their server."), FontId::proportional(15.0), MUTED);
            return;
        };
        let ctx = ui.ctx().clone();
        let k = fx::appear(&ctx, ui.scope_id().with(("detail", &f.uuid)), 0.0);
        ui.multiply_opacity(k);
        ui.horizontal(|ui| {
            let (rect, _) = ui.allocate_exact_size(vec2(46.0, 46.0), Sense::hover());
            let painter = ui.painter().clone();
            if !self.faces.paint(&ctx, &painter, &f.uuid, rect, 9.0, Color32::WHITE) {
                painter.rect_filled(rect, 9.0, avatar_color(&f.uuid));
                painter.text(rect.center(), Align2::CENTER_CENTER, f.name.chars().next().map_or("?".into(), |c| c.to_uppercase().to_string()), FontId::proportional(20.0), Color32::WHITE);
            }
            ui.vertical(|ui| {
                ui.label(RichText::new(&f.name).size(20.0).strong().color(Color32::WHITE));
                ui.label(RichText::new(f.where_text()).color(if f.online { OK } else { MUTED }));
            });
            ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                let (rect, _) = ui.allocate_exact_size(vec2(96.0, 34.0), Sense::hover());
                if fx::button(ui, rect, ui.scope_id().with("remove"), l!("Rimuovi", "Remove"), 14.0, fx::Kind::Ghost, true).clicked() {
                    self.friends.remove(&f.uuid);
                    self.friend_sel = None;
                }
                let target = invite.as_ref().map(|i| (i.server.clone(), i.mc.clone())).or_else(|| f.can_join().then(|| (f.server.clone().unwrap_or_default(), f.mc.clone())));
                if let Some((server, mc)) = target {
                    let idle = self.job == Job::Idle;
                    let (rect, _) = ui.allocate_exact_size(vec2(110.0, 34.0), Sense::hover());
                    let r = fx::button(ui, rect, ui.scope_id().with("join"), l!("Entra", "Join"), 14.0, fx::Kind::Ghost, idle && self.accounts.selected().is_some());
                    let r = r.on_hover_text(lf!("Avvia Minecraft {} ed entra in {server}", "Start Minecraft {} and join {server}", mc.as_deref().unwrap_or(self.settings.mc)));
                    if r.clicked() {
                        self.friends.state.lock().unwrap().invites.remove(&f.uuid);
                        self.join(server, mc);
                    }
                }
            });
        });
        if let Some(i) = &invite {
            ui.add_space(6.0);
            egui::Frame::new().fill(ACCENT.gamma_multiply(0.18)).corner_radius(CornerRadius::same(10)).inner_margin(10).show(ui, |ui| {
                ui.set_width(ui.available_width());
                ui.label(RichText::new(lf!("{} ti ha invitato su {}", "{} invited you to {}", f.name, i.server)).color(Color32::WHITE));
            });
        }
        ui.add_space(8.0);
        ui.separator();
        let input_h = 44.0;
        let area = ui.available_height() - input_h;
        egui::ScrollArea::vertical().max_height(area).auto_shrink([false, false]).stick_to_bottom(true).show(ui, |ui| {
            if chat.is_empty() {
                ui.add_space(area / 2.0 - 20.0);
                ui.vertical_centered(|ui| ui.label(RichText::new(lf!("Saluta {}!", "Say hi to {}!", f.name)).color(MUTED)));
            }
            let now = friends_now();
            let max_w = ui.available_width() * 0.7;
            for (i, m) in chat.iter().enumerate() {
                let rise = fx::ease_out(((now - m.at) / 0.25) as f32);
                ui.add_space(4.0 + (1.0 - rise) * 8.0);
                let layout = if m.mine { Layout::right_to_left(Align::TOP) } else { Layout::left_to_right(Align::TOP) };
                ui.with_layout(layout, |ui| {
                    let fill = if m.mine { if m.delivered { ACCENT } else { ACCENT.gamma_multiply(0.45) } } else { Color32::from_white_alpha(22) };
                    egui::Frame::new().fill(fill).corner_radius(CornerRadius::same(12)).inner_margin(vec2(12.0, 8.0)).show(ui, |ui| {
                        ui.set_max_width(max_w);
                        ui.label(RichText::new(&m.text).size(14.0).color(if m.mine { BG } else { Color32::WHITE }));
                    });
                });
                if m.mine && !m.delivered && i + 1 == chat.len() {
                    ui.with_layout(Layout::right_to_left(Align::TOP), |ui| ui.label(RichText::new(l!("non consegnato: casella piena", "not delivered: their mailbox is full")).small().color(ERROR)));
                }
            }
            if chat.last().is_some_and(|m| now - m.at < 0.4) {
                ctx.request_repaint();
            }
        });
        ui.add_space(6.0);
        ui.horizontal(|ui| {
            let hint = if f.online { lf!("Scrivi a {}…", "Message {}…", f.name) } else { lf!("{} è offline: lo riceverà quando si collega", "{} is offline: they'll get it when they connect", f.name) };
            let edit = egui::TextEdit::singleline(&mut self.chat_text).hint_text(hint).desired_width(ui.available_width() - 96.0).char_limit(friends::MAX_DM).margin(vec2(10.0, 9.0));
            let r = ui.add(edit);
            let (rect, _) = ui.allocate_exact_size(vec2(88.0, 34.0), Sense::hover());
            let ready = !self.chat_text.trim().is_empty();
            let clicked = fx::button(ui, rect, ui.scope_id().with("send"), l!("Invia", "Send"), 14.0, fx::Kind::Primary, ready).clicked();
            if ready && (clicked || (r.lost_focus() && ui.input(|i| i.key_pressed(egui::Key::Enter)))) {
                self.friends.message(&f.uuid, &self.chat_text);
                self.chat_text.clear();
                r.request_focus();
            }
        });
    }

    /// Avvisi degli amici in alto a destra: entrano scivolando e se ne vanno dopo 5 secondi.
    fn toasts(&mut self, ui: &mut egui::Ui, area: Rect) {
        let toasts = {
            let mut s = self.friends.state.lock().unwrap();
            let now = friends_now();
            s.toasts.retain(|(at, _)| now - at < 5.5);
            s.toasts.clone()
        };
        if toasts.is_empty() {
            return;
        }
        let ctx = ui.ctx().clone();
        let now = friends_now();
        let mut y = area.bottom() - 14.0 - 62.0;
        for (at, t) in toasts.iter().rev() {
            let age = (now - at) as f32;
            let k = fx::ease_out(age / 0.35) * (1.0 - fx::ease_out((age - 5.0) / 0.4));
            let rect = Rect::from_min_size(pos2(area.right() - 330.0 + (1.0 - k) * 340.0, y), vec2(310.0, 62.0));
            let r = ui.interact(rect, ui.scope_id().with(("toast", (at * 1000.0) as i64)), Sense::click());
            let p = ui.painter();
            p.rect_filled(rect.translate(vec2(0.0, 4.0)), 14.0, Color32::from_black_alpha(80));
            p.rect_filled(rect, 14.0, PANEL);
            p.rect_stroke(rect, 14.0, Stroke::new(1.0, ACCENT.gamma_multiply(0.5)), egui::StrokeKind::Inside);
            p.rect_filled(Rect::from_min_size(rect.min + vec2(0.0, 12.0), vec2(3.0, 38.0)), 2.0, ACCENT);
            p.text(rect.left_top() + vec2(16.0, 12.0), Align2::LEFT_TOP, &t.title, FontId::proportional(14.0), Color32::WHITE);
            let text: String = if t.text.chars().count() > 44 { t.text.chars().take(43).chain(['…']).collect() } else { t.text.clone() };
            p.text(rect.left_top() + vec2(16.0, 34.0), Align2::LEFT_TOP, text, FontId::proportional(13.0), MUTED);
            // la barra che si accorcia mostra quanto resta
            let left = (1.0 - age / 5.0).clamp(0.0, 1.0);
            p.rect_filled(Rect::from_min_size(rect.left_bottom() + vec2(14.0, -4.0), vec2((rect.width() - 28.0) * left, 2.0)), 1.0, ACCENT.gamma_multiply(0.6));
            if r.clicked() {
                self.set_tab(Tab::Friends, &ctx);
                self.friend_sel = t.uuid.clone();
                let mut s = self.friends.state.lock().unwrap();
                s.toasts.retain(|(a, _)| a != at);
            }
            y -= 70.0 * k;
        }
        ctx.request_repaint();
    }

    fn settings_page(&mut self, ui: &mut egui::Ui) {
        let before = self.settings.clone();
        let mut repair = false;
        let r = ui.max_rect().shrink2(vec2(28.0, 22.0));
        ui.scope_builder(UiBuilder::new().max_rect(r), |ui| egui::ScrollArea::vertical().auto_shrink(false).show(ui, |ui| {
            ui.label(RichText::new(l!("Impostazioni", "Settings")).size(22.0).strong().color(Color32::WHITE));
            ui.add_space(12.0);
            let card = |ui: &mut egui::Ui, title: &str, body: &mut dyn FnMut(&mut egui::Ui)| {
                egui::Frame::new().fill(Color32::from_white_alpha(6)).corner_radius(CornerRadius::same(12)).inner_margin(16).show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.label(RichText::new(title).size(16.0).strong());
                    ui.add_space(4.0);
                    body(ui);
                });
                ui.add_space(10.0);
            };
            let (total_mb, game_dir, idle) = (self.total_mb, self.game_dir(), self.job == Job::Idle);
            let settings = &mut self.settings;
            card(ui, l!("Memoria per Minecraft", "Memory for Minecraft"), &mut |ui| {
                fx::slider(ui, &mut settings.memory_gb, 2, max_memory_gb(total_mb), " GB");
                ui.label(RichText::new(lf!("Il PC ne ha {} GB. Per giocare normalmente ne bastano 4.", "This PC has {} GB. 4 is enough for normal play.", (total_mb + 512) / 1024)).small().color(MUTED));
            });
            card(ui, l!("Mod di ottimizzazione", "Performance mods"), &mut |ui| {
                ui.horizontal(|ui| {
                    ui.radio_value(&mut settings.boost, true, l!("Accese", "On"));
                    ui.radio_value(&mut settings.boost, false, l!("Spente", "Off"));
                });
                ui.label(RichText::new(l!("Più FPS con Sodium, Lithium e ImmediatelyFast, scaricate da Modrinth. Valgono per 26.3 e 1.21.11, dal prossimo avvio del gioco.", "More FPS with Sodium, Lithium and ImmediatelyFast, downloaded from Modrinth. For 26.3 and 1.21.11, from the next game start.")).small().color(MUTED));
            });
            card(ui, l!("Quando parte il gioco", "When the game starts"), &mut |ui| {
                ui.horizontal(|ui| {
                    ui.radio_value(&mut settings.close_on_start, false, l!("Riduci il launcher a icona", "Minimize the launcher"));
                    ui.radio_value(&mut settings.close_on_start, true, l!("Chiudilo", "Close it"));
                });
            });
            card(ui, l!("Quando chiudi il launcher", "When you close the launcher"), &mut |ui| {
                ui.horizontal(|ui| {
                    ui.radio_value(&mut settings.background, true, l!("Resta attivo in background", "Keep running in the background"));
                    ui.radio_value(&mut settings.background, false, l!("Chiudilo del tutto", "Quit completely"));
                });
                ui.label(RichText::new(l!("In background gli amici ti vedono online. Lo riapri dall'icona vicino all'orologio; per chiuderlo del tutto, clic destro sull'icona ed Esci.", "In the background your friends see you online. Reopen it from the icon near the clock; to quit it completely, right-click the icon and choose Quit.")).small().color(MUTED));
            });
            card(ui, "Lingua · Language", &mut |ui| {
                ui.horizontal(|ui| {
                    ui.radio_value(&mut settings.language, "auto", l!("Come Windows", "Same as Windows"));
                    ui.radio_value(&mut settings.language, "it", "Italiano");
                    ui.radio_value(&mut settings.language, "en", "English");
                });
            });
            let forget = &mut false;
            card(ui, l!("Amici", "Friends"), &mut |ui| {
                ui.label(RichText::new(l!("Il server degli amici ricorda il tuo nome, i tuoi amici e le richieste. I messaggi per chi è offline restano sul server finché non li riceve (al massimo 30 giorni).", "The friends server remembers your name, your friends and requests. Messages to offline friends wait on the server until they get them (30 days at most).")).color(MUTED));
                *forget = ui.add_enabled(idle, egui::Button::new(l!("Cancella i miei dati amici", "Delete my friends data"))).on_hover_text(l!("Toglie dal server tutti i tuoi amici e il tuo nome", "Removes all your friends and your name from the server")).clicked();
            });
            if *forget {
                self.friends.forget();
            }
            card(ui, l!("File del gioco", "Game files"), &mut |ui| {
                ui.horizontal(|ui| {
                    if ui.button(l!("Apri la cartella", "Open the folder")).on_hover_text(l!("Mondi, mod, screenshot e pacchetti di risorse", "Worlds, mods, screenshots and resource packs")).clicked() {
                        let _ = std::fs::create_dir_all(&game_dir);
                        app::open(&game_dir);
                    }
                    repair = ui.add_enabled(idle, egui::Button::new(l!("Scarica o ripara i file", "Download or repair files"))).clicked();
                });
            });
        }));
        if self.settings.language != before.language {
            crate::i18n::apply(self.settings.language);
        }
        if self.settings != before {
            let r = self.settings.save(&self.target.data);
            self.saved(r);
        }
        if repair {
            self.tab = Tab::Home;
            self.repair();
        }
    }
}

static ART: [&[u8]; 3] = [
    include_bytes!("../assets/art/summer.png"),
    include_bytes!("../assets/art/autumn.png"),
    include_bytes!("../assets/art/winter.png"),
];

/// Nome breve, etichetta e descrizione di ogni versione, nell'ordine di EDITIONS.
fn edition_info(i: usize) -> (&'static str, &'static str, &'static str) {
    match i {
        0 => ("Fabric · BuzClient", l!("Ultima", "Latest"), l!("La versione più nuova di Minecraft, con tutte le mod e i cosmetici di BuzClient.", "The newest Minecraft, with every BuzClient mod and cosmetic.")),
        1 => ("Fabric · BuzClient", l!("Stabile", "Stable"), l!("La 1.21 più recente: va bene sulla maggior parte dei server di oggi.", "The latest 1.21: works on most servers today.")),
        _ => ("Legacy Fabric · BuzClient", "PvP", l!("Il combattimento classico della 1.8, quello dei server PvP.", "Classic 1.8 combat, the one PvP servers use.")),
    }
}

/// Coordinate della texture per riempire `size` senza deformarla, tagliando i bordi; `zoom` ingrandisce un po',
/// `pan` (0..1) sposta la finestra da sinistra a destra.
fn cover_uv(tex: Vec2, size: Vec2, zoom: f32, pan: f32) -> Rect {
    let (ta, sa) = (tex.x / tex.y, size.x / size.y);
    let (mut w, mut h) = if sa > ta { (1.0, ta / sa) } else { (sa / ta, 1.0) };
    w /= 1.0 + zoom;
    h /= 1.0 + zoom;
    let x = (1.0 - w) * pan;
    let y = (1.0 - h) * 0.5;
    Rect::from_min_size(pos2(x, y), vec2(w, h))
}

#[derive(Clone, Copy)]
enum Icon {
    Home,
    Layers,
    Gear,
    Folder,
    People,
    Globe,
}

/// Icone disegnate a linee, per non dipendere da caratteri o immagini esterne.
fn paint_icon(p: &egui::Painter, icon: Icon, r: Rect, c: Color32) {
    let s = Stroke::new(2.0, c);
    let at = |x: f32, y: f32| pos2(r.left() + r.width() * x, r.top() + r.height() * y);
    match icon {
        Icon::Home => {
            p.add(egui::Shape::closed_line(vec![at(0.5, 0.05), at(0.95, 0.45), at(0.85, 0.45), at(0.85, 0.95), at(0.15, 0.95), at(0.15, 0.45), at(0.05, 0.45)], s));
            p.add(egui::Shape::line(vec![at(0.4, 0.95), at(0.4, 0.65), at(0.6, 0.65), at(0.6, 0.95)], s));
        }
        Icon::Gear => {
            let c0 = r.center();
            let rad = r.width() / 2.0;
            for i in 0..8 {
                let a = i as f32 * std::f32::consts::TAU / 8.0;
                let d = vec2(a.cos(), a.sin());
                p.line_segment([c0 + d * rad * 0.62, c0 + d * rad * 0.98], Stroke::new(3.2, c));
            }
            p.circle_stroke(c0, rad * 0.62, s);
            p.circle_stroke(c0, rad * 0.24, s);
        }
        Icon::People => {
            p.circle_stroke(at(0.38, 0.32), r.width() * 0.17, s);
            p.add(egui::Shape::line((0..=16).map(|i| {
                let a = std::f32::consts::PI * (1.0 + i as f32 / 16.0);
                at(0.38, 0.95) + vec2(a.cos(), a.sin()) * r.width() * 0.32
            }).collect(), s));
            p.circle_stroke(at(0.74, 0.36), r.width() * 0.13, s);
            p.add(egui::Shape::line((0..=12).map(|i| {
                let a = std::f32::consts::PI * (1.25 + 0.75 * i as f32 / 12.0);
                at(0.70, 0.95) + vec2(a.cos(), a.sin()) * r.width() * 0.27
            }).collect(), s));
        }
        Icon::Layers => {
            for (i, y) in [0.2f32, 0.5, 0.8].into_iter().enumerate() {
                let pts = vec![at(0.5, y - 0.18), at(0.95, y), at(0.5, y + 0.18), at(0.05, y)];
                if i == 0 { p.add(egui::Shape::closed_line(pts, s)); } else { p.add(egui::Shape::line(vec![at(0.05, y), at(0.5, y + 0.18), at(0.95, y)], s)); }
            }
        }
        Icon::Globe => {
            let c = r.center();
            let rad = r.width() * 0.45;
            p.circle_stroke(c, rad, s);
            p.add(egui::Shape::closed_line((0..24).map(|i| { let a = i as f32 / 24.0 * std::f32::consts::TAU; c + vec2(a.cos() * rad * 0.42, a.sin() * rad) }).collect(), s));
            p.line_segment([at(0.05, 0.5), at(0.95, 0.5)], s);
        }
        Icon::Folder => {
            p.add(egui::Shape::closed_line(vec![at(0.05, 0.15), at(0.4, 0.15), at(0.5, 0.3), at(0.95, 0.3), at(0.95, 0.88), at(0.05, 0.88)], s));
        }
    }
}

fn friends_now() -> f64 {
    std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map_or(0.0, |d| d.as_secs_f64())
}

/// Colore fisso per ogni amico, preso dal suo UUID.
fn avatar_color(uuid: &str) -> Color32 {
    let h = uuid.bytes().fold(0u32, |a, b| a.wrapping_mul(31).wrapping_add(b as u32));
    let palette = [Color32::from_gray(58), Color32::from_gray(70), Color32::from_gray(82), Color32::from_gray(64), Color32::from_gray(76), Color32::from_gray(52)];
    palette[h as usize % palette.len()]
}

fn modal_frame() -> egui::Frame {
    egui::Frame::new().fill(PANEL).corner_radius(CornerRadius::same(14)).inner_margin(24).stroke(Stroke::new(1.0, Color32::from_gray(70)))
}

impl eframe::App for Launcher {
    /// Gira anche a finestra ridotta a icona: così può tornare su quando il gioco si chiude.
    fn logic(&mut self, ctx: &egui::Context, _frame: &mut eframe::Frame) {
        self.poll(ctx);
        // la X nasconde soltanto la finestra: il launcher resta collegato agli amici
        if ctx.input(|i| i.viewport().close_requested()) && self.settings.background && !QUITTING.load(Relaxed) {
            ctx.send_viewport_cmd(ViewportCommand::CancelClose);
            ctx.send_viewport_cmd(ViewportCommand::Visible(false));
        } else if ctx.input(|i| i.viewport().close_requested()) {
            crate::tray::remove();
        }
    }

    fn ui(&mut self, root: &mut egui::Ui, _frame: &mut eframe::Frame) {
        let ctx = &root.ctx().clone();
        self.sync_friends();
        fx::debug_shot(ctx);
        egui::CentralPanel::default().frame(egui::Frame::NONE).show(root, |ui| {
            let full = ui.max_rect();
            fx::backdrop(ui, full);
            let side = Rect::from_min_max(full.min, pos2(full.left() + SIDE, full.bottom()));
            let main = Rect::from_min_max(pos2(side.right(), full.top()), full.max);
            ui.scope_builder(UiBuilder::new().max_rect(side), |ui| self.side(ui));
            // la pagina nuova entra da destra e si schiarisce
            let k = fx::ease_out((fx::time(ctx) - self.tab_at) / 0.35);
            let shifted = main.translate(vec2((1.0 - k) * 28.0, 0.0));
            ui.scope_builder(UiBuilder::new().max_rect(shifted), |ui| {
                ui.multiply_opacity(k);
                ui.set_clip_rect(main);
                match self.tab {
                    Tab::Home => self.home(ui),
                    Tab::Versions => self.versions_page(ui),
                    Tab::Servers => self.servers_page(ui),
                    Tab::Friends => self.friends_page(ui),
                    Tab::Settings => self.settings_page(ui),
                }
            });
            self.toasts(ui, main);
        });
        self.login_window(ctx);
        if self.page == Page::Accounts {
            self.accounts_window(ctx);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;


    #[test]
    fn memory_leaves_room_for_windows() {
        assert_eq!(max_memory_gb(16_000), 14);
        assert_eq!(max_memory_gb(3_000), 2);
        let s = Settings::load(std::path::Path::new("non esiste"), 4_000);
        assert_eq!(s.memory_gb, 2);
    }

}
