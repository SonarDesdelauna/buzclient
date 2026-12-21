//! Animazioni comuni a installer e launcher: sfondo che si muove, entrate, pulsanti, barre e coriandoli.
//! Tutto disegnato con le forme di egui, senza immagini in più.

use crate::{ACCENT, BG};
use eframe::egui::{self, Align2, Color32, FontId, Id, Mesh, Painter, Pos2, Rect, Response, Sense, Shape, Stroke, Ui, Vec2, pos2, vec2};
use std::f32::consts::TAU;

pub const VIOLET: Color32 = Color32::from_rgb(92, 92, 98);
pub const EMBER: Color32 = Color32::from_rgb(70, 70, 76);

/// Secondi dall'avvio della finestra.
pub fn time(ctx: &egui::Context) -> f32 {
    ctx.input(|i| i.time) as f32
}

pub fn ease_out(x: f32) -> f32 {
    let x = x.clamp(0.0, 1.0);
    1.0 - (1.0 - x).powi(3)
}

/// Come ease_out, ma supera un poco l'arrivo e torna indietro (pulsanti e spunte che "saltano").
pub fn ease_back(x: f32) -> f32 {
    let x = x.clamp(0.0, 1.0);
    let c = 1.70158;
    1.0 + (c + 1.0) * (x - 1.0).powi(3) + c * (x - 1.0).powi(2)
}

pub fn lerp(a: Color32, b: Color32, t: f32) -> Color32 {
    let t = t.clamp(0.0, 1.0);
    let m = |x: u8, y: u8| (x as f32 + (y as f32 - x as f32) * t).round() as u8;
    Color32::from_rgba_unmultiplied(m(a.r(), b.r()), m(a.g(), b.g()), m(a.b(), b.b()), m(a.a(), b.a()))
}

/// Da 0 a 1 nel mezzo secondo dopo che `id` è comparso la prima volta (più `delay` secondi).
pub fn appear(ctx: &egui::Context, id: Id, delay: f32) -> f32 {
    let now = time(ctx);
    let start = ctx.data_mut(|d| *d.get_temp_mut_or_insert_with(id, || now));
    let k = ease_out((now - start - delay) / 0.55);
    if k < 1.0 {
        ctx.request_repaint();
    }
    k
}

/// Cerchio sfumato: pieno al centro, trasparente al bordo. Fa da luce morbida.
pub fn glow(p: &Painter, center: Pos2, radius: f32, color: Color32) {
    let mut m = Mesh::default();
    m.colored_vertex(center, color);
    let n = 48;
    for i in 0..=n {
        let a = i as f32 / n as f32 * TAU;
        m.colored_vertex(center + vec2(a.cos(), a.sin()) * radius, Color32::TRANSPARENT);
    }
    for i in 1..=n as u32 {
        m.add_triangle(0, i, i + 1);
    }
    p.add(Shape::mesh(m));
}

/// Rettangolo con un colore in alto e uno in basso.
pub fn vgradient(p: &Painter, r: Rect, top: Color32, bottom: Color32) {
    let mut m = Mesh::default();
    m.colored_vertex(r.left_top(), top);
    m.colored_vertex(r.right_top(), top);
    m.colored_vertex(r.right_bottom(), bottom);
    m.colored_vertex(r.left_bottom(), bottom);
    m.add_triangle(0, 1, 2);
    m.add_triangle(0, 2, 3);
    p.add(Shape::mesh(m));
}

fn hash(i: u32) -> f32 {
    let mut x = i.wrapping_mul(0x9E37_79B9) ^ 0x85EB_CA6B;
    x ^= x >> 15;
    x = x.wrapping_mul(0x2C1B_3C6D);
    x ^= x >> 12;
    (x & 0xFFFF) as f32 / 65535.0
}

/// Sfondo vivo: luci colorate che girano piano e scintille che salgono. Chiede da sé il prossimo fotogramma.
pub fn backdrop(ui: &Ui, r: Rect) {
    let ctx = ui.ctx();
    let t = time(ctx);
    let p = ui.painter().with_clip_rect(r);
    vgradient(&p, r, Color32::from_rgb(20, 20, 22), Color32::from_rgb(8, 8, 9));
    let lights = [(ACCENT, 0.20, 0.0), (EMBER, 0.13, 2.1), (VIOLET, 0.16, 4.2)];
    for (i, (color, alpha, phase)) in lights.into_iter().enumerate() {
        let k = i as f32 + 1.0;
        let c = pos2(
            r.left() + r.width() * (0.5 + 0.36 * (t * 0.11 / k + phase).sin()),
            r.top() + r.height() * (0.5 + 0.32 * (t * 0.07 * k + phase * 1.3).cos()),
        );
        glow(&p, c, r.width().max(r.height()) * 0.55, color.gamma_multiply(alpha));
    }
    for i in 0..46u32 {
        let speed = 10.0 + hash(i) * 26.0;
        let h = r.height() + 30.0;
        let y = r.bottom() + 10.0 - (t * speed + hash(i + 99) * h) % h;
        let x = r.left() + hash(i + 7) * r.width() + (t * 0.6 + i as f32).sin() * 8.0;
        let twinkle = 0.45 + 0.55 * (t * (1.0 + hash(i + 3) * 2.0) + i as f32).sin().abs();
        let size = 0.8 + hash(i + 11) * 1.8;
        let color = if i % 3 == 0 { ACCENT } else { Color32::WHITE };
        p.circle_filled(pos2(x, y), size, color.gamma_multiply(0.35 * twinkle));
    }
    // un velo scuro in basso per leggere bene i testi
    vgradient(&p, Rect::from_min_max(pos2(r.left(), r.center().y), r.max), Color32::TRANSPARENT, Color32::from_black_alpha(90));
    ctx.request_repaint_after(std::time::Duration::from_millis(16));
}

#[derive(Clone, Copy, PartialEq)]
pub enum Kind {
    /// Pieno con l'arancione di BuzClient e un riflesso che passa.
    Primary,
    /// Verde, per "Aggiorna" e "Entra".
    Good,
    /// Grigio trasparente con bordo.
    Ghost,
}

/// Pulsante disegnato a mano: si alza quando ci passi sopra, si schiaccia quando lo premi.
pub fn button(ui: &mut Ui, rect: Rect, id: Id, text: &str, size: f32, kind: Kind, enabled: bool) -> Response {
    let r = ui.interact(rect, id, if enabled { Sense::click() } else { Sense::hover() });
    r.widget_info(|| egui::WidgetInfo::labeled(egui::Role::Button, enabled, text));
    let ctx = ui.ctx();
    let hover = ctx.animate_bool_with_time(id.with("h"), enabled && r.hovered(), 0.16);
    let press = ctx.animate_bool_with_time(id.with("p"), enabled && r.is_pointer_button_down_on(), 0.08);
    let lift = 2.0 * hover - 2.0 * press;
    let body = rect.translate(vec2(0.0, -lift)).expand(hover * 1.5 - press);
    let radius = (rect.height() / 2.0).min(14.0);
    let p = ui.painter();
    let (fill, ink) = match (kind, enabled) {
        (_, false) => (Color32::from_gray(62), Color32::from_gray(150)),
        (Kind::Primary, _) => (lerp(ACCENT, Color32::WHITE, hover), BG),
        (Kind::Good, _) => (lerp(crate::OK, Color32::from_rgb(160, 245, 180), hover * 0.6), BG),
        (Kind::Ghost, _) => (Color32::from_white_alpha(14 + (22.0 * hover) as u8), Color32::WHITE),
    };
    p.rect_filled(body.translate(vec2(0.0, 3.0 + lift)), radius, Color32::from_black_alpha(70));
    p.rect_filled(body, radius, fill);
    if kind == Kind::Ghost {
        p.rect_stroke(body, radius, Stroke::new(1.0, lerp(Color32::from_white_alpha(40), Color32::from_white_alpha(110), hover)), egui::StrokeKind::Inside);
    }
    if enabled && kind != Kind::Ghost {
        // riflesso che attraversa il pulsante ogni 3 secondi
        let t = (time(ctx) % 3.2) / 1.1;
        if t < 1.0 {
            let x = body.left() - 40.0 + (body.width() + 80.0) * t;
            let clip = p.with_clip_rect(body.shrink(1.0));
            let band = vec![pos2(x, body.top()), pos2(x + 26.0, body.top()), pos2(x + 6.0, body.bottom()), pos2(x - 20.0, body.bottom())];
            clip.add(Shape::convex_polygon(band, Color32::from_white_alpha(46), Stroke::NONE));
        }
        ctx.request_repaint();
    }
    if r.has_focus() {
        p.rect_stroke(body.expand(3.0), radius + 3.0, Stroke::new(2.0, Color32::WHITE), egui::StrokeKind::Outside);
    }
    p.text(body.center(), Align2::CENTER_CENTER, text, FontId::proportional(size), ink);
    r
}

/// Barra d'avanzamento pulita: binario sottile, riempimento bianco che scorre morbido verso il valore e un
/// riflesso leggero che passa, così si vede che sta lavorando anche quando il numero resta fermo.
pub fn progress(ui: &Ui, rect: Rect, id: Id, fraction: f32) {
    let ctx = ui.ctx();
    let f = ctx.animate_value_with_time(id, fraction.clamp(0.0, 1.0), 0.35);
    let p = ui.painter();
    let radius = rect.height() / 2.0;
    p.rect_filled(rect, radius, Color32::from_white_alpha(14));
    if f > 0.0 {
        let fill = Rect::from_min_size(rect.min, vec2((rect.width() * f).max(rect.height()), rect.height()));
        p.rect_filled(fill, radius, Color32::from_gray(238));
        // riflesso: una fascia più chiara che attraversa la parte piena ogni due secondi circa
        let t = time(ctx);
        let w = 90.0f32.min(fill.width());
        let x = fill.left() - w + ((t * 0.55).fract() as f32) * (fill.width() + w);
        let clip = p.with_clip_rect(fill);
        let band = Rect::from_min_max(pos2(x, fill.top()), pos2(x + w, fill.bottom()));
        let mut mesh = egui::Mesh::default();
        for (bx, a) in [(band.left(), 0u8), (band.center().x, 120u8), (band.right(), 0u8)] {
            let c = Color32::from_white_alpha(a);
            mesh.colored_vertex(pos2(bx, band.top()), c);
            mesh.colored_vertex(pos2(bx, band.bottom()), c);
        }
        mesh.add_triangle(0, 1, 2);
        mesh.add_triangle(1, 3, 2);
        mesh.add_triangle(2, 3, 4);
        mesh.add_triangle(3, 5, 4);
        clip.add(mesh);
    }
    ctx.request_repaint();
}

/// Anello che gira, con l'arco che mostra quanto manca (se `fraction` c'è).
pub fn ring(p: &Painter, center: Pos2, radius: f32, t: f32, fraction: Option<f32>) {
    p.circle_stroke(center, radius, Stroke::new(3.0, Color32::from_white_alpha(20)));
    let (start, len) = match fraction {
        Some(f) => (-TAU / 4.0, TAU * f.clamp(0.02, 1.0)),
        None => (t * 4.0, TAU * (0.25 + 0.15 * (t * 2.0).sin())),
    };
    let n = 64;
    let pts: Vec<Pos2> = (0..=n).map(|i| {
        let a = start + len * i as f32 / n as f32;
        center + vec2(a.cos(), a.sin()) * radius
    }).collect();
    p.add(Shape::line(pts, Stroke::new(3.0, ACCENT)));
    // una scintilla sulla punta dell'arco
    let tip = start + len;
    glow(p, center + vec2(tip.cos(), tip.sin()) * radius, 10.0, ACCENT.gamma_multiply(0.8));
}

/// Spunta in un cerchio verde: il cerchio salta fuori, poi la spunta si disegna. `k` da 0 a 1.
pub fn check(p: &Painter, center: Pos2, radius: f32, k: f32) {
    let pop = ease_back((k * 1.6).min(1.0));
    glow(p, center, radius * 2.4 * pop, crate::OK.gamma_multiply(0.35));
    p.circle_filled(center, radius * pop, crate::OK);
    let draw = ease_out((k - 0.35) / 0.5);
    if draw <= 0.0 {
        return;
    }
    let a = center + vec2(-0.42, 0.02) * radius;
    let b = center + vec2(-0.12, 0.32) * radius;
    let c = center + vec2(0.45, -0.30) * radius;
    let first = (draw / 0.4).min(1.0);
    let mut pts = vec![a, a + (b - a) * first];
    if draw > 0.4 {
        pts.push(b + (c - b) * ((draw - 0.4) / 0.6));
    }
    p.add(Shape::line(pts, Stroke::new(radius * 0.16, BG)));
}

/// Coriandoli che esplodono da `origin` e cadono. `t` sono i secondi dall'esplosione.
pub fn confetti(p: &Painter, origin: Pos2, t: f32) {
    if t > 3.0 {
        return;
    }
    let colors = [ACCENT, crate::OK, VIOLET, EMBER, Color32::WHITE];
    for i in 0..70u32 {
        let a = hash(i) * TAU;
        let speed = 160.0 + hash(i + 50) * 260.0;
        let v = vec2(a.cos(), a.sin() - 0.6) * speed;
        let pos = origin + v * t + vec2(0.0, 300.0 * t * t);
        let fade = 1.0 - (t / 3.0);
        let spin = t * (4.0 + hash(i + 9) * 8.0) + i as f32;
        let size = 3.0 + hash(i + 21) * 3.0;
        let d = vec2(spin.cos(), spin.sin()) * size;
        let n = vec2(-d.y, d.x) * 0.45;
        let quad = vec![pos - d - n, pos + d - n, pos + d + n, pos - d + n];
        p.add(Shape::convex_polygon(quad, colors[i as usize % colors.len()].gamma_multiply(fade), Stroke::NONE));
    }
}

/// Spostamento a destra e sinistra che si smorza, per un errore. `t` secondi dall'errore.
pub fn shake(t: f32) -> f32 {
    if t > 0.5 { 0.0 } else { (t * 50.0).sin() * 8.0 * (1.0 - t / 0.5) }
}

/// Testo che entra salendo e schiarendosi.
pub fn rising_text(p: &Painter, pos: Pos2, align: Align2, text: &str, font: FontId, color: Color32, k: f32) -> Rect {
    p.text(pos + vec2(0.0, (1.0 - k) * 14.0), align, text, font, color.gamma_multiply(k))
}

/// Etichetta a pillola (le "chip" sotto il titolo).
pub fn chip(p: &Painter, center: Pos2, text: &str, color: Color32, k: f32) -> Rect {
    let font = FontId::proportional(13.0);
    let w = p.layout_no_wrap(text.to_string(), font.clone(), Color32::WHITE).size().x + 32.0;
    let r = Rect::from_center_size(center + vec2(0.0, (1.0 - k) * 10.0), vec2(w, 26.0));
    p.rect_filled(r, 13.0, Color32::from_white_alpha((16.0 * k) as u8));
    p.rect_stroke(r, 13.0, Stroke::new(1.0, color.gamma_multiply(0.5 * k)), egui::StrokeKind::Inside);
    p.circle_filled(pos2(r.left() + 12.0, r.center().y), 3.0, color.gamma_multiply(k));
    p.text(pos2(r.left() + 20.0, r.center().y), Align2::LEFT_CENTER, text, font, Color32::WHITE.gamma_multiply(0.9 * k));
    r
}

/// Larghezza di una chip, per centrarne una fila.
pub fn chip_width(p: &Painter, text: &str) -> f32 {
    p.layout_no_wrap(text.to_string(), FontId::proportional(13.0), Color32::WHITE).size().x + 32.0
}

/// Fila di chip centrata che entra una dopo l'altra.
pub fn chips(ui: &Ui, center: Pos2, items: &[(&str, Color32)], id: Id, delay: f32) {
    let p = ui.painter();
    let gap = 8.0;
    let total: f32 = items.iter().map(|(t, _)| chip_width(p, t)).sum::<f32>() + gap * (items.len().saturating_sub(1)) as f32;
    let mut x = center.x - total / 2.0;
    for (i, (text, color)) in items.iter().enumerate() {
        let w = chip_width(p, text);
        let k = appear(ui.ctx(), id.with(i), delay + i as f32 * 0.08);
        chip(p, pos2(x + w / 2.0, center.y), text, *color, k);
        x += w + gap;
    }
}

/// Logo che galleggia piano, con una luce che pulsa dietro.
pub fn floating_logo(ui: &Ui, logo: &egui::TextureHandle, center: Pos2, size: f32, k: f32) {
    let t = time(ui.ctx());
    let p = ui.painter();
    let bob = (t * 1.6).sin() * 4.0;
    let c = center + vec2(0.0, bob + (1.0 - k) * 20.0);
    glow(p, c, size * (1.0 + 0.08 * (t * 2.2).sin()), ACCENT.gamma_multiply(0.28 * k));
    let s = size * (0.85 + 0.15 * ease_back(k));
    egui::Image::new(logo).tint(Color32::WHITE.gamma_multiply(k)).paint_at(ui, Rect::from_center_size(c, Vec2::splat(s)));
}

/// Solo per le prove: con `BUZ_DEBUG_SHOT=<file.png>;<secondi>` salva un'immagine della finestra e chiude.
pub fn debug_shot(ctx: &egui::Context) {
    let Ok(spec) = std::env::var("BUZ_DEBUG_SHOT") else { return };
    let (path, secs) = spec.split_once(';').map_or((spec.clone(), 2.0), |(p, s)| (p.to_string(), s.parse().unwrap_or(2.0)));
    let asked = Id::unique("debug-shot");
    if time(ctx) >= secs && !ctx.data(|d| d.get_temp::<bool>(asked).unwrap_or(false)) {
        ctx.data_mut(|d| d.insert_temp(asked, true));
        ctx.send_viewport_cmd(egui::ViewportCommand::Screenshot(egui::ScreenshotCallback::new(move |img| {
            let [w, h] = img.size;
            let bytes: Vec<u8> = img.pixels.iter().flat_map(|c| c.to_array()).collect();
            let _ = image::save_buffer(&path, &bytes, w as u32, h as u32, image::ColorType::Rgba8);
            std::process::exit(0);
        })));
    }
    ctx.request_repaint();
}

/// Barra a scorrimento: pista arrotondata, parte piena che finisce al centro della maniglia, valore a destra.
pub fn slider(ui: &mut egui::Ui, value: &mut u64, min: u64, max: u64, suffix: &str) -> egui::Response {
    let width = ui.available_width().min(520.0);
    let (rect, mut r) = ui.allocate_exact_size(vec2(width, 26.0), Sense::click_and_drag());
    let label_w = 64.0;
    let track = Rect::from_min_max(pos2(rect.left() + 9.0, rect.center().y - 3.0), pos2(rect.right() - label_w - 18.0, rect.center().y + 3.0));
    let span = (max - min).max(1) as f32;
    if let Some(pos) = r.interact_pointer_pos() {
        let k = ((pos.x - track.left()) / track.width()).clamp(0.0, 1.0);
        let v = min + (k * span).round() as u64;
        if v != *value {
            *value = v;
            r.mark_changed();
        }
    }
    if r.hovered() {
        ui.ctx().set_cursor_icon(egui::CursorIcon::PointingHand);
    }
    let ctx = ui.ctx().clone();
    let k = ctx.animate_value_with_time(r.id.with("k"), (*value - min) as f32 / span, 0.12);
    let hover = ctx.animate_bool_with_time(r.id.with("h"), r.hovered() || r.dragged(), 0.12);
    let p = ui.painter();
    p.rect_filled(track, 3.0, Color32::from_gray(46));
    let knob = pos2(track.left() + track.width() * k, track.center().y);
    p.rect_filled(Rect::from_min_max(track.min, pos2(knob.x, track.max.y)), 3.0, Color32::from_gray(200));
    p.circle_filled(knob + vec2(0.0, 1.5), 9.0 + hover, Color32::from_black_alpha(90));
    p.circle_filled(knob, 8.0 + hover, Color32::WHITE);
    let pill = Rect::from_min_size(pos2(rect.right() - label_w, rect.top()), vec2(label_w, rect.height()));
    p.rect_filled(pill, 8.0, Color32::from_gray(36));
    p.text(pill.center(), egui::Align2::CENTER_CENTER, format!("{value}{suffix}"), egui::FontId::proportional(14.0), Color32::WHITE);
    r
}
