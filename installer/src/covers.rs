//! Copertine ufficiali delle versioni di Minecraft. Non stanno nel programma: si scaricano da Mojang,
//! dallo stesso elenco di novità che usa il launcher ufficiale, e si tengono in una cartella per le volte dopo.

use crate::net;
use eframe::egui::{self, TextureHandle};
use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::mpsc::{self, Receiver};

const NOTES: &str = "https://launchercontent.mojang.com/v2/javaPatchNotes.json";
const BASE: &str = "https://launchercontent.mojang.com";

pub struct Covers {
    rx: Receiver<(String, egui::ColorImage)>,
    ready: HashMap<String, TextureHandle>,
}

impl Covers {
    /// Cerca in sottofondo le copertine di `versions`: prima nella cartella `dir`, poi da Mojang.
    pub fn start(ctx: egui::Context, dir: PathBuf, versions: Vec<&'static str>) -> Self {
        let (tx, rx) = mpsc::channel();
        std::thread::spawn(move || {
            let mut missing = Vec::new();
            for v in versions {
                match std::fs::read(dir.join(format!("{v}.jpg"))).ok().and_then(|b| decode(&b)) {
                    Some(img) => {
                        let _ = tx.send((v.to_string(), img));
                    }
                    None => missing.push(v),
                }
            }
            ctx.request_repaint();
            if missing.is_empty() {
                return;
            }
            let agent = net::agent();
            let Ok(notes) = net::get_json(&agent, NOTES) else { return };
            let entries = notes["entries"].as_array().cloned().unwrap_or_default();
            for v in missing {
                let Some(path) = entries.iter().find(|e| e["version"] == v).and_then(|e| e["image"]["url"].as_str()) else { continue };
                // solo immagini dal server di Mojang
                if !path.starts_with("/v2/images/") || path.contains("..") {
                    continue;
                }
                let Ok(bytes) = net::get_bytes(&agent, &format!("{BASE}{path}"), 4 * 1024 * 1024) else { continue };
                if let Some(img) = decode(&bytes) {
                    let _ = std::fs::create_dir_all(&dir);
                    let _ = net::write_atomic(&dir.join(format!("{v}.jpg")), &bytes);
                    let _ = tx.send((v.to_string(), img));
                    ctx.request_repaint();
                }
            }
        });
        Self { rx, ready: HashMap::new() }
    }

    /// La copertina di `version`, se c'è.
    pub fn get(&mut self, ctx: &egui::Context, version: &str) -> Option<TextureHandle> {
        while let Ok((v, img)) = self.rx.try_recv() {
            let tex = ctx.load_texture(format!("cover-{v}"), img, egui::TextureOptions::LINEAR);
            self.ready.insert(v, tex);
        }
        self.ready.get(version).cloned()
    }
}

fn decode(bytes: &[u8]) -> Option<egui::ColorImage> {
    let img = image::load_from_memory(bytes).ok()?.to_rgba8();
    Some(egui::ColorImage::from_rgba_unmultiplied([img.width() as usize, img.height() as usize], img.as_raw()))
}
