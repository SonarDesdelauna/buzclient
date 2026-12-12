//! Facce delle skin (vista da davanti, con il secondo strato del cappello) per account e amici.
//! La skin si chiede a Mojang dal PC: profilo su sessionserver, immagine su textures.minecraft.net.

use crate::net;
use base64::Engine;
use eframe::egui::{self, Color32, CornerRadius, Rect, TextureHandle};
use std::collections::HashMap;
use std::sync::mpsc::{self, Receiver, Sender};

enum Face {
    Loading,
    Ready(TextureHandle),
    Missing,
}

pub struct Faces {
    map: HashMap<String, Face>,
    tx: Sender<(String, Option<egui::ColorImage>)>,
    rx: Receiver<(String, Option<egui::ColorImage>)>,
}

impl Faces {
    pub fn new() -> Self {
        let (tx, rx) = mpsc::channel();
        Self { map: HashMap::new(), tx, rx }
    }

    /// Disegna la faccia di `uuid` in `rect`; finché non c'è (o se non si trova) disegna `fallback`.
    /// Vero se la faccia è stata disegnata.
    pub fn paint(&mut self, ctx: &egui::Context, painter: &egui::Painter, uuid: &str, rect: Rect, radius: f32, tint: Color32) -> bool {
        while let Ok((id, img)) = self.rx.try_recv() {
            let face = match img {
                Some(img) => Face::Ready(ctx.load_texture(format!("face-{id}"), img, egui::TextureOptions::NEAREST)),
                None => Face::Missing,
            };
            self.map.insert(id, face);
        }
        let uuid = uuid.replace('-', "").to_ascii_lowercase();
        if uuid.len() != 32 || !uuid.bytes().all(|b| b.is_ascii_hexdigit()) {
            return false;
        }
        match self.map.get(&uuid) {
            Some(Face::Ready(tex)) => {
                let uv = Rect::from_min_max(egui::pos2(0.0, 0.0), egui::pos2(1.0, 1.0));
                let mut mesh = egui::Mesh::with_texture(tex.id());
                mesh.add_rect_with_uv(rect, uv, tint);
                if radius <= 0.0 {
                    painter.add(mesh);
                } else {
                    // angoli arrotondati: l'immagine come riempimento di una forma
                    let shape = egui::epaint::RectShape::filled(rect, CornerRadius::same(radius as u8), tint)
                        .with_texture(tex.id(), uv);
                    painter.add(shape);
                }
                true
            }
            Some(_) => false,
            None => {
                self.map.insert(uuid.clone(), Face::Loading);
                let (tx, ctx) = (self.tx.clone(), ctx.clone());
                std::thread::spawn(move || {
                    let img = fetch(&uuid).ok();
                    let _ = tx.send((uuid, img));
                    ctx.request_repaint();
                });
                false
            }
        }
    }
}

fn fetch(uuid: &str) -> Result<egui::ColorImage, String> {
    let agent = net::agent();
    let profile = net::get_json(&agent, &format!("https://sessionserver.mojang.com/session/minecraft/profile/{uuid}"))?;
    let value = profile["properties"].as_array().and_then(|p| p.iter().find(|p| p["name"] == "textures"))
        .and_then(|p| p["value"].as_str()).ok_or("nessuna skin")?;
    let raw = base64::engine::general_purpose::STANDARD.decode(value).map_err(|e| e.to_string())?;
    let textures: serde_json::Value = serde_json::from_slice(&raw).map_err(|e| e.to_string())?;
    let url = textures["textures"]["SKIN"]["url"].as_str().ok_or("nessuna skin")?;
    // solo il server delle skin di Mojang
    let url = url.replacen("http://", "https://", 1);
    if !url.starts_with("https://textures.minecraft.net/texture/") {
        return Err("indirizzo della skin inatteso".into());
    }
    let png = net::get_bytes(&agent, &url, 512 * 1024)?;
    face(&png)
}

/// Faccia 8×8 di una skin, con sopra lo strato del cappello (dove non è trasparente).
fn face(png: &[u8]) -> Result<egui::ColorImage, String> {
    let skin = image::load_from_memory_with_format(png, image::ImageFormat::Png).map_err(|e| e.to_string())?.to_rgba8();
    let unit = skin.width() / 64;
    if unit == 0 || skin.height() < 16 * unit {
        return Err("skin non valida".into());
    }
    let mut px = Vec::with_capacity(64 * 4);
    for y in 0..8 {
        for x in 0..8 {
            let base = skin.get_pixel((8 + x) * unit, (8 + y) * unit).0;
            let hat = skin.get_pixel((40 + x) * unit, (8 + y) * unit).0;
            let a = hat[3] as f32 / 255.0;
            for c in 0..3 {
                px.push((base[c] as f32 * (1.0 - a) + hat[c] as f32 * a).round() as u8);
            }
            px.push(255);
        }
    }
    Ok(egui::ColorImage::from_rgba_unmultiplied([8, 8], &px))
}

#[cfg(test)]
mod tests {
    #[test]
    fn hat_covers_the_face() {
        let mut skin = image::RgbaImage::new(64, 64);
        for y in 8..16 {
            for x in 8..16 {
                skin.put_pixel(x, y, image::Rgba([10, 20, 30, 255]));
            }
        }
        skin.put_pixel(40, 8, image::Rgba([200, 0, 0, 255]));
        let mut png = Vec::new();
        image::DynamicImage::ImageRgba8(skin).write_to(&mut std::io::Cursor::new(&mut png), image::ImageFormat::Png).unwrap();
        let face = super::face(&png).unwrap();
        assert_eq!(face.pixels[0], eframe::egui::Color32::from_rgb(200, 0, 0));
        assert_eq!(face.pixels[1], eframe::egui::Color32::from_rgb(10, 20, 30));
    }
}

#[cfg(test)]
mod online {
    /// Rete vera: `cargo test -- --ignored`.
    #[test]
    #[ignore]
    fn fetches_a_real_face() {
        let face = super::fetch("069a79f444e94726a5befca90e38aaf5").unwrap();
        assert_eq!(face.size, [8, 8]);
    }
}
