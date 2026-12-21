//! BuzClient: un solo exe che fa da installer e, una volta installato, da launcher (`--app`).
#![windows_subsystem = "windows"]

#[macro_use]
mod i18n;
mod app;
mod auth;
mod covers;
mod faces;
mod friends;
mod fx;
mod game;
mod install;
mod launcher;
mod net;
mod servers;
mod shared;
mod tray;
mod skin3d;
mod update;
mod win;

use eframe::egui::{self, Align2, Color32, CornerRadius, FontId, Rect, RichText, Sense, Stroke, Vec2, pos2, vec2};
use install::Progress;
use std::path::PathBuf;
use std::sync::mpsc::{self, Receiver};

const ACCENT: Color32 = Color32::from_rgb(236, 236, 238);
const ACCENT_DARK: Color32 = Color32::from_rgb(150, 150, 156);
const BG: Color32 = Color32::from_rgb(12, 12, 13);
const PANEL: Color32 = Color32::from_rgb(24, 24, 26);
const MUTED: Color32 = Color32::from_rgb(150, 150, 156);
const ERROR: Color32 = Color32::from_rgb(255, 99, 99);
const OK: Color32 = Color32::from_rgb(110, 231, 140);

static LOGO_PNG: &[u8] = include_bytes!("../../branding/logo-256.png");
static INTER: &[u8] = include_bytes!("../../client/src/main/resources/assets/buzclient/font/inter.ttf");

fn decode_png(bytes: &[u8]) -> (Vec<u8>, u32, u32) {
    let img = image::load_from_memory_with_format(bytes, image::ImageFormat::Png)
        .expect("logo incorporato non valido")
        .into_rgba8();
    let (w, h) = img.dimensions();
    (img.into_raw(), w, h)
}

/// Modalità senza interfaccia, per test e CI:
/// `buzclient-installer.exe --headless install|uninstall <cartella .minecraft> [cartella di prova per app e icone]`
/// Esito scritto su `<cartella>/buzclient-installer.log`, codice di uscita 0 = successo.
fn headless(args: &[String]) -> Option<i32> {
    if args.get(1).map(String::as_str) != Some("--headless") {
        return None;
    }
    let (Some(action), Some(dir)) = (args.get(2), args.get(3)) else {
        return Some(2);
    };
    let dir = PathBuf::from(dir);
    let target = args.get(4).map(|root| app::Target::test(&PathBuf::from(root)));
    let log = std::cell::RefCell::new(String::new());
    let report = |f: f32, m: &str| log.borrow_mut().push_str(&format!("[{:>3.0}%] {m}\n", f * 100.0));
    let result = match action.as_str() {
        "install" => install::install(&dir, true, target.as_ref(), &report),
        "uninstall" => install::uninstall(&dir, target.as_ref(), &report),
        _ => Err(format!("azione sconosciuta: {action}")),
    };
    let (code, last) = match result {
        Ok(m) => (0, format!("OK: {m}")),
        Err(e) => (1, format!("ERRORE: {e}")),
    };
    let text = format!("{}{last}\n", log.borrow());
    let _ = std::fs::create_dir_all(&dir);
    let _ = std::fs::write(dir.join("buzclient-installer.log"), text);
    Some(code)
}

fn main() -> eframe::Result {
    let args: Vec<String> = std::env::args().collect();
    if let Some(code) = headless(&args) {
        std::process::exit(code);
    }
    i18n::apply("it");
    if args.get(1).map(String::as_str) == Some("--self-update") {
        std::process::exit(update::finish(&args));
    }
    // l'app dello Store non ha installer: si apre direttamente il launcher
    let mode = if win::packaged() && args.len() < 2 { Some("--app") } else { args.get(1).map(String::as_str) };
    let mc_dir = match mode {
        Some("--app" | "--uninstall") => args.get(2).map(PathBuf::from),
        _ => None,
    }
    .unwrap_or_else(install::default_minecraft_dir);
    if mode != Some("--app") {
        let viewport = egui::ViewportBuilder::default().with_title("BuzClient Installer").with_inner_size([600.0, 640.0]);
        return run("BuzClient Installer", viewport, |cc| Box::new(App::new(cc, mc_dir)));
    }
    let target = args.get(3).map_or_else(app::Target::user, |root| app::Target::test(&PathBuf::from(root)));
    if !win::single_instance(launcher::TITLE, target.test_root.is_some()) {
        return Ok(());
    }
    let viewport = egui::ViewportBuilder::default().with_title(launcher::TITLE).with_inner_size(launcher::SIZE);
    run(launcher::TITLE, viewport, |cc| Box::new(launcher::Launcher::new(cc, mc_dir, target)))
}

/// La lingua scelta nell'installer vale anche per il launcher.
fn remember_language(code: &str) {
    let file = app::Target::user().data.join("launcher.json");
    let mut v: serde_json::Value = std::fs::read(&file).ok().and_then(|b| serde_json::from_slice(&b).ok()).unwrap_or_else(|| serde_json::json!({}));
    if let Some(o) = v.as_object_mut() {
        o.insert("language".into(), code.into());
        let _ = std::fs::create_dir_all(app::Target::user().data);
        let _ = net::write_atomic(&file, v.to_string().as_bytes());
    }
}

fn run(name: &str, viewport: egui::ViewportBuilder, app: impl FnOnce(&eframe::CreationContext<'_>) -> Box<dyn eframe::App>) -> eframe::Result {
    let (rgba, width, height) = decode_png(LOGO_PNG);
    let viewport = if std::env::var_os("BUZ_DEBUG_SHOT").is_some() { viewport.with_position([-4000.0, -4000.0]).with_taskbar(false) } else { viewport };
    let options = eframe::NativeOptions {
        viewport: viewport.with_resizable(false).with_maximize_button(false).with_icon(egui::IconData { rgba, width, height }),
        centered: std::env::var_os("BUZ_DEBUG_SHOT").is_none(),
        ..Default::default()
    };
    eframe::run_native(name, options, Box::new(|cc| Ok(app(cc))))
}

/// Colori e carattere comuni alle due finestre; restituisce il logo.
fn style(ctx: &egui::Context) -> egui::TextureHandle {
    let mut fonts = egui::FontDefinitions::default();
    fonts.font_data.insert("inter".into(), std::sync::Arc::new(egui::FontData::from_static(INTER)));
    fonts.families.entry(egui::FontFamily::Proportional).or_default().insert(0, "inter".into());
    ctx.set_fonts(fonts);
    let mut visuals = egui::Visuals::dark();
    visuals.panel_fill = BG;
    visuals.window_fill = BG;
    visuals.extreme_bg_color = PANEL;
    visuals.selection.bg_fill = ACCENT_DARK;
    visuals.selection.stroke = Stroke::new(1.0, ACCENT);
    visuals.hyperlink_color = ACCENT;
    visuals.slider_trailing_fill = true;
    let w = &mut visuals.widgets;
    for (state, gray) in [(&mut w.inactive, 0), (&mut w.hovered, 16), (&mut w.active, 28)] {
        state.weak_bg_fill = Color32::from_gray(46 + gray);
        state.bg_fill = state.weak_bg_fill;
    }
    visuals.widgets.inactive.corner_radius = CornerRadius::same(8);
    visuals.widgets.hovered.corner_radius = CornerRadius::same(8);
    visuals.widgets.active.corner_radius = CornerRadius::same(8);
    ctx.set_theme(egui::Theme::Dark);
    ctx.set_visuals_of(egui::Theme::Dark, visuals);
    ctx.all_styles_mut(|s| {
        s.spacing.item_spacing = Vec2::new(8.0, 8.0);
        s.spacing.button_padding = Vec2::new(14.0, 7.0);
        for f in [egui::TextStyle::Body, egui::TextStyle::Button] {
            s.text_styles.insert(f, egui::FontId::proportional(14.0));
        }
        s.text_styles.insert(egui::TextStyle::Small, egui::FontId::proportional(12.0));
    });
    let (rgba, w, h) = decode_png(LOGO_PNG);
    let image = egui::ColorImage::from_rgba_unmultiplied([w as usize, h as usize], &rgba);
    ctx.load_texture("logo", image, egui::TextureOptions::LINEAR)
}

enum State {
    Idle,
    Working { fraction: f32, message: String, rx: Receiver<Progress> },
    Finished { ok: bool, message: String },
}

struct App {
    logo: egui::TextureHandle,
    mc_dir: String,
    create_profile: bool,
    create_app: bool,
    state: State,
    /// Riquadro con cartella e caselle, aperto con "Opzioni".
    options: bool,
    /// Quando è finita l'installazione (per spunta, coriandoli o scossone).
    finished_at: f32,
}

impl App {
    fn new(cc: &eframe::CreationContext<'_>, mc_dir: PathBuf) -> Self {
        Self {
            logo: style(&cc.egui_ctx),
            // serve solo a chi usa anche il launcher ufficiale
            create_profile: app::official_launcher_installed() || install::has_profile(&mc_dir),
            mc_dir: mc_dir.to_string_lossy().into_owned(),
            create_app: true,
            state: State::Idle,
            options: std::env::var("BUZ_DEBUG_INSTALLER").is_ok_and(|v| v == "options"),
            finished_at: 0.0,
        }
        .debug_state()
    }

    fn start(&mut self, uninstall: bool, ctx: &egui::Context) {
        let (tx, rx) = mpsc::channel();
        let dir = PathBuf::from(self.mc_dir.trim());
        let create_profile = self.create_profile;
        let create_app = self.create_app;
        let repaint = ctx.clone();
        std::thread::spawn(move || {
            let report = |fraction: f32, message: &str| {
                let _ = tx.send(Progress::Step { fraction, message: message.to_string() });
                repaint.request_repaint();
            };
            let target = app::Target::user();
            let result = if uninstall {
                install::uninstall(&dir, Some(&target), &report)
            } else {
                install::install(&dir, create_profile, create_app.then_some(&target), &report)
            };
            let _ = tx.send(match result {
                Ok(msg) => Progress::Done(msg),
                Err(err) => Progress::Failed(err),
            });
            repaint.request_repaint();
        });
        self.state = State::Working { fraction: 0.0, message: l!("Avvio…", "Starting…").into(), rx };
    }

    /// Solo per le prove: `BUZ_DEBUG_INSTALLER=working|done|error` mostra quello stato senza installare niente.
    fn debug_state(mut self) -> Self {
        let state = std::env::var("BUZ_DEBUG_INSTALLER").unwrap_or_default();
        self.state = match state.as_str() {
            "working" => State::Working { fraction: 0.62, message: "Scarico Fabric Loader…".into(), rx: mpsc::channel().1 },
            "done" => State::Finished { ok: true, message: "BuzClient installato.\nLo trovi sul desktop e nel menu Start.".into() },
            "error" => State::Finished { ok: false, message: "download di https://meta.fabricmc.net fallito".into() },
            _ => return self,
        };
        self
    }

    /// Passa dall'installer al launcher.
    fn open(&mut self, ctx: &egui::Context) {
        let installed = app::Target::user().exe();
        let exe = if self.create_app && installed.is_file() { Ok(installed) } else { std::env::current_exe() };
        let opened = exe.and_then(|exe| std::process::Command::new(exe).arg("--app").arg(self.mc_dir.trim()).spawn());
        match opened {
            Ok(_) => ctx.send_viewport_cmd(egui::ViewportCommand::Close),
            Err(e) => self.state = State::Finished { ok: false, message: lf!("impossibile aprire BuzClient: {e}", "can't open BuzClient: {e}") },
        }
    }

    fn poll(&mut self, ctx: &egui::Context) {
        let mut next = None;
        if let State::Working { fraction, message, rx } = &mut self.state {
            while let Ok(p) = rx.try_recv() {
                match p {
                    Progress::Step { fraction: f, message: m } => {
                        *fraction = f;
                        *message = m;
                    }
                    Progress::Done(m) => next = Some(State::Finished { ok: true, message: m }),
                    Progress::Failed(m) => next = Some(State::Finished { ok: false, message: m }),
                }
            }
        }
        if let Some(s) = next {
            self.state = s;
            self.finished_at = fx::time(ctx);
        }
    }
}

fn primary_button(ui: &mut egui::Ui, text: &str, enabled: bool) -> egui::Response {
    let button = egui::Button::new(RichText::new(text).strong().size(16.0).color(BG))
        .fill(if enabled { ACCENT } else { Color32::from_gray(80) })
        .corner_radius(CornerRadius::same(8))
        .min_size(Vec2::new(200.0, 40.0));
    ui.add_enabled(enabled, button)
}

impl eframe::App for App {
    fn ui(&mut self, root: &mut egui::Ui, _frame: &mut eframe::Frame) {
        let ctx = &root.ctx().clone();
        self.poll(ctx);
        let working = matches!(self.state, State::Working { .. });
        let t = fx::time(ctx);
        let since = t - self.finished_at;

        egui::CentralPanel::default().frame(egui::Frame::NONE).show(root, |ui| {
            let full = ui.max_rect();
            fx::backdrop(ui, full);
            let p = ui.painter().clone();
            let cx = full.center().x;
            let id = egui::Id::unique("installer");
            fx::debug_shot(ctx);

            // in cima: il logo, o l'anello mentre installa, o la spunta alla fine
            let logo_at = pos2(cx, full.top() + 104.0);
            match &self.state {
                State::Working { fraction, .. } => {
                    fx::floating_logo(ui, &self.logo, logo_at, 84.0, 1.0);
                    fx::ring(&p, logo_at, 62.0, t, Some(*fraction));
                }
                State::Finished { ok: true, .. } => {
                    fx::check(&p, logo_at, 46.0, since / 0.9);
                    fx::confetti(&p, logo_at, since);
                }
                _ => fx::floating_logo(ui, &self.logo, logo_at, 110.0, fx::appear(ctx, id.with("logo"), 0.0)),
            }
            let k = fx::appear(ctx, id.with("title"), 0.12);
            fx::rising_text(&p, pos2(cx, full.top() + 196.0), Align2::CENTER_CENTER, "BuzClient", FontId::proportional(36.0), Color32::WHITE, k);
            let k = fx::appear(ctx, id.with("version"), 0.22);
            let version = lf!("Versione {} · Fabric {}", "Version {} · Fabric {}", install::MOD_VERSION, install::LOADER_VERSION);
            fx::rising_text(&p, pos2(cx, full.top() + 228.0), Align2::CENTER_CENTER, &version, FontId::proportional(14.0), MUTED, k);
            fx::chips(ui, pos2(cx, full.top() + 266.0), &[("Minecraft 26.3 · 1.21.11 · 1.8.9", ACCENT), (l!("Cosmetici gratis", "Free cosmetics"), fx::VIOLET), (l!("Amici e chat", "Friends and chat"), OK)], id.with("chips"), 0.32);

            let installed = install::is_installed(&PathBuf::from(self.mc_dir.trim()));
            let mut y = full.top() + 316.0;
            match &self.state {
                State::Working { fraction, message, .. } => {
                    let bar = Rect::from_center_size(pos2(cx, y + 20.0), vec2(420.0, 12.0));
                    fx::progress(ui, bar, id.with("bar"), *fraction);
                    p.text(pos2(cx, y + 46.0), Align2::CENTER_CENTER, message, FontId::proportional(14.0), Color32::WHITE.gamma_multiply(0.85));
                    p.text(pos2(cx, y + 70.0), Align2::CENTER_CENTER, format!("{:.0}%", fraction * 100.0), FontId::proportional(13.0), MUTED);
                    return;
                }
                State::Finished { ok, message } => {
                    let dx = if *ok { 0.0 } else { fx::shake(since) };
                    let k = fx::ease_out(since / 0.5);
                    let color = if *ok { Color32::WHITE } else { ERROR };
                    for (i, line) in message.lines().enumerate() {
                        fx::rising_text(&p, pos2(cx + dx, y + 8.0 + i as f32 * 20.0), Align2::CENTER_CENTER, line, FontId::proportional(15.0), color, k);
                    }
                    y += 22.0 * message.lines().count() as f32 + 12.0;
                }
                State::Idle => {}
            }

            let big = Rect::from_center_size(pos2(cx, y + 28.0), vec2(280.0, 54.0));
            let done = matches!(self.state, State::Finished { ok: true, .. });
            if installed && done {
                if fx::button(ui, big, id.with("open"), l!("Apri BuzClient", "Open BuzClient"), 19.0, fx::Kind::Primary, true).clicked() {
                    self.open(ctx);
                }
                return;
            }
            let label = match (&self.state, installed) {
                (State::Finished { ok: false, .. }, _) => l!("Riprova", "Try again"),
                (_, true) => l!("Aggiorna BuzClient", "Update BuzClient"),
                _ => l!("Installa BuzClient", "Install BuzClient"),
            };
            if fx::button(ui, big, id.with("install"), label, 19.0, fx::Kind::Primary, !working).clicked() {
                self.start(false, ctx);
            }
            y = big.bottom() + 12.0;

            // "Opzioni" apre un riquadro che si srotola
            let toggle = Rect::from_center_size(pos2(cx, y + 10.0), vec2(150.0, 22.0));
            let r = ui.interact(toggle, id.with("opt"), Sense::click());
            let open = ctx.animate_bool_with_time(id.with("opt-open"), self.options, 0.25);
            let ink = if r.hovered() { Color32::WHITE } else { MUTED };
            p.text(toggle.center() - vec2(6.0, 0.0), Align2::CENTER_CENTER, l!("Opzioni", "Options"), FontId::proportional(14.0), ink);
            let a = std::f32::consts::FRAC_PI_2 * open;
            let c = toggle.center() + vec2(30.0, 0.0);
            let arm = |angle: f32| c + vec2(angle.cos(), angle.sin()) * 5.0;
            p.line_segment([arm(a + 2.36), c + vec2(a.cos(), a.sin()) * 0.0], Stroke::new(1.6, ink));
            p.line_segment([arm(a - 2.36), c], Stroke::new(1.6, ink));
            if r.clicked() {
                self.options = !self.options;
            }
            y = toggle.bottom() + 6.0;
            if open > 0.01 {
                let h = 150.0 * open;
                let card = Rect::from_min_size(pos2(full.left() + 36.0, y), vec2(full.width() - 72.0, h));
                p.rect_filled(card, 12.0, PANEL.gamma_multiply(0.92));
                p.rect_stroke(card, 12.0, Stroke::new(1.0, Color32::from_white_alpha(22)), egui::StrokeKind::Inside);
                let mut child = ui.new_child(egui::UiBuilder::new().max_rect(card.shrink(14.0)));
                child.set_clip_rect(card);
                child.multiply_opacity(open);
                child.label(RichText::new(l!("Cartella di Minecraft", "Minecraft folder")).strong());
                child.horizontal(|ui| {
                    ui.add(egui::TextEdit::singleline(&mut self.mc_dir).desired_width(ui.available_width() - 90.0));
                    if ui.button(l!("Sfoglia…", "Browse…")).clicked()
                        && let Some(dir) = rfd::FileDialog::new().set_directory(&self.mc_dir).pick_folder()
                    {
                        self.mc_dir = dir.to_string_lossy().into_owned();
                    }
                });
                child.checkbox(&mut self.create_app, l!("App BuzClient con le icone sul desktop e nel menu Start", "BuzClient app with desktop and Start menu icons"));
                child.checkbox(&mut self.create_profile, l!("Aggiungi BuzClient anche al launcher ufficiale di Minecraft", "Also add BuzClient to the official Minecraft launcher"));
                child.label(RichText::new(l!("Mondi e impostazioni di BuzClient vanno in .minecraft\\buzclient: il resto non si tocca.", "BuzClient worlds and settings go in .minecraft\\buzclient: nothing else is touched.")).small().color(MUTED));
                y = card.bottom() + 8.0;
            }
            if installed && !working {
                let un = Rect::from_center_size(pos2(cx, y + 12.0), vec2(120.0, 22.0));
                let r = ui.interact(un, id.with("uninstall"), Sense::click());
                p.text(un.center(), Align2::CENTER_CENTER, l!("Disinstalla", "Uninstall"), FontId::proportional(13.0), if r.hovered() { ERROR } else { MUTED.gamma_multiply(0.8) });
                if r.clicked() {
                    self.start(true, ctx);
                }
            }
            // lingua: IT · EN in alto a destra
            for (i, (code, english)) in [("IT", false), ("EN", true)].into_iter().enumerate() {
                let cell = Rect::from_center_size(pos2(full.right() - 52.0 + i as f32 * 28.0, full.top() + 20.0), vec2(26.0, 20.0));
                let r = ui.interact(cell, id.with(("lang", i)), Sense::click());
                let on = crate::i18n::it() != english;
                let ink = if on { Color32::WHITE } else if r.hovered() { MUTED } else { MUTED.gamma_multiply(0.6) };
                p.text(cell.center(), Align2::CENTER_CENTER, code, FontId::proportional(13.0), ink);
                if r.clicked() {
                    crate::i18n::set_english(english);
                    remember_language(if english { "en" } else { "it" });
                }
            }
            p.text(pos2(cx, full.bottom() - 16.0), Align2::CENTER_CENTER, l!("BuzClient non è affiliato a Mojang Studios o Microsoft.", "BuzClient is not affiliated with Mojang Studios or Microsoft."), FontId::proportional(12.0), MUTED.gamma_multiply(0.8));
        });
    }
}
