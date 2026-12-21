//! Elenco dei server BuzClient (candidati dal sito e approvati), con loghi e banner scaricati in sottofondo.

use crate::net;
use eframe::egui::{self, TextureHandle};
use serde_json::Value;
use std::collections::HashMap;
use std::sync::mpsc::{self, Receiver, Sender};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

const BASE_URL: &str = "https://buzclient-sync.windowshot-exe.workers.dev";

/// Indirizzo del server; solo per le prove si può puntare a quello locale con `BUZ_DEBUG_SERVERS`.
fn base() -> String {
    std::env::var("BUZ_DEBUG_SERVERS").unwrap_or_else(|_| BASE_URL.to_string())
}
pub const CANDIDATE_PAGE: &str = "https://sonardesdelauna.github.io/buzclient/candidate/";

#[derive(Clone, Debug, PartialEq)]
pub struct Entry {
    pub id: String,
    pub name: String,
    pub ip: String,
    pub versions: Vec<String>,
    pub modes: Vec<String>,
    pub description: String,
    pub banner: bool,
}

/// Nome da mostrare per una modalità dell'elenco.
pub fn mode_name(m: &str) -> &str {
    match m {
        "survival" => "Survival",
        "bedwars" => "Bedwars",
        "skywars" => "Skywars",
        "pvp" => "PvP",
        "practice" => "Practice",
        "kitpvp" => "KitPvP",
        "uhc" => "UHC",
        "prison" => "Prison",
        "skyblock" => "Skyblock",
        "factions" => "Factions",
        "lifesteal" => "Lifesteal",
        "roleplay" => "Roleplay",
        "minigames" => crate::l!("Minigiochi", "Minigames"),
        "creative" => "Creative",
        _ => crate::l!("Altro", "Other"),
    }
}

pub fn parse(v: &Value) -> Vec<Entry> {
    let strings = |x: &Value| x.as_array().map(|a| a.iter().filter_map(|s| s.as_str().map(str::to_string)).collect()).unwrap_or_default();
    v["servers"]
        .as_array()
        .map(|a| {
            a.iter()
                .filter_map(|s| {
                    let id = s["id"].as_str()?;
                    // l'id finisce in un indirizzo: solo esadecimale
                    if id.is_empty() || !id.chars().all(|c| c.is_ascii_hexdigit()) {
                        return None;
                    }
                    Some(Entry {
                        id: id.to_string(),
                        name: s["name"].as_str()?.to_string(),
                        ip: s["ip"].as_str()?.to_string(),
                        versions: strings(&s["versions"]),
                        modes: strings(&s["modes"]),
                        description: s["description"].as_str().unwrap_or_default().to_string(),
                        banner: s["banner"].as_bool().unwrap_or(false),
                    })
                })
                .collect()
        })
        .unwrap_or_default()
}

/// Vero se il server va bene per la ricerca, la versione e la modalità scelte.
pub fn matches(e: &Entry, search: &str, version: Option<&str>, mode: Option<&str>) -> bool {
    let q = search.trim().to_lowercase();
    (q.is_empty() || e.name.to_lowercase().contains(&q) || e.ip.contains(&q) || e.modes.iter().any(|m| mode_name(m).to_lowercase().contains(&q)))
        && version.is_none_or(|v| e.versions.iter().any(|x| x == v))
        && mode.is_none_or(|m| e.modes.iter().any(|x| x == m))
}

pub enum List {
    Loading,
    Ready(Vec<Entry>),
    Failed(String),
}

pub struct Directory {
    list: Arc<Mutex<(List, Option<Instant>)>>,
    images: HashMap<String, Option<TextureHandle>>,
    tx: Sender<(String, egui::ColorImage)>,
    rx: Receiver<(String, egui::ColorImage)>,
}

impl Default for Directory {
    fn default() -> Self {
        let (tx, rx) = mpsc::channel();
        Self { list: Arc::new(Mutex::new((List::Loading, None))), images: HashMap::new(), tx, rx }
    }
}

impl Directory {
    /// L'elenco, chiesto al server la prima volta e poi ogni 5 minuti.
    pub fn list(&self, ctx: &egui::Context) -> std::sync::MutexGuard<'_, (List, Option<Instant>)> {
        let mut g = self.list.lock().unwrap();
        if g.1.is_none_or(|t| t.elapsed() > Duration::from_secs(300)) {
            g.1 = Some(Instant::now());
            let (shared, ctx) = (self.list.clone(), ctx.clone());
            std::thread::spawn(move || {
                let r = net::get_json(&net::agent(), &format!("{}/servers", base()));
                let mut g = shared.lock().unwrap();
                g.0 = match r {
                    Ok(v) => List::Ready(parse(&v)),
                    Err(e) => match std::mem::replace(&mut g.0, List::Loading) {
                        // si tiene l'elenco vecchio se c'era
                        List::Ready(old) => List::Ready(old),
                        _ => List::Failed(e),
                    },
                };
                ctx.request_repaint();
            });
        }
        g
    }

    pub fn refresh(&self) {
        self.list.lock().unwrap().1 = None;
    }

    /// Logo o banner di un server, scaricato e decodificato in sottofondo la prima volta.
    pub fn image(&mut self, ctx: &egui::Context, id: &str, which: &str) -> Option<TextureHandle> {
        while let Ok((key, img)) = self.rx.try_recv() {
            let tex = ctx.load_texture(format!("server-{key}"), img, egui::TextureOptions::LINEAR);
            self.images.insert(key, Some(tex));
        }
        let key = format!("{id}-{which}");
        if let Some(t) = self.images.get(&key) {
            return t.clone();
        }
        self.images.insert(key.clone(), None);
        let (tx, ctx, url) = (self.tx.clone(), ctx.clone(), format!("{}/servers/{id}/{which}", base()));
        std::thread::spawn(move || {
            let Ok(bytes) = net::get_bytes(&net::agent(), &url, 4 * 1024 * 1024) else { return };
            let Ok(img) = image::load_from_memory(&bytes) else { return };
            let img = if img.width() > 900 { img.resize(900, 900, image::imageops::FilterType::Triangle) } else { img }.to_rgba8();
            let _ = tx.send((key, egui::ColorImage::from_rgba_unmultiplied([img.width() as usize, img.height() as usize], img.as_raw())));
            ctx.request_repaint();
        });
        None
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn parses_and_filters() {
        let v = json!({"servers": [
            {"id": "ab12", "name": "CoralMC", "ip": "play.coralmc.it", "versions": ["1.8.9"], "modes": ["bedwars", "prison"], "description": "", "banner": true},
            {"id": "../x", "name": "Bad", "ip": "x.net", "versions": [], "modes": []},
        ]});
        let list = parse(&v);
        assert_eq!(list.len(), 1);
        let e = &list[0];
        assert!(matches(e, "coral", None, None));
        assert!(matches(e, "", Some("1.8.9"), Some("bedwars")));
        assert!(!matches(e, "", Some("26.3"), None));
        assert!(!matches(e, "", None, Some("survival")));
        assert!(matches(e, "PRISON", None, None));
    }
}
