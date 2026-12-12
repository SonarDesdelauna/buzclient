//! Giocatore in 3D disegnato direttamente con egui: sei scatole con la skin sopra, strati esterni compresi.
//! Respira e muove piano le braccia, gira la testa verso il mouse e si fa ruotare trascinandolo.

use crate::faces::Skin;
use eframe::egui::{self, Color32, FontId, Mesh, Pos2, Rect, Sense, pos2, vec2};

#[derive(Clone, Copy)]
struct V3 {
    x: f32,
    y: f32,
    z: f32,
}

const fn v3(x: f32, y: f32, z: f32) -> V3 {
    V3 { x, y, z }
}

impl V3 {
    fn sub(self, o: V3) -> V3 {
        v3(self.x - o.x, self.y - o.y, self.z - o.z)
    }
    fn add(self, o: V3) -> V3 {
        v3(self.x + o.x, self.y + o.y, self.z + o.z)
    }
    fn cross(self, o: V3) -> V3 {
        v3(self.y * o.z - self.z * o.y, self.z * o.x - self.x * o.z, self.x * o.y - self.y * o.x)
    }
    fn dot(self, o: V3) -> f32 {
        self.x * o.x + self.y * o.y + self.z * o.z
    }
    fn norm(self) -> V3 {
        let l = self.dot(self).sqrt().max(1e-6);
        v3(self.x / l, self.y / l, self.z / l)
    }
    fn rot_x(self, a: f32) -> V3 {
        let (s, c) = a.sin_cos();
        v3(self.x, self.y * c - self.z * s, self.y * s + self.z * c)
    }
    fn rot_y(self, a: f32) -> V3 {
        let (s, c) = a.sin_cos();
        v3(self.x * c + self.z * s, self.y, -self.x * s + self.z * c)
    }
    fn rot_z(self, a: f32) -> V3 {
        let (s, c) = a.sin_cos();
        v3(self.x * c - self.y * s, self.x * s + self.y * c, self.z)
    }
}

/// Una scatola del modello, in pixel della skin: angolo minimo, misure, posto nella texture, cerniera e rotazione.
struct Part {
    min: V3,
    size: V3,
    uv: (f32, f32),
    pivot: V3,
    /// Rotazione attorno alla cerniera: x, y, z in radianti.
    rot: V3,
    inflate: f32,
}

struct Face {
    depth: f32,
    pos: [Pos2; 4],
    uv: [Pos2; 4],
    light: f32,
}

/// Disegna il giocatore in `rect`. Lo stato (rotazione) resta nella memoria di egui sotto `id`.
pub fn paint(ui: &mut egui::Ui, rect: Rect, id: egui::Id, skin: &Skin, name: &str) {
    let ctx = ui.ctx().clone();
    let t = ctx.input(|i| i.time) as f32;
    let resp = ui.interact(rect, id, Sense::click_and_drag()).on_hover_cursor(egui::CursorIcon::Grab);
    let mut yaw: f32 = ctx.data(|d| d.get_temp(id).unwrap_or(-0.38));
    if resp.dragged() {
        yaw += resp.drag_delta().x * 0.012;
        ctx.data_mut(|d| d.insert_temp(id, yaw));
    }

    let scale = rect.height() / 36.0;
    let feet = pos2(rect.center().x, rect.bottom() - scale * 1.5);
    // la testa guarda il mouse (dentro la finestra), con un po' di ritardo
    let head_screen = feet - vec2(0.0, 28.0 * scale);
    let (look_yaw, look_pitch) = match ctx.pointer_hover_pos() {
        Some(p) => {
            let d = p - head_screen;
            ((d.x / 260.0).clamp(-0.7, 0.7), (d.y / 300.0).clamp(-0.35, 0.45))
        }
        None => (0.0, 0.0),
    };
    let hy = ctx.animate_value_with_time(id.with("hy"), look_yaw - yaw, 0.35).clamp(-0.8, 0.8);
    let hp = ctx.animate_value_with_time(id.with("hp"), look_pitch, 0.35);

    let breath = (t * 1.6).sin();
    let swing = (t * 1.1).sin();
    let aw = if skin.slim { 3.0 } else { 4.0 };
    let part = |min: V3, size: V3, uv: (f32, f32), pivot: V3, rot: V3, inflate: f32| Part { min, size, uv, pivot, rot, inflate };
    let none = v3(0.0, 0.0, 0.0);
    let arm_r = v3(0.06 * swing, 0.0, 0.05 + 0.03 * breath);
    let arm_l = v3(-0.06 * swing, 0.0, -0.05 - 0.03 * breath);
    let head_rot = v3(hp, hy, 0.0);
    let left_arm_uv = if skin.old { (40.0, 16.0) } else { (32.0, 48.0) };
    let left_leg_uv = if skin.old { (0.0, 16.0) } else { (16.0, 48.0) };
    let mut parts = vec![
        part(v3(-4.0, 0.0, -2.0), v3(4.0, 12.0, 4.0), (0.0, 16.0), v3(-2.0, 12.0, 0.0), none, 0.0),
        part(v3(0.0, 0.0, -2.0), v3(4.0, 12.0, 4.0), left_leg_uv, v3(2.0, 12.0, 0.0), none, 0.0),
        part(v3(-4.0, 12.0, -2.0), v3(8.0, 12.0, 4.0), (16.0, 16.0), none, none, 0.0),
        part(v3(-4.0 - aw, 12.0, -2.0), v3(aw, 12.0, 4.0), (40.0, 16.0), v3(-4.0 - aw / 2.0, 22.0, 0.0), arm_r, 0.0),
        part(v3(4.0, 12.0, -2.0), v3(aw, 12.0, 4.0), left_arm_uv, v3(4.0 + aw / 2.0, 22.0, 0.0), arm_l, 0.0),
        part(v3(-4.0, 24.0, -4.0), v3(8.0, 8.0, 8.0), (0.0, 0.0), v3(0.0, 24.0, 0.0), head_rot, 0.0),
        part(v3(-4.0, 24.0, -4.0), v3(8.0, 8.0, 8.0), (32.0, 0.0), v3(0.0, 24.0, 0.0), head_rot, 0.5),
    ];
    if !skin.old {
        parts.extend([
            part(v3(-4.0, 0.0, -2.0), v3(4.0, 12.0, 4.0), (0.0, 32.0), v3(-2.0, 12.0, 0.0), none, 0.25),
            part(v3(0.0, 0.0, -2.0), v3(4.0, 12.0, 4.0), (0.0, 48.0), v3(2.0, 12.0, 0.0), none, 0.25),
            part(v3(-4.0, 12.0, -2.0), v3(8.0, 12.0, 4.0), (16.0, 32.0), none, none, 0.25),
            part(v3(-4.0 - aw, 12.0, -2.0), v3(aw, 12.0, 4.0), (40.0, 32.0), v3(-4.0 - aw / 2.0, 22.0, 0.0), arm_r, 0.25),
            part(v3(4.0, 12.0, -2.0), v3(aw, 12.0, 4.0), (48.0, 48.0), v3(4.0 + aw / 2.0, 22.0, 0.0), arm_l, 0.25),
        ]);
    }

    let tex_h = skin.texture.size()[1] as f32;
    let light = v3(-0.45, 0.55, 0.7).norm();
    let pitch = -0.08;
    // tutto il modello: rotazione, un filo di prospettiva, proiezione sullo schermo
    let world = |p: V3| -> V3 { p.sub(v3(0.0, 16.0, 0.0)).rot_y(yaw).rot_x(pitch).add(v3(0.0, 16.0, 0.0)) };
    let screen = |p: V3| -> Pos2 {
        let k = 90.0 / (90.0 - p.z);
        let breathe = 0.25 * breath;
        pos2(feet.x + p.x * scale * k, feet.y - (p.y + breathe * (p.y / 32.0)) * scale * k)
    };
    let mut faces: Vec<Face> = Vec::new();
    for pt in &parts {
        let i = pt.inflate;
        let (x0, y0, z0) = (pt.min.x - i, pt.min.y - i, pt.min.z - i);
        let (x1, y1, z1) = (pt.min.x + pt.size.x + i, pt.min.y + pt.size.y + i, pt.min.z + pt.size.z + i);
        let (w, h, d) = (pt.size.x, pt.size.y, pt.size.z);
        let (u, v) = pt.uv;
        let local = |p: V3| -> V3 { world(p.sub(pt.pivot).rot_z(pt.rot.z).rot_y(pt.rot.y).rot_x(pt.rot.x).add(pt.pivot)) };
        let sides: [([V3; 4], (f32, f32, f32, f32)); 6] = [
            ([v3(x0, y1, z1), v3(x1, y1, z1), v3(x1, y0, z1), v3(x0, y0, z1)], (u + d, v + d, u + d + w, v + d + h)),
            ([v3(x0, y1, z0), v3(x0, y1, z1), v3(x0, y0, z1), v3(x0, y0, z0)], (u, v + d, u + d, v + d + h)),
            ([v3(x1, y1, z1), v3(x1, y1, z0), v3(x1, y0, z0), v3(x1, y0, z1)], (u + d + w, v + d, u + 2.0 * d + w, v + d + h)),
            ([v3(x1, y1, z0), v3(x0, y1, z0), v3(x0, y0, z0), v3(x1, y0, z0)], (u + 2.0 * d + w, v + d, u + 2.0 * d + 2.0 * w, v + d + h)),
            ([v3(x0, y1, z0), v3(x1, y1, z0), v3(x1, y1, z1), v3(x0, y1, z1)], (u + d, v, u + d + w, v + d)),
            ([v3(x0, y0, z1), v3(x1, y0, z1), v3(x1, y0, z0), v3(x0, y0, z0)], (u + d + w, v, u + d + 2.0 * w, v + d)),
        ];
        for (corners, (u0, v0, u1, v1)) in sides {
            let c = corners.map(local);
            let n = c[3].sub(c[0]).cross(c[1].sub(c[0])).norm();
            if n.z <= 0.0 {
                continue;
            }
            // mezzo decimo di pixel dentro, così il filtro non prende il pixel accanto
            let e = 0.02;
            let uv = |a: f32, b: f32| pos2(a / 64.0, b / tex_h);
            faces.push(Face {
                depth: (c[0].z + c[1].z + c[2].z + c[3].z) / 4.0,
                pos: c.map(screen),
                uv: [uv(u0 + e, v0 + e), uv(u1 - e, v0 + e), uv(u1 - e, v1 - e), uv(u0 + e, v1 - e)],
                light: 0.62 + 0.38 * n.dot(light).max(0.0),
            });
        }
    }
    faces.sort_by(|a, b| a.depth.total_cmp(&b.depth));

    let p = ui.painter().clone();
    p.add(egui::Shape::ellipse_filled(feet + vec2(0.0, scale * 0.6), vec2(scale * 9.0, scale * 1.6), Color32::from_black_alpha(80)));
    let mut mesh = Mesh::with_texture(skin.texture.id());
    for f in &faces {
        let g = (255.0 * f.light) as u8;
        let tint = Color32::from_rgb(g, g, g);
        let base = mesh.vertices.len() as u32;
        for k in 0..4 {
            mesh.vertices.push(egui::epaint::Vertex { pos: f.pos[k], uv: f.uv[k], color: tint });
        }
        mesh.add_triangle(base, base + 1, base + 2);
        mesh.add_triangle(base, base + 2, base + 3);
    }
    p.add(egui::Shape::mesh(mesh));

    // nome sopra la testa, come nel gioco
    let top = screen(world(v3(0.0, 33.5, 0.0)));
    let tag = p.layout_no_wrap(name.to_string(), FontId::proportional(13.0), Color32::WHITE);
    let tag_r = Rect::from_center_size(top - vec2(0.0, 14.0), tag.size() + vec2(16.0, 7.0));
    p.rect_filled(tag_r, 6.0, Color32::from_black_alpha(140));
    p.galley(tag_r.center() - tag.size() / 2.0, tag, Color32::WHITE);
    ctx.request_repaint();
}
