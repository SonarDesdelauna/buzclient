//! Giocatore in 3D disegnato direttamente con egui: sei scatole con la skin sopra, strati esterni compresi.
//! Visto un po' di lato, saluta con la mano e respira; il mouse non lo muove.

use crate::faces::Skin;
use eframe::egui::{self, Color32, Mesh, Pos2, Rect, pos2, vec2};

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
    /// Pezzo del corpo a cui appartiene: lo strato esterno ha lo stesso numero della base.
    group: usize,
}

struct Face {
    /// Pezzo del corpo (base e strato esterno insieme) e se è lo strato esterno.
    group: usize,
    outer: bool,
    depth: f32,
    pos: [Pos2; 4],
    uv: [Pos2; 4],
    light: f32,
}

/// Disegna il giocatore in `rect`.
pub fn paint(ui: &mut egui::Ui, rect: Rect, skin: &Skin) {
    let ctx = ui.ctx().clone();
    let t = ctx.input(|i| i.time) as f32;
    let yaw: f32 = -0.55;
    let scale = rect.height() / 36.0;
    let feet = pos2(rect.center().x, rect.bottom() - scale * 1.5);
    let breath = (t * 1.6).sin();
    let swing = (t * 1.1).sin();
    let aw = if skin.slim { 3.0 } else { 4.0 };
    let part = |min: V3, size: V3, uv: (f32, f32), pivot: V3, rot: V3, inflate: f32| Part { min, size, uv, pivot, rot, inflate, group: 0 };
    let none = v3(0.0, 0.0, 0.0);
    // saluto: il braccio destro alzato che oscilla, la testa segue appena il gesto
    let wave = (t * 5.0).sin();
    let arm_r = v3(-0.15, 0.0, -2.55 + 0.32 * wave);
    let arm_l = v3(-0.05 * swing, 0.0, -0.06 - 0.03 * breath);
    let head_rot = v3(0.04 * breath, 0.12, 0.05 * wave * 0.4);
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

    // gambe 0 e 1, corpo 2, braccia 3 e 4, testa 5: gli strati esterni dopo, negli stessi gruppi
    for (i, pt) in parts.iter_mut().enumerate() {
        pt.group = match i {
            0..=5 => i,
            6 => 5,
            k => k - 7,
        };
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
                group: pt.group,
                outer: pt.inflate > 0.0,
                depth: (c[0].z + c[1].z + c[2].z + c[3].z) / 4.0,
                pos: c.map(screen),
                uv: [uv(u0 + e, v0 + e), uv(u1 - e, v0 + e), uv(u1 - e, v1 - e), uv(u0 + e, v1 - e)],
                light: 0.62 + 0.38 * n.dot(light).max(0.0),
            });
        }
    }
    // prima i pezzi più lontani; dentro ogni pezzo la base e poi lo strato esterno, così non si mescolano
    let mut group_depth = [0.0f32; 6];
    let mut count = [0u32; 6];
    for f in &faces {
        group_depth[f.group] += f.depth;
        count[f.group] += 1;
    }
    for g in 0..6 {
        group_depth[g] /= count[g].max(1) as f32;
    }
    faces.sort_by(|a, b| {
        group_depth[a.group].total_cmp(&group_depth[b.group]).then(a.outer.cmp(&b.outer)).then(a.depth.total_cmp(&b.depth))
    });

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

    ctx.request_repaint();
}
