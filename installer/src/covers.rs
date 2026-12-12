//! Copertine ufficiali delle versioni di Minecraft. Non stanno nel programma: si scaricano dal CDN di minecraft.net
//! (le illustrazioni di ogni aggiornamento) e si tengono in una cartella per le volte dopo.

use crate::net;
use eframe::egui::{self, TextureHandle};
use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::mpsc::{self, Receiver};

const CDN: &str = "https://www.minecraft.net/content/dam/minecraftnet/games/minecraft/";

/// L'illustrazione ufficiale di ogni versione: il nome dell'aggiornamento (drop) a cui appartiene.
fn art_for(version: &str) -> Option<&'static str> {
    Some(match version {
        "26.3" => "game-updates/Minecraft_Wilderness%20Bound_.Net_1170x500.jpg",
        "1.21.11" => "key-art/Mounts_of_mayhem_1920x1080.png",
        // la 1.8 non ha una copertina sua: il Monumento oceanico è arrivato con lei
        "1.8.9" => "key-art/om_header.jpg",
        _ => return None,
    })
}

pub struct Covers {
    rx: Receiver<(String, egui::ColorImage)>,
    ready: HashMap<String, TextureHandle>,
}

impl Covers {
    /// Cerca in sottofondo le copertine di `versions`: prima nella cartella `dir`, poi da Mojang.
    pub fn start(ctx: egui::Context, dir: PathBuf, versions: Vec<&'static str>) -> Self {
        let (tx, rx) = mpsc::channel();
        std::thread::spawn(move || {
            let agent = net::agent();
            for v in versions {
                let file = dir.join(format!("{v}.art"));
                if let Some(img) = std::fs::read(&file).ok().and_then(|b| decode(&b)) {
                    let _ = tx.send((v.to_string(), img));
                    ctx.request_repaint();
                    continue;
                }
                let Some(path) = art_for(v) else { continue };
                let Ok(bytes) = net::get_bytes(&agent, &format!("{CDN}{path}"), 8 * 1024 * 1024) else { continue };
                if let Some(img) = decode(&bytes) {
                    let _ = std::fs::create_dir_all(&dir);
                    let _ = net::write_atomic(&file, &bytes);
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
    let img = image::load_from_memory(bytes).ok()?;
    // basta una copia piccola: le schede sono larghe al massimo qualche centinaio di pixel
    let img = if img.width() > 1000 { img.resize(1000, 1000, image::imageops::FilterType::Triangle) } else { img }.to_rgba8();
    Some(egui::ColorImage::from_rgba_unmultiplied([img.width() as usize, img.height() as usize], img.as_raw()))
}
