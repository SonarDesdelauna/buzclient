package dev.buzclient.cosmetic;

import java.util.Arrays;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Disegna i modelli in un'immagine, via software: serve per le icone, create una volta sola. */
public final class MeshRaster {
	private static final int SS = 3;
	private static final int[] MANNEQUIN = {0, 0xFFF0C9A4, 0xFF3C82F0, 0xFFF0C9A4, 0xFFF0C9A4, 0xFF2B3350, 0xFF2B3350};

	private final int size;
	private final int[] color;
	private final float[] depth;

	private MeshRaster(int size) {
		this.size = size * SS;
		this.color = new int[this.size * this.size];
		this.depth = new float[this.size * this.size];
		Arrays.fill(depth, -1e9f);
	}

	/** Icona ARGB (non premoltiplicata) di {@code size}x{@code size} pixel. */
	public static int[] icon(Collectible item, int size) {
		return icon(item, 0.4f, size);
	}

	/** Come l'icona, ma con un cosmetico fermato a un certo istante. */
	static int[] icon(Collectible item, float seconds, int size) {
		MeshRaster r = new MeshRaster(size);
		switch (item) {
			case Cosmetic c -> {
				Matrix4f view = new Matrix4f().rotateX(rad(c.slot() == Cosmetic.Slot.AURA ? 24 : 16))
						.rotateY(rad(c.slot() == Cosmetic.Slot.BACK ? 180 + 14 : c.slot() == Cosmetic.Slot.FACE ? -20 : -28));
				r.fit(c.mesh(), view);
				r.mesh(c.mesh(), view, seconds);
			}
			case Emote e -> {
				return frame(e, e.iconSeconds(), size);
			}
		}
		return r.resolve();
	}

	/** Fotogramma di un balletto. */
	static int[] frame(Emote e, float seconds, int size) {
		MeshRaster r = new MeshRaster(size);
				Pose pose = new Pose().solve(e, seconds);
				float lift = Math.max(0, pose.jump - 2);
				Matrix4f view = new Matrix4f().scale(r.size / 40f).translate(0, -15.5f, 0).rotateX(rad(8)).rotateY(rad(e.previewYaw() - 24)).scale(1, -1, -1).translate(0, lift - 24, 0);
				view.mulLocal(new Matrix4f().translation(r.size / 2f, r.size / 2f, 0));
				r.player(pose, e, view);
		return r.resolve();
	}

	private static float rad(float degrees) {
		return (float) Math.toRadians(degrees);
	}

	/** Porta nel mezzo dell'immagine tutto il modello. */
	private void fit(Mesh mesh, Matrix4f view) {
		float x0 = 1e9f;
		float y0 = 1e9f;
		float x1 = -1e9f;
		float y1 = -1e9f;
		Vector3f v = new Vector3f();
		for (Mesh.Part p : mesh.parts()) {
			Matrix4f m = new Matrix4f(view);
			if (p.motion != null) {
				p.motion.apply(m, 0.4f);
			}
			for (int i = 0; i < p.quads * 12; i += 3) {
				m.transformPosition(p.vertices[i], p.vertices[i + 1], p.vertices[i + 2], v);
				x0 = Math.min(x0, v.x);
				x1 = Math.max(x1, v.x);
				y0 = Math.min(y0, v.y);
				y1 = Math.max(y1, v.y);
			}
		}
		float s = size * 0.94f / Math.max(Math.max(x1 - x0, y1 - y0), 0.1f);
		view.mulLocal(new Matrix4f().translation(size / 2f, size / 2f, 0).scale(s).translate(-(x0 + x1) / 2, -(y0 + y1) / 2, 0));
	}

	private void mesh(Mesh mesh, Matrix4f view, float seconds) {
		Vector3f[] q = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
		Vector3f[] n = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
		int[] c = new int[4];
		float[] uv = new float[8];
		for (Mesh.Part p : mesh.parts()) {
			Matrix4f m = new Matrix4f(view);
			if (p.motion != null) {
				p.motion.apply(m, seconds);
			}
			Matrix3f normal = m.normal(new Matrix3f());
			for (int i = 0; i < p.quads; i++) {
				for (int k = 0; k < 4; k++) {
					m.transformPosition(p.vertices[i * 12 + k * 3], p.vertices[i * 12 + k * 3 + 1], p.vertices[i * 12 + k * 3 + 2], q[k]);
				}
				Material mat = p.materials[i];
				for (int k = 0; k < 4; k++) {
					int o = i * 4 + k;
					normal.transform(n[k].set(p.normals[o * 3], p.normals[o * 3 + 1], p.normals[o * 3 + 2])).normalize();
					c[k] = lit(p.colors[o], n[k], mat);
					uv[k * 2] = p.uvs[o * 2];
					uv[k * 2 + 1] = p.uvs[o * 2 + 1];
				}
				tri(q, c, uv, mat, 0, 1, 2);
				tri(q, c, uv, mat, 0, 2, 3);
			}
		}
	}

	private void player(Pose pose, Emote e, Matrix4f view) {
		Matrix4f root = part(new Matrix4f(view), pose, Pose.ROOT);
		for (int i = Pose.HEAD; i < Pose.PARTS; i++) {
			float[] b = Pose.BOXES[i];
			Matrix4f m = part(new Matrix4f(root), pose, i);
			if (pose.bend[i] == 0) {
				box(m, b, MANNEQUIN[i]);
			} else {
				limb(m, b, pose.bend[i], 0, MANNEQUIN[i]);
			}
			if (i == Pose.HEAD) {
				box(m, new float[] {-4.2f, -8.2f, -4.2f, 4.2f, -5.6f, 4.2f}, 0xFF5A3820);
				box(m, new float[] {-4.2f, -8.2f, 1, 4.2f, -1.5f, 4.2f}, 0xFF5A3820);
				box(m, new float[] {-3, -4, -4.1f, -1, -3, -4}, 0xFF23232B);
				box(m, new float[] {1, -4, -4.1f, 3, -3, -4}, 0xFF23232B);
			} else if (i == Pose.RIGHT_ARM || i == Pose.LEFT_ARM) {
				// manica corta
				box(m, new float[] {b[0] - 0.15f, b[1] - 0.1f, b[2] - 0.15f, b[3] + 0.15f, 1.4f, b[5] + 0.15f}, 0xFF3C82F0);
			}
		}
		if (e.prop() != null) {
			Matrix4f m = part(new Matrix4f(root), pose, e.prop().onHead() ? Pose.HEAD : Pose.RIGHT_ARM);
			mesh(e.prop().mesh(), propTransform(m, e.prop(), pose.bend[Pose.RIGHT_ARM]), 0);
		}
	}

	/** Dallo spazio della parte del modello a quello dell'oggetto: y in alto, z verso il davanti. */
	public static Matrix4f propTransform(Matrix4f part, Emote.Prop prop, float bend) {
		if (prop.onHead()) {
			return part.translate(0, -10, -8).scale(1, -1, -1);
		}
		// in mano l'oggetto punta in avanti rispetto al braccio
		return part.mul(BentLimb.at(9.5f, 4, bend)).translate(-1, 9.5f, 0).rotateX(rad(90)).scale(1, -1, -1);
	}

	private static Matrix4f part(Matrix4f m, Pose pose, int part) {
		float[] p = pose.pos[part];
		float[] r = pose.rot[part];
		return m.translate(p[0], p[1], p[2]).rotateZYX(r[2], r[1], r[0]);
	}

	private void limb(Matrix4f m, float[] b, float bend, float inflate, int argb) {
		BentLimb.build(b, bend, inflate, 0, 0, (p, n, uv) -> {
			int[] c = new int[4];
			for (int k = 0; k < 4; k++) {
				m.transformPosition(p[k] = new Vector3f(p[k]));
				Vector3f w = m.transformDirection(new Vector3f(n[k])).normalize();
				c[k] = lit(argb, w, Material.CLOTH);
			}
			tri(p, c, null, null, 0, 1, 2);
			tri(p, c, null, null, 0, 2, 3);
		});
	}

	private void box(Matrix4f m, float[] b, int argb) {
		int[][] faces = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
		Vector3f[] v = new Vector3f[8];
		for (int c = 0; c < 8; c++) {
			v[c] = m.transformPosition(new Vector3f(b[(c & 1) * 3], b[1 + (c >> 1 & 1) * 3], b[2 + (c >> 2) * 3]));
		}
		for (int[] f : faces) {
			quad(new Vector3f[] {v[f[0]], v[f[1]], v[f[2]], v[f[3]]}, argb);
		}
	}

	private void quad(Vector3f[] q, int argb) {
		Vector3f n = new Vector3f(q[2]).sub(q[0]).cross(new Vector3f(q[3]).sub(q[1]));
		if (n.lengthSquared() < 1e-9f) {
			return;
		}
		n.normalize();
		if (n.z < 0) {
			n.negate();
		}
		int c = lit(argb, n, Material.CLOTH);
		int[] all = {c, c, c, c};
		tri(q, all, null, null, 0, 1, 2);
		tri(q, all, null, null, 0, 2, 3);
	}

	/** Colore di un vertice illuminato dall'alto a sinistra, con il riflesso del materiale. */
	private static int lit(int argb, Vector3f n, Material mat) {
		boolean glow = Mesh.glows(argb);
		float light = glow ? 1.04f : 0.5f + 0.58f * Math.max(0, n.x * -0.35f + n.y * 0.65f + n.z * 0.67f);
		float s = glow ? 0 : mat.shine * (float) Math.pow(Math.max(0, n.x * -0.19f + n.y * 0.36f + n.z * 0.91f), mat.sharpness);
		return 0xFF000000 | ch(argb >> 16, light, s) << 16 | ch(argb >> 8, light, s) << 8 | ch(argb, light, s);
	}

	private static int ch(int v, float light, float shine) {
		float c = Math.min(255, (v & 255) * light);
		return Math.round(c + (255 - c) * shine);
	}

	private void tri(Vector3f[] q, int[] col, float[] uv, Material mat, int ia, int ib, int ic) {
		Vector3f a = q[ia];
		Vector3f b = q[ib];
		Vector3f c = q[ic];
		float area = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x);
		if (Math.abs(area) < 1e-6f) {
			return;
		}
		int[] texture = mat == null ? null : mat.pixels();
		int x0 = Math.max(0, (int) Math.floor(Math.min(a.x, Math.min(b.x, c.x))));
		int x1 = Math.min(size - 1, (int) Math.ceil(Math.max(a.x, Math.max(b.x, c.x))));
		int y0 = Math.max(0, (int) Math.floor(Math.min(a.y, Math.min(b.y, c.y))));
		int y1 = Math.min(size - 1, (int) Math.ceil(Math.max(a.y, Math.max(b.y, c.y))));
		for (int y = y0; y <= y1; y++) {
			for (int x = x0; x <= x1; x++) {
				float px = x + 0.5f;
				float py = y + 0.5f;
				float w0 = ((b.x - px) * (c.y - py) - (b.y - py) * (c.x - px)) / area;
				float w1 = ((c.x - px) * (a.y - py) - (c.y - py) * (a.x - px)) / area;
				float w2 = 1 - w0 - w1;
				if (w0 < 0 || w1 < 0 || w2 < 0) {
					continue;
				}
				float z = w0 * a.z + w1 * b.z + w2 * c.z;
				int i = (size - 1 - y) * size + x;
				if (z <= depth[i]) {
					continue;
				}
				depth[i] = z;
				int t = 255;
				if (texture != null) {
					int tx = Math.floorMod((int) Math.floor((w0 * uv[ia * 2] + w1 * uv[ib * 2] + w2 * uv[ic * 2]) * Material.SIZE), Material.SIZE);
					int ty = Math.floorMod((int) Math.floor((w0 * uv[ia * 2 + 1] + w1 * uv[ib * 2 + 1] + w2 * uv[ic * 2 + 1]) * Material.SIZE), Material.SIZE);
					t = texture[ty * Material.SIZE + tx] & 255;
				}
				int out = 0xFF000000;
				for (int k = 0; k < 24; k += 8) {
					out |= Math.min(255, (int) ((w0 * (col[ia] >> k & 255) + w1 * (col[ib] >> k & 255) + w2 * (col[ic] >> k & 255)) * t / 255)) << k;
				}
				color[i] = out;
			}
		}
	}

	private int[] resolve() {
		int n = size / SS;
		int[] out = new int[n * n];
		for (int i = 0; i < out.length; i++) {
			int r = 0;
			int g = 0;
			int b = 0;
			int count = 0;
			for (int k = 0; k < SS * SS; k++) {
				int c = color[(i / n * SS + k / SS) * size + i % n * SS + k % SS];
				if (c != 0) {
					r += c >> 16 & 255;
					g += c >> 8 & 255;
					b += c & 255;
					count++;
				}
			}
			if (count > 0) {
				out[i] = count * 255 / (SS * SS) << 24 | r / count << 16 | g / count << 8 | b / count;
			}
		}
		return out;
	}
}
