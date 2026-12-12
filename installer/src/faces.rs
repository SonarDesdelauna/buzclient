//! Facce delle skin (vista da davanti, con il secondo strato del cappello) per account e amici.
//! La skin si chiede a Mojang dal PC: profilo su sessionserver, immagine su textures.minecraft.net.

use crate::net;
use base64::Engine;
use eframe::egui::{self, Color32, CornerRadius, Rect, TextureHandle};
use std::collections::HashMap;
use std::sync::mpsc::{self, Receiver, Sender};

/// La skin intera, per il modello 3D.
#[derive(Clone)]
pub struct Skin {
    pub texture: TextureHandle,
    pub slim: bool,
    /// Skin vecchia 64×32: senza braccio e gamba sinistri e senza strati esterni del corpo.
    pub old: bool,
}

enum Face {
    Loading,
    /// Faccia, figura intera vista da davanti e skin completa (con braccia sottili o no).
    Ready(TextureHandle, TextureHandle, Skin),
    Missing,
}

pub struct Faces {
    map: HashMap<String, Face>,
    tx: Sender<(String, Option<(egui::ColorImage, egui::ColorImage, egui::ColorImage, bool)>)>,
    rx: Receiver<(String, Option<(egui::ColorImage, egui::ColorImage, egui::ColorImage, bool)>)>,
}

impl Faces {
    pub fn new() -> Self {
        let (tx, rx) = mpsc::channel();
        Self { map: HashMap::new(), tx, rx }
    }

    /// Disegna la faccia di `uuid` in `rect`; finché non c'è (o se non si trova) disegna `fallback`.
    /// Vero se la faccia è stata disegnata.
    pub fn paint(&mut self, ctx: &egui::Context, painter: &egui::Painter, uuid: &str, rect: Rect, radius: f32, tint: Color32) -> bool {
        let Some(tex) = self.texture(ctx, uuid, false) else { return false };
        {
            {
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
        }
    }

    /// Skin intera di `uuid` per il modello 3D, se è già arrivata.
    pub fn skin(&mut self, ctx: &egui::Context, uuid: &str) -> Option<Skin> {
        let _ = self.texture(ctx, uuid, false)?;
        let uuid = uuid.replace('-', "").to_ascii_lowercase();
        match self.map.get(&uuid) {
            Some(Face::Ready(_, _, skin)) => Some(skin.clone()),
            _ => None,
        }
    }

    fn texture(&mut self, ctx: &egui::Context, uuid: &str, body: bool) -> Option<TextureHandle> {
        while let Ok((id, img)) = self.rx.try_recv() {
            let face = match img {
                Some((face, whole, skin, slim)) => {
                    let old = skin.size[1] * 2 == skin.size[0];
                    Face::Ready(
                        ctx.load_texture(format!("face-{id}"), face, egui::TextureOptions::NEAREST),
                        ctx.load_texture(format!("body-{id}"), whole, egui::TextureOptions::NEAREST),
                        Skin { texture: ctx.load_texture(format!("skin-{id}"), skin, egui::TextureOptions::NEAREST), slim, old },
                    )
                }
                None => Face::Missing,
            };
            self.map.insert(id, face);
        }
        let uuid = uuid.replace('-', "").to_ascii_lowercase();
        if uuid.len() != 32 || !uuid.bytes().all(|b| b.is_ascii_hexdigit()) {
            return None;
        }
        match self.map.get(&uuid) {
            Some(Face::Ready(face, whole, _)) => Some(if body { whole.clone() } else { face.clone() }),
            Some(_) => None,
            None => {
                self.map.insert(uuid.clone(), Face::Loading);
                let (tx, ctx) = (self.tx.clone(), ctx.clone());
                std::thread::spawn(move || {
                    let img = fetch(&uuid).ok();
                    let _ = tx.send((uuid, img));
                    ctx.request_repaint();
                });
                None
            }
        }
    }
}

fn fetch(uuid: &str) -> Result<(egui::ColorImage, egui::ColorImage, egui::ColorImage, bool), String> {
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
    let slim = textures["textures"]["SKIN"]["metadata"]["model"] == "slim";
    let png = net::get_bytes(&agent, &url, 512 * 1024)?;
    let full = image::load_from_memory_with_format(&png, image::ImageFormat::Png).map_err(|e| e.to_string())?.to_rgba8();
    let mut full = image::imageops::resize(&full, 64, if full.height() * 2 == full.width() { 32 } else { 64 }, image::imageops::FilterType::Nearest);
    // come in Minecraft: uno strato del cappello tutto pieno nelle skin vecchie non si disegna
    if !hat_layer(&full, 1) {
        for y in 0..16 {
            for x in 32..64 {
                full.get_pixel_mut(x, y).0[3] = 0;
            }
        }
    }
    let skin = egui::ColorImage::from_rgba_unmultiplied([64, full.height() as usize], full.as_raw());
    Ok((face(&png)?, body(&png, slim)?, skin, slim))
}

/// Come fa Minecraft con le skin vecchie: se lo strato del cappello è tutto pieno (spesso nero), non si disegna.
fn hat_layer(skin: &image::RgbaImage, unit: u32) -> bool {
    if skin.height() >= 64 * unit {
        return true;
    }
    (0..16 * unit).any(|y| (32 * unit..64 * unit).any(|x| skin.get_pixel(x, y).0[3] < 255))
}

/// Il giocatore intero visto da davanti, 16×32, con gli strati esterni sopra quelli interni.
/// Le skin vecchie (64×32) non hanno braccio e gamba sinistri: si usano quelli destri specchiati.
fn body(png: &[u8], slim: bool) -> Result<egui::ColorImage, String> {
    let skin = image::load_from_memory_with_format(png, image::ImageFormat::Png).map_err(|e| e.to_string())?.to_rgba8();
    let unit = skin.width() / 64;
    if unit == 0 || skin.height() < 32 * unit {
        return Err("skin non valida".into());
    }
    let old = skin.height() < 64 * unit;
    let mut out = vec![[0u8; 4]; 16 * 32];
    let get = |x: u32, y: u32| skin.get_pixel(x * unit, y * unit).0;
    let arm = if slim { 3 } else { 4 };
    // (destinazione x, y, larghezza, altezza, sorgente, strato esterno, specchiata)
    let parts: [(u32, u32, u32, u32, (u32, u32), Option<(u32, u32)>, bool); 6] = [
        (4, 0, 8, 8, (8, 8), hat_layer(&skin, unit).then_some((40, 8)), false),
        (4, 8, 8, 12, (20, 20), (!old).then_some((20, 36)), false),
        (4 - arm, 8, arm, 12, (44, 20), (!old).then_some((44, 36)), false),
        (12, 8, arm, 12, if old { (44, 20) } else { (36, 52) }, (!old).then_some((52, 52)), old),
        (4, 20, 4, 12, (4, 20), (!old).then_some((4, 36)), false),
        (8, 20, 4, 12, if old { (4, 20) } else { (20, 52) }, (!old).then_some((4, 52)), old),
    ];
    for (dx, dy, w, h, base, over, mirror) in parts {
        for y in 0..h {
            for x in 0..w {
                let sx = if mirror { w - 1 - x } else { x };
                let mut c = get(base.0 + sx, base.1 + y);
                c[3] = 255;
                if let Some(o) = over {
                    let t = get(o.0 + sx, o.1 + y);
                    let a = t[3] as f32 / 255.0;
                    for i in 0..3 {
                        c[i] = (c[i] as f32 * (1.0 - a) + t[i] as f32 * a).round() as u8;
                    }
                }
                out[((dy + y) * 16 + dx + x) as usize] = c;
            }
        }
    }
    let px: Vec<u8> = out.into_iter().flatten().collect();
    Ok(egui::ColorImage::from_rgba_unmultiplied([16, 32], &px))
}

/// Faccia 8×8 di una skin, con sopra lo strato del cappello (dove non è trasparente).
fn face(png: &[u8]) -> Result<egui::ColorImage, String> {
    let skin = image::load_from_memory_with_format(png, image::ImageFormat::Png).map_err(|e| e.to_string())?.to_rgba8();
    let unit = skin.width() / 64;
    if unit == 0 || skin.height() < 16 * unit {
        return Err("skin non valida".into());
    }
    let hat = hat_layer(&skin, unit);
    let mut px = Vec::with_capacity(64 * 4);
    for y in 0..8 {
        for x in 0..8 {
            let base = skin.get_pixel((8 + x) * unit, (8 + y) * unit).0;
            let over = skin.get_pixel((40 + x) * unit, (8 + y) * unit).0;
            let a = if hat { over[3] as f32 / 255.0 } else { 0.0 };
            let hat = over;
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
        let (face, body, _, _) = super::fetch("069a79f444e94726a5befca90e38aaf5").unwrap();
        assert_eq!(body.size, [16, 32]);
        assert_eq!(face.size, [8, 8]);
    }
}
