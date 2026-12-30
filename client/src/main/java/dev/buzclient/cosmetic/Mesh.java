package dev.buzclient.cosmetic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Modello 3D costruito da codice nello stile di Minecraft: cubi con una texture a pixel e sprite estrusi. Le forme
 * curve vengono scomposte in cubetti da {@link #build}, che calcola anche le ombre nelle pieghe. È diviso in parti; ognuna può avere un
 * movimento proprio (ali che battono, eliche, oggetti che orbitano).
 */
public final class Mesh {
	/** Movimento di una parte in funzione del tempo in secondi. */
	public interface Motion {
		void apply(Matrix4f matrix, float seconds);
	}

	/** Per ogni quad: 4 vertici, ognuno con 3 coordinate, 3 di normale, 2 di trama e un colore ARGB; più un materiale. */
	public static final class Part {
		public float[] vertices = new float[12 * 32];
		public float[] normals = new float[12 * 32];
		public float[] uvs = new float[8 * 32];
		public int[] colors = new int[4 * 32];
		public Material[] materials = new Material[32];
		public int quads;
		public final Motion motion;
		/** Materiali usati da questa parte, senza ripetizioni. */
		public Material[] used = {};
		/** Per ogni materiale di {@link #used}, i suoi quad: chi disegna non deve scorrere tutta la parte ogni volta. */
		public int[][] byMaterial = {};
		/** Piano di ogni quad (normale verso l'esterno e distanza): dice subito se la faccia guarda la telecamera. */
		public float[] planes = {};

		private Part(Motion motion) {
			this.motion = motion;
		}

		private void resize(int n) {
			vertices = Arrays.copyOf(vertices, n * 12);
			normals = Arrays.copyOf(normals, n * 12);
			uvs = Arrays.copyOf(uvs, n * 8);
			colors = Arrays.copyOf(colors, n * 4);
			materials = Arrays.copyOf(materials, n);
		}
	}

	/** Alpha usata come segnale nei colori: 0xFE = luminoso, ignora la luce del mondo. */
	private static final int GLOW_ALPHA = 0xFE000000;
	private static final int NO_FADE = -1;

	private final List<Part> parts = new ArrayList<>();
	private final Deque<Matrix4f> stack = new ArrayDeque<>();
	private Matrix4f m = new Matrix4f();
	private Part part;
	private int color = 0xFFFFFFFF;
	private int fade = NO_FADE;
	private int[] around;
	private Material base = Material.SMOOTH;
	private Material material = Material.SMOOTH;

	public Mesh() {
		part(null);
	}

	/** Materiale dei pezzi che non ne chiedono uno con {@link #mat}. */
	public Mesh(Material base) {
		this();
		this.base = base;
		this.material = base;
	}

	public List<Part> parts() {
		return parts;
	}

	public static boolean glows(int color) {
		return (color & 0xFF000000) == GLOW_ALPHA;
	}

	public Mesh build() {
		parts.removeIf(p -> p.quads == 0);
		parts.forEach(this::pixelate);
		for (Part p : parts) {
			p.resize(p.quads);
			p.used = Arrays.stream(p.materials).distinct().toArray(Material[]::new);
			p.byMaterial = Arrays.stream(p.used).map(u -> java.util.stream.IntStream.range(0, p.quads).filter(q -> p.materials[q] == u).toArray()).toArray(int[][]::new);
		}
		parts.forEach(Mesh::planes);
		shade();
		return this;
	}

	private static void planes(Part p) {
		p.planes = new float[p.quads * 4];
		float[] v = p.vertices;
		for (int q = 0; q < p.quads; q++) {
			int o = q * 12;
			Vector3f n = new Vector3f(v[o + 6] - v[o], v[o + 7] - v[o + 1], v[o + 8] - v[o + 2])
					.cross(v[o + 9] - v[o + 3], v[o + 10] - v[o + 4], v[o + 11] - v[o + 5]).normalize();
			p.planes[q * 4] = n.x;
			p.planes[q * 4 + 1] = n.y;
			p.planes[q * 4 + 2] = n.z;
			// il vertice più interno: su un quad non perfettamente piano si sbaglia solo per eccesso
			float least = Float.MAX_VALUE;
			for (int i = 0; i < 12; i += 3) {
				least = Math.min(least, n.x * v[o + i] + n.y * v[o + i + 1] + n.z * v[o + i + 2]);
			}
			p.planes[q * 4 + 3] = least;
		}
	}

	public int quadCount() {
		return parts.stream().mapToInt(p -> p.quads).sum();
	}

	// ------------------------------------------------------------------ cubetti

	/** Lato dei cubetti in cui vengono scomposte le forme curve. */
	private float voxel = 0.5f;

	public Mesh voxels(float size) {
		voxel = size;
		return this;
	}

	/** Colore da usare in un punto della superficie, o -1 per lasciare quello corrente. */
	public interface Paint {
		int at(float x, float y, float z);
	}

	private Paint paint;

	/** Disegno applicato ai prossimi {@link #cube}: strisce, macchie, pancia chiara. null per toglierlo. */
	public Mesh paint(Paint p) {
		paint = p;
		return this;
	}

	private static final class Cell {
		float r;
		float g;
		float b;
		int n;
		int glow;
		Material material;
	}

	/** Trasforma le forme curve in cubetti, come i modelli di Minecraft; quello che è già a cubi resta com'è. */
	private void pixelate(Part p) {
		if (Arrays.stream(p.materials, 0, p.quads).allMatch(m -> m == Material.PIXEL)) {
			return;
		}
		java.util.Map<Long, Cell> cells = new java.util.HashMap<>();
		Part old = new Part(null);
		old.vertices = p.vertices;
		old.normals = p.normals;
		old.uvs = p.uvs;
		old.colors = p.colors;
		old.materials = p.materials;
		old.quads = p.quads;
		p.vertices = new float[12 * 32];
		p.normals = new float[12 * 32];
		p.uvs = new float[8 * 32];
		p.colors = new int[4 * 32];
		p.materials = new Material[32];
		p.quads = 0;
		float[] v = new float[3];
		for (int q = 0; q < old.quads; q++) {
			int o = q * 12;
			if (old.materials[q] == Material.PIXEL) {
				copy(old, q, p);
				continue;
			}
			float size = 0;
			for (int a = 0; a < 4; a++) {
				int b = (a + 1) % 4;
				size = Math.max(size, new Vector3f(old.vertices[o + a * 3], old.vertices[o + a * 3 + 1], old.vertices[o + a * 3 + 2])
						.distance(old.vertices[o + b * 3], old.vertices[o + b * 3 + 1], old.vertices[o + b * 3 + 2]));
			}
			int n = Math.min(80, (int) Math.ceil(size / voxel * 2.4f) + 1);
			int c = old.colors[q * 4];
			int d = old.colors[q * 4 + 2];
			for (int i = 0; i < n; i++) {
				for (int j = 0; j < n; j++) {
					float u = (i + 0.5f) / n;
					float w = (j + 0.5f) / n;
					for (int k = 0; k < 3; k++) {
						// appena sotto la superficie, così una faccia sul confine non riempie due file
						v[k] = (old.vertices[o + k] * (1 - u) + old.vertices[o + 3 + k] * u) * (1 - w) + (old.vertices[o + 9 + k] * (1 - u) + old.vertices[o + 6 + k] * u) * w
								- old.normals[o + k] * 0.06f;
					}
					Cell cell = cells.computeIfAbsent(key((int) Math.floor(v[0] / voxel), (int) Math.floor(v[1] / voxel), (int) Math.floor(v[2] / voxel)), x -> new Cell());
					int rgb = mix(c, d, w);
					cell.r += rgb >> 16 & 255;
					cell.g += rgb >> 8 & 255;
					cell.b += rgb & 255;
					cell.n++;
					cell.glow += glows(c) ? 1 : 0;
					cell.material = old.materials[q];
				}
			}
		}
		Part before = part;
		Matrix4f m0 = m;
		part = p;
		m = new Matrix4f();
		int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
		int oldColor = color;
		java.util.Set<Long> hidden = enclosed(cells.keySet());
		for (var e : cells.entrySet()) {
			int x = unkey(e.getKey(), 40);
			int y = unkey(e.getKey(), 20);
			int z = unkey(e.getKey(), 0);
			Cell cell = e.getValue();
			int rgb = Math.round(cell.r / cell.n) << 16 | Math.round(cell.g / cell.n) << 8 | Math.round(cell.b / cell.n);
			boolean glow = cell.glow * 2 > cell.n;
			color = (glow ? GLOW_ALPHA : 0xFF000000) | tone(rgb, cell.material, x, y, z, glow);
			for (int[] d : dirs) {
				long next = key(x + d[0], y + d[1], z + d[2]);
				if (!cells.containsKey(next) && !hidden.contains(next)) {
					face((x + 0.5f) * voxel, (y + 0.5f) * voxel, (z + 0.5f) * voxel, voxel / 2, d);
				}
			}
		}
		color = oldColor;
		m = m0;
		part = before;
	}

	/**
	 * Spazi vuoti chiusi dentro il modello. Le forme sono gusci cavi: le facce che guardano lì dentro non si vedono mai
	 * e disegnarle costerebbe quasi quanto quelle fuori.
	 */
	static java.util.Set<Long> enclosed(java.util.Set<Long> cells) {
		int[] min = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
		int[] max = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
		for (long k : cells) {
			for (int a = 0; a < 3; a++) {
				int c = unkey(k, 40 - 20 * a);
				min[a] = Math.min(min[a], c - 1);
				max[a] = Math.max(max[a], c + 1);
			}
		}
		if (cells.isEmpty()) {
			return java.util.Set.of();
		}
		int w = max[0] - min[0] + 1, h = max[1] - min[1] + 1, d = max[2] - min[2] + 1;
		if ((long) w * h * d > 4_000_000) {
			return java.util.Set.of();
		}
		// 0 = da scoprire, 1 = pieno, 2 = raggiungibile da fuori
		byte[] grid = new byte[w * h * d];
		for (long k : cells) {
			grid[((unkey(k, 40) - min[0]) * h + unkey(k, 20) - min[1]) * d + unkey(k, 0) - min[2]] = 1;
		}
		int[] todo = new int[grid.length];
		int n = 1;
		grid[0] = 2;
		while (n > 0) {
			int at = todo[--n];
			int z = at % d, y = at / d % h, x = at / d / h;
			if (x > 0 && grid[at - h * d] == 0) {
				grid[todo[n++] = at - h * d] = 2;
			}
			if (x < w - 1 && grid[at + h * d] == 0) {
				grid[todo[n++] = at + h * d] = 2;
			}
			if (y > 0 && grid[at - d] == 0) {
				grid[todo[n++] = at - d] = 2;
			}
			if (y < h - 1 && grid[at + d] == 0) {
				grid[todo[n++] = at + d] = 2;
			}
			if (z > 0 && grid[at - 1] == 0) {
				grid[todo[n++] = at - 1] = 2;
			}
			if (z < d - 1 && grid[at + 1] == 0) {
				grid[todo[n++] = at + 1] = 2;
			}
		}
		java.util.Set<Long> out = new java.util.HashSet<>();
		for (int at = 0; at < grid.length; at++) {
			if (grid[at] == 0) {
				out.add(key(at / d / h + min[0], at / d % h + min[1], at % d + min[2]));
			}
		}
		return out;
	}

	private static void copy(Part from, int q, Part to) {
		if (to.quads == to.materials.length) {
			to.resize(to.quads * 2);
		}
		System.arraycopy(from.vertices, q * 12, to.vertices, to.quads * 12, 12);
		System.arraycopy(from.normals, q * 12, to.normals, to.quads * 12, 12);
		System.arraycopy(from.colors, q * 4, to.colors, to.quads * 4, 4);
		to.materials[to.quads++] = Material.PIXEL;
	}

	private static long key(int x, int y, int z) {
		return (x & 0xFFFFFL) << 40 | (y & 0xFFFFFL) << 20 | z & 0xFFFFFL;
	}

	private static int unkey(long k, int shift) {
		return (int) (k >> shift) << 12 >> 12;
	}

	private void face(float x, float y, float z, float h, int[] d) {
		Vector3f a = d[0] != 0 ? v(0, h, 0) : v(h, 0, 0);
		Vector3f b = d[2] != 0 ? v(0, h, 0) : v(0, 0, h);
		pixelQuad(v(x + d[0] * h, y + d[1] * h, z + d[2] * h), a, b, v(d[0], d[1], d[2]));
	}

	private void pixelQuad(Vector3f c, Vector3f a, Vector3f b, Vector3f normal) {
		material = Material.PIXEL;
		int f = fade;
		fade = NO_FADE;
		quad(new Vector3f[] {new Vector3f(c).sub(a).sub(b), new Vector3f(c).add(a).sub(b), new Vector3f(c).add(a).add(b), new Vector3f(c).sub(a).add(b)},
				null, null, null, new Vector3f(c).sub(normal));
		fade = f;
	}

	/** Variazione di tono di ogni pixel, dipinta a mano secondo il materiale. */
	private static int tone(int rgb, Material mat, int x, int y, int z, boolean glow) {
		float n = hash(x, y, z);
		float k = switch (mat) {
			case METAL -> Math.floorMod(x + y + z, 7) < 2 ? 1.16f : n < 0.3f ? 0.93f : 1;
			case GLOSS -> n < 0.15f ? 0.96f : 1;
			case FUR, FEATHER -> 0.9f + 0.05f * (int) (hash(x, y / 3, z) * 4);
			case WOOD, STRAW -> Math.floorMod(x + z + (int) (hash(0, y / 4, 0) * 2), 3) == 0 ? 0.84f : n < 0.2f ? 0.94f : 1;
			case KNIT, CLOTH, LEATHER, SCALES, PAPER, VELVET -> 0.9f + 0.05f * (int) (n * 4);
			default -> 0.94f + 0.04f * (int) (n * 3);
		};
		if (glow) {
			k = 1 + (k - 1) * 0.4f;
		}
		return tint(rgb, k, k, k);
	}

	private static float hash(int x, int y, int z) {
		int h = x * 374761393 + y * 668265263 + z * 1442695041;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFF) / 65536f;
	}

	/** Parallelepipedo con una texture a pixel da 1; (x, y, z) è l'angolo basso, sinistro e dietro. */
	public Mesh cube(float x, float y, float z, float w, float h, float d) {
		return cube(x, y, z, w, h, d, 1);
	}

	/** Come sopra, con pixel di lato {@code px}. */
	public Mesh cube(float x, float y, float z, float w, float h, float d, float px) {
		Material mat = material == Material.PIXEL ? base : material;
		int c0 = color;
		boolean glow = glows(c0);
		float[] lo = {x, y, z};
		float[] size = {w, h, d};
		for (int axis = 0; axis < 3; axis++) {
			int ia = axis == 0 ? 2 : 0;
			int ib = axis == 1 ? 2 : 1;
			int na = Math.max(1, Math.round(size[ia] / px));
			int nb = Math.max(1, Math.round(size[ib] / px));
			for (int side = 0; side < 2; side++) {
				Vector3f normal = new Vector3f().setComponent(axis, side * 2 - 1);
				for (int j = 0; j < nb; j++) {
					int from = 0;
					int run = 0;
					for (int i = 0; i <= na; i++) {
						int c = 0;
						if (i < na) {
							float[] p = new float[3];
							p[axis] = lo[axis] + side * size[axis];
							p[ia] = lo[ia] + (i + 0.5f) * size[ia] / na;
							p[ib] = lo[ib] + (j + 0.5f) * size[ib] / nb;
							int rgb = paint == null ? -1 : paint.at(p[0], p[1], p[2]);
							if (rgb < 0) {
								rgb = c0 & 0xFFFFFF;
								if (fade != NO_FADE) {
									rgb = mixOf(rgb, fade, Math.round((1 - (p[1] - y) / h) * 4) / 4f);
								}
							}
							rgb = tone(rgb, mat, (int) Math.floor(p[0] / px) + axis * 31, (int) Math.floor(p[1] / px) + side * 17, (int) Math.floor(p[2] / px), glow);
							// la fila più bassa dei lati è un filo più scura, come nelle texture dipinte a mano
							float edge = axis != 1 && nb > 2 && !glow ? j == 0 ? 0.9f : j == nb - 1 ? 1.05f : 1 : 1;
							c = (c0 & 0xFF000000) | tint(rgb, edge, edge, edge);
						}
						if (i > from && (i == na || c != run)) {
							color = run;
							Vector3f mid = new Vector3f().setComponent(axis, lo[axis] + side * size[axis])
									.setComponent(ia, lo[ia] + (from + i) * 0.5f * size[ia] / na).setComponent(ib, lo[ib] + (j + 0.5f) * size[ib] / nb);
							pixelQuad(mid, new Vector3f().setComponent(ia, (i - from) * 0.5f * size[ia] / na), new Vector3f().setComponent(ib, 0.5f * size[ib] / nb), normal);
							from = i;
						}
						run = c;
					}
				}
			}
		}
		color = c0;
		material = mat;
		return this;
	}

	/** Cubo centrato in x e z, appoggiato a {@code y}. */
	public Mesh block(float x, float y, float z, float w, float h, float d) {
		return cube(x - w / 2, y, z - d / 2, w, h, d, 1);
	}

	/**
	 * Disegno a pixel estruso nel piano XY, centrato in (x, y, z), con le righe dall'alto al basso. {@code key} elenca i
	 * caratteri usati e {@code colors} il loro colore; gli altri sono trasparenti. Un colore con alpha 0xFE è luminoso.
	 */
	public Mesh art(float x, float y, float z, float px, float depth, String key, int[] colors, String... rows) {
		int w = 0;
		for (String r : rows) {
			w = Math.max(w, r.length());
		}
		int width = w;
		return sprite(x - w * px / 2, y - rows.length * px / 2, z, px, depth, w, rows.length, (i, j) -> {
			String r = rows[rows.length - 1 - j];
			int k = i < r.length() ? key.indexOf(r.charAt(i)) : -1;
			return k < 0 || i >= width ? 0 : colors[k] >>> 24 == 0 ? colors[k] | 0xFF000000 : colors[k];
		});
	}

	/** Pixel (colonna, riga dal basso) di uno sprite; 0 = vuoto. */
	public interface Sprite {
		int at(int i, int j);
	}

	public Mesh sprite(float x, float y, float z, float px, float depth, int w, int h, Sprite s) {
		int c0 = color;
		Material mat = material == Material.PIXEL ? base : material;
		float p = px / 2;
		float d = depth / 2;
		for (int j = 0; j < h; j++) {
			for (int i = 0; i < w; i++) {
				int c = s.at(i, j);
				if (c == 0) {
					continue;
				}
				color = c & 0xFF000000 | tone(c & 0xFFFFFF, mat, i, j, 3, glows(c));
				float cx = x + (i + 0.5f) * px;
				float cy = y + (j + 0.5f) * px;
				pixelQuad(v(cx, cy, z + d), v(p, 0, 0), v(0, p, 0), v(0, 0, 1));
				pixelQuad(v(cx, cy, z - d), v(p, 0, 0), v(0, p, 0), v(0, 0, -1));
				for (int k = -1; k <= 1; k += 2) {
					if (i + k < 0 || i + k >= w || s.at(i + k, j) == 0) {
						pixelQuad(v(cx + k * p, cy, z), v(0, p, 0), v(0, 0, d), v(k, 0, 0));
					}
					if (j + k < 0 || j + k >= h || s.at(i, j + k) == 0) {
						pixelQuad(v(cx, cy + k * p, z), v(p, 0, 0), v(0, 0, d), v(0, k, 0));
					}
				}
			}
		}
		color = c0;
		material = mat;
		return this;
	}

	// ------------------------------------------------------------------ ossa

	private final Deque<Motion> bones = new ArrayDeque<>();
	private static final Motion STILL = (mat, t) -> {
	};

	/** Le forme fino a {@link #end} si muovono così, oltre a seguire l'osso che le contiene. */
	public Mesh bone(Motion local) {
		Motion parent = bones.peek();
		bones.push(parent == null || parent == STILL ? local : (mat, t) -> {
			parent.apply(mat, t);
			local.apply(mat, t);
		});
		return part(bones.peek());
	}

	/** Angoli in gradi in funzione del tempo. */
	public interface Angles {
		float[] at(float t);
	}

	/** Osso che gira attorno a un perno, nelle coordinate del modello. */
	public Mesh joint(float x, float y, float z, Angles a) {
		Matrix4f here = new Matrix4f(m);
		Matrix4f back = new Matrix4f(m).invert();
		return bone((mat, t) -> {
			float[] r = a.at(t);
			mat.mul(here).translate(x, y, z).rotateZYX((float) Math.toRadians(r[2]), (float) Math.toRadians(r[1]), (float) Math.toRadians(r[0])).translate(-x, -y, -z).mul(back);
		});
	}

	/** Osso che si ingrandisce e rimpicciolisce attorno a un punto: palpebre, fiamme, scintille. */
	public Mesh grow(float x, float y, float z, Angles scale) {
		return bone((mat, t) -> {
			float[] k = scale.at(t);
			mat.translate(x, y, z).scale(Math.max(0.001f, k[0]), Math.max(0.001f, k[1]), Math.max(0.001f, k[2])).translate(-x, -y, -z);
		});
	}

	public Mesh end() {
		bones.pop();
		return part(bones.isEmpty() ? null : bones.peek());
	}

	// ------------------------------------------------------------------ ombre

	private static final Vector3f[] RAYS = rays();

	private static Vector3f[] rays() {
		Vector3f[] out = new Vector3f[26];
		for (int i = 0; i < out.length; i++) {
			float y = 1 - (i + 0.5f) * 2 / out.length;
			float r = (float) Math.sqrt(1 - y * y);
			double a = i * 2.399963;
			out[i] = new Vector3f((float) Math.cos(a) * r, y, (float) Math.sin(a) * r);
		}
		return out;
	}

	private static final float CELL = 0.5f;

	private static long cell(float x, float y, float z) {
		return ((long) Math.floor(x / CELL) & 0xFFFFF) << 40 | ((long) Math.floor(y / CELL) & 0xFFFFF) << 20 | (long) Math.floor(z / CELL) & 0xFFFFF;
	}

	/** Scurisce i punti chiusi tra altre superfici; gli oggetti luminosi prendono solo una leggera sfumatura. */
	private void shade() {
		for (Part p : parts) {
			Set<Long> solid = new HashSet<>();
			for (Part other : parts) {
				// le parti ferme si fanno ombra tra loro, quelle in movimento solo da sole
				if (other == p || p.motion == null && other.motion == null) {
					occupy(other, solid);
				}
			}
			for (int i = 0; i < p.quads * 4; i++) {
				if (i % 4 != 0) {
					// ogni pixel ha un tono solo
					p.colors[i] = p.colors[i - 1];
					continue;
				}
				float nx = p.normals[i * 3];
				float ny = p.normals[i * 3 + 1];
				float nz = p.normals[i * 3 + 2];
				int c = p.colors[i];
				if (glows(c)) {
					float l = 0.8f + 0.2f * Math.max(0, nx * 0.25f + ny * 0.65f + nz * 0.7f);
					p.colors[i] = GLOW_ALPHA | tint(c, l, l, l);
					continue;
				}
				float ox = (p.vertices[i * 3] + p.vertices[i * 3 + 6]) / 2 + nx * 0.75f;
				float oy = (p.vertices[i * 3 + 1] + p.vertices[i * 3 + 7]) / 2 + ny * 0.75f;
				float oz = (p.vertices[i * 3 + 2] + p.vertices[i * 3 + 8]) / 2 + nz * 0.75f;
				float hit = 0;
				float total = 0;
				for (Vector3f d : RAYS) {
					float w = d.x * nx + d.y * ny + d.z * nz;
					if (w < 0.15f) {
						continue;
					}
					total += w;
					for (int k = 0; k < 4; k++) {
						float t = 0.5f + k * 0.75f;
						if (solid.contains(cell(ox + d.x * t, oy + d.y * t, oz + d.z * t))) {
							hit += w * (1 - k * 0.2f);
							break;
						}
					}
				}
				float ao = 1 - 0.1f * Math.round(4 * hit / Math.max(0.01f, total));
				// le ombre tendono al blu, come nei modelli dipinti a mano
				p.colors[i] = 0xFF000000 | tint(c, ao, ao * 0.98f + 0.02f, (float) Math.pow(ao, 0.8));
			}
		}
	}

	private static void occupy(Part p, Set<Long> solid) {
		for (int q = 0; q < p.quads; q++) {
			int o = q * 12;
			float size = 0;
			for (int k = 0; k < 3; k++) {
				size = Math.max(size, Math.max(Math.abs(p.vertices[o + k] - p.vertices[o + 3 + k]), Math.abs(p.vertices[o + k] - p.vertices[o + 9 + k])));
				size = Math.max(size, Math.abs(p.vertices[o + k] - p.vertices[o + 6 + k]));
			}
			int n = Math.min(40, (int) Math.ceil(size / 0.4f) + 1);
			for (int i = 0; i <= n; i++) {
				for (int j = 0; j <= n; j++) {
					float u = i / (float) n;
					float v = j / (float) n;
					float[] c = new float[3];
					for (int k = 0; k < 3; k++) {
						c[k] = (p.vertices[o + k] * (1 - u) + p.vertices[o + 3 + k] * u) * (1 - v) + (p.vertices[o + 9 + k] * (1 - u) + p.vertices[o + 6 + k] * u) * v;
					}
					solid.add(cell(c[0], c[1], c[2]));
				}
			}
		}
	}

	private static int tint(int c, float r, float g, float b) {
		return Math.min(255, Math.round((c >> 16 & 255) * r)) << 16 | Math.min(255, Math.round((c >> 8 & 255) * g)) << 8 | Math.min(255, Math.round((c & 255) * b));
	}

	/** Colore a metà strada tra due. */
	static int mixOf(int a, int b, float t) {
		return mix(a, b, t) & 0xFFFFFF;
	}

	/** Versione più scura di un colore. */
	static int shadeOf(int rgb, float k) {
		return tint(rgb, k, k, k);
	}

	private static int mix(int a, int b, float t) {
		int out = a & 0xFF000000;
		for (int s = 0; s < 24; s += 8) {
			out |= Math.round((a >> s & 255) * (1 - t) + (b >> s & 255) * t) << s;
		}
		return out;
	}

	// ------------------------------------------------------------------ stato

	/** Le forme aggiunte da qui in poi si muovono con {@code motion}. */
	public Mesh part(Motion motion) {
		part = new Part(motion);
		parts.add(part);
		return this;
	}

	/** Parte che gira attorno all'asse verticale passante per (x, z). */
	public Mesh spinning(float x, float z, float turnsPerSecond) {
		return part((mat, t) -> mat.translate(x, 0, z).rotateY(t * turnsPerSecond * 6.2832f).translate(-x, 0, -z));
	}

	/** Parte che galleggia su e giù. */
	public Mesh floating(float amount, float speed) {
		return part((mat, t) -> mat.translate(0, (float) Math.sin(t * speed) * amount, 0));
	}

	/** Colore; l'oro e i grigi metallici diventano metallo da soli, il resto torna al materiale di base. */
	public Mesh c(int rgb) {
		color = 0xFF000000 | rgb;
		fade = NO_FADE;
		material = switch (rgb) {
			case 0xFFC63C, 0x9AA5B5, 0x6B7686, 0x59627A, 0xB9C3D1, 0x8793A5, 0x8C97AE, 0x6D7890, 0xD99A14 -> Material.METAL;
			default -> base;
		};
		return this;
	}

	public Mesh c(int rgb, Material mat) {
		c(rgb);
		material = mat;
		return this;
	}

	public Mesh glow(int rgb) {
		color = GLOW_ALPHA | (rgb & 0xFFFFFF);
		fade = NO_FADE;
		material = Material.GLOSS;
		return this;
	}

	/** Materiale fino al prossimo cambio di colore. */
	public Mesh mat(Material mat) {
		material = mat;
		return this;
	}

	/** Le superfici a fasce (tubi, torniti, piume, lame) sfumano verso questo colore fino al prossimo cambio. */
	public Mesh to(int rgb) {
		fade = rgb & 0xFFFFFF;
		return this;
	}

	/** Spicchi di colore attorno alla prossima superficie tornita. */
	public Mesh around(int... colors) {
		around = colors;
		return this;
	}

	public Mesh push() {
		stack.push(new Matrix4f(m));
		return this;
	}

	public Mesh pop() {
		m = stack.pop();
		return this;
	}

	public Mesh at(float x, float y, float z) {
		m.translate(x, y, z);
		return this;
	}

	/** Rotazione in gradi. */
	public Mesh rot(float x, float y, float z) {
		m.rotateZYX((float) Math.toRadians(z), (float) Math.toRadians(y), (float) Math.toRadians(x));
		return this;
	}

	public Mesh scale(float x, float y, float z) {
		m.scale(x, y, z);
		return this;
	}

	// ------------------------------------------------------------------ quadrilateri

	private static Vector3f v(float x, float y, float z) {
		return new Vector3f(x, y, z);
	}

	/** Faccia piatta, con la trama proiettata lungo la direzione che guarda. */
	private void flat(Vector3f a, Vector3f b, Vector3f c, Vector3f d, Vector3f center) {
		quad(new Vector3f[] {a, b, c, d}, null, null, null, center);
	}

	/** {@code n} e {@code uv} possono mancare; {@code t} è la posizione nella sfumatura di ogni vertice. */
	private void quad(Vector3f[] p, Vector3f[] n, float[] uv, float[] t, Vector3f center) {
		Vector3f face = new Vector3f(p[2]).sub(p[0]).cross(new Vector3f(p[3]).sub(p[1]));
		if (face.lengthSquared() < 1e-9f) {
			return;
		}
		face.normalize();
		Vector3f out = new Vector3f(p[0]).add(p[1]).add(p[2]).add(p[3]).mul(0.25f).sub(center);
		if (face.dot(out) < 0) {
			face.negate();
		}
		Matrix3f nm = new Matrix3f();
		m.normal(nm);
		Vector3f[] w = new Vector3f[4];
		Vector3f[] wn = new Vector3f[4];
		for (int i = 0; i < 4; i++) {
			w[i] = m.transformPosition(new Vector3f(p[i]));
			Vector3f s = n == null ? new Vector3f(face) : new Vector3f(n[i]);
			if (s.dot(face) < 0) {
				s.negate();
			}
			wn[i] = nm.transform(s).normalize();
		}
		Vector3f worldFace = nm.transform(new Vector3f(face));
		boolean flip = new Vector3f(w[2]).sub(w[0]).cross(new Vector3f(w[3]).sub(w[1])).dot(worldFace) < 0;
		if (part.quads == part.materials.length) {
			part.resize(part.quads * 2);
		}
		float ax = Math.abs(face.x);
		float ay = Math.abs(face.y);
		float az = Math.abs(face.z);
		float scale = (float) Math.cbrt(Math.abs(m.determinant3x3()));
		for (int i = 0; i < 4; i++) {
			int k = flip ? 3 - i : i;
			int o = part.quads * 4 + i;
			set(part.vertices, o * 3, w[k]);
			set(part.normals, o * 3, wn[k]);
			float u;
			float y;
			if (uv != null) {
				u = uv[k * 2];
				y = uv[k * 2 + 1];
			} else {
				u = ax > ay && ax > az ? p[k].z : p[k].x;
				y = ay >= ax && ay >= az ? p[k].z : p[k].y;
			}
			float q = Material.DENSITY * scale / Material.SIZE;
			part.uvs[o * 2] = u * q;
			part.uvs[o * 2 + 1] = -y * q;
			part.colors[o] = fade == NO_FADE || t == null ? color : mix(color, fade, Math.clamp(t[k], 0, 1));
		}
		part.materials[part.quads++] = material;
	}

	private static void set(float[] a, int o, Vector3f v) {
		a[o] = v.x;
		a[o + 1] = v.y;
		a[o + 2] = v.z;
	}

	/**
	 * Superficie a griglia con normali morbide: {@code rows} fasce di punti, chiuse ad anello se {@code closed}.
	 * {@code centers} dà per ogni fascia un punto interno, che decide da che parte guarda la superficie.
	 */
	private void grid(Vector3f[][] rows, boolean closed, Vector3f[] centers, float uWidth) {
		int nr = rows.length;
		int nc = rows[0].length;
		Vector3f[][] normal = new Vector3f[nr][nc];
		float[] v = new float[nr];
		for (int r = 0; r < nr; r++) {
			for (int c = 0; c < nc; c++) {
				Vector3f du = new Vector3f(rows[r][closed ? (c + 1) % nc : Math.min(nc - 1, c + 1)]).sub(rows[r][closed ? (c + nc - 1) % nc : Math.max(0, c - 1)]);
				Vector3f dv = new Vector3f(rows[Math.min(nr - 1, r + 1)][c]).sub(rows[Math.max(0, r - 1)][c]);
				Vector3f n = du.cross(dv);
				if (n.lengthSquared() < 1e-8f) {
					// punta: la normale segue l'asse
					n.set(rows[r][c]).sub(centers[r == 0 ? Math.min(1, nr - 1) : r - 1]);
					if (n.lengthSquared() < 1e-8f) {
						n.set(0, 1, 0);
					}
				}
				n.normalize();
				if (n.dot(new Vector3f(rows[r][c]).sub(centers[r])) < 0) {
					n.negate();
				}
				normal[r][c] = n;
			}
			if (r > 0) {
				float d = 0;
				for (int c = 0; c < nc; c++) {
					d += rows[r][c].distance(rows[r - 1][c]) / nc;
				}
				v[r] = v[r - 1] + d;
			}
		}
		if (uWidth <= 0) {
			float longest = 0;
			for (Vector3f[] row : rows) {
				float len = 0;
				for (int c = 0; c < (closed ? nc : nc - 1); c++) {
					len += row[c].distance(row[(c + 1) % nc]);
				}
				longest = Math.max(longest, len);
			}
			// un numero intero di ripetizioni: la giuntura non si vede
			uWidth = Math.max(1, Math.round(longest / 2)) * 2;
		}
		int span = closed ? nc : nc - 1;
		for (int r = 0; r + 1 < nr; r++) {
			Vector3f center = new Vector3f(centers[r]).add(centers[r + 1]).mul(0.5f);
			for (int c = 0; c < span; c++) {
				int d = (c + 1) % nc;
				if (around != null) {
					color = 0xFF000000 | around[c * around.length / span];
				}
				float u0 = uWidth * c / span;
				float u1 = uWidth * (c + 1) / span;
				float t0 = v[nr - 1] == 0 ? 0 : v[r] / v[nr - 1];
				float t1 = v[nr - 1] == 0 ? 0 : v[r + 1] / v[nr - 1];
				quad(new Vector3f[] {rows[r][c], rows[r][d], rows[r + 1][d], rows[r + 1][c]},
						new Vector3f[] {normal[r][c], normal[r][d], normal[r + 1][d], normal[r + 1][c]},
						new float[] {u0, v[r], u1, v[r], u1, v[r + 1], u0, v[r + 1]}, new float[] {t0, t0, t1, t1}, center);
			}
		}
		around = null;
	}

	// ------------------------------------------------------------------ forme semplici

	/** Parallelepipedo centrato in (x, y, z), con gli spigoli smussati. */
	public Mesh box(float x, float y, float z, float w, float h, float d) {
		float min = Math.min(w, Math.min(h, d));
		float max = Math.max(w, Math.max(h, d));
		return box(x, y, z, w, h, d, max < 1 || min < 0.2f ? 0 : Math.min(0.4f, min * 0.2f));
	}

	public Mesh box(float x, float y, float z, float w, float h, float d, float bevel) {
		float[] half = {w / 2, h / 2, d / 2};
		Vector3f o = v(x, y, z);
		Vector3f[][] p = new Vector3f[8][3];
		for (int i = 0; i < 8; i++) {
			for (int axis = 0; axis < 3; axis++) {
				Vector3f q = new Vector3f();
				for (int k = 0; k < 3; k++) {
					q.setComponent(k, ((i >> k & 1) == 0 ? -1 : 1) * (k == axis ? half[k] : half[k] - bevel));
				}
				p[i][axis] = q.add(o);
			}
		}
		for (int axis = 0; axis < 3; axis++) {
			int a = 1 << (axis + 1) % 3;
			int b = 1 << (axis + 2) % 3;
			for (int side = 0; side < 2; side++) {
				int s = side << axis;
				flat(p[s][axis], p[s | a][axis], p[s | a | b][axis], p[s | b][axis], o);
			}
			if (bevel <= 0) {
				continue;
			}
			// spigoli paralleli a questo asse, tra le altre due facce
			int i1 = (axis + 1) % 3;
			int i2 = (axis + 2) % 3;
			for (int k = 0; k < 4; k++) {
				int s = (k & 1) * a | (k >> 1) * b;
				int e = s | 1 << axis;
				Vector3f n1 = new Vector3f().setComponent(i1, (k & 1) == 0 ? -1 : 1);
				Vector3f n2 = new Vector3f().setComponent(i2, k >> 1 == 0 ? -1 : 1);
				quad(new Vector3f[] {p[s][i1], p[s][i2], p[e][i2], p[e][i1]}, new Vector3f[] {n1, n2, n2, n1}, null, null, o);
			}
		}
		if (bevel > 0) {
			for (int i = 0; i < 8; i++) {
				Vector3f[] n = new Vector3f[3];
				for (int k = 0; k < 3; k++) {
					n[k] = new Vector3f().setComponent(k, (i >> k & 1) == 0 ? -1 : 1);
				}
				quad(new Vector3f[] {p[i][0], p[i][1], p[i][2], p[i][2]}, new Vector3f[] {n[0], n[1], n[2], n[2]}, null, null, o);
			}
		}
		return this;
	}

	public Mesh sphere(float x, float y, float z, float r) {
		return ball(x, y, z, r, r, r);
	}

	/** Ellissoide. */
	public Mesh ball(float x, float y, float z, float rx, float ry, float rz) {
		return blob(x, y, z, rx, ry, rz, 0);
	}

	/** Pon pon o ciuffo: una palla irregolare di pelo. */
	public Mesh fluff(float x, float y, float z, float rx, float ry, float rz) {
		material = Material.FUR;
		return blob(x, y, z, rx, ry, rz, 0.1f);
	}

	private Mesh blob(float x, float y, float z, float rx, float ry, float rz, float bumps) {
		float big = Math.max(rx, Math.max(ry, rz));
		int seg = big < 0.4f ? 6 : big < 1 ? 10 : big < 2.4f ? 18 : 24;
		int rings = bumps > 0 ? seg : Math.max(4, seg / 2 + 1);
		seg = bumps > 0 ? seg + 4 : seg;
		Vector3f[][] p = new Vector3f[rings + 1][seg];
		Vector3f[] centers = new Vector3f[rings + 1];
		for (int i = 0; i <= rings; i++) {
			double t = Math.PI * (1 - i / (double) rings);
			centers[i] = v(x, y, z);
			for (int j = 0; j < seg; j++) {
				double a = Math.PI * 2 * j / seg;
				float k = bumps == 0 || i == 0 || i == rings ? 1 : 1 + bumps * (float) (Math.sin(j * 2.7 + i * 1.9 + x) * Math.sin(i * 2.3 + j * 0.6 + z));
				p[i][j] = v(x + rx * k * (float) (Math.sin(t) * Math.cos(a)), y + ry * k * (float) Math.cos(t), z + rz * k * (float) (Math.sin(t) * Math.sin(a)));
			}
		}
		grid(p, true, centers, 0);
		return this;
	}

	/** Tronco di cono verticale: raggio {@code r0} alla quota {@code y}, {@code r1} in cima. */
	public Mesh cone(float x, float y, float z, float r0, float r1, float h) {
		float r = Math.max(r0, r1);
		return cone(x, y, z, r0, r1, h, r > 3 ? 28 : r > 1.6f ? 20 : r > 0.5f ? 12 : 8);
	}

	/** Con al massimo 6 lati resta sfaccettato, come un cristallo. */
	public Mesh cone(float x, float y, float z, float r0, float r1, float h, int sides) {
		Vector3f o = v(x, y + h / 2, z);
		float round = 2 * (float) Math.PI * Math.max(r0, r1);
		float uw = Math.max(1, Math.round(round / 2)) * 2;
		// bordi smussati: senza, ogni cilindro sembra tagliato nel cartone
		float e = sides <= 6 ? 0 : Math.min(0.22f, Math.min(h * 0.2f, Math.max(r0, r1) * 0.2f));
		float e0 = r0 > e * 2 ? e : 0;
		float e1 = r1 > e * 2 ? e : 0;
		for (int i = 0; i < sides; i++) {
			double a0 = Math.PI * 2 * i / sides;
			double a1 = Math.PI * 2 * (i + 1) / sides;
			Vector3f n0 = sides <= 6 ? null : v((float) Math.cos(a0) * h, r0 - r1, (float) Math.sin(a0) * h).normalize();
			Vector3f n1 = sides <= 6 ? null : v((float) Math.cos(a1) * h, r0 - r1, (float) Math.sin(a1) * h).normalize();
			Vector3f b0 = at(x, y + e0, z, r0, a0);
			Vector3f b1 = at(x, y + e0, z, r0, a1);
			Vector3f t0 = at(x, y + h - e1, z, r1, a0);
			Vector3f t1 = at(x, y + h - e1, z, r1, a1);
			float u0 = uw * i / sides;
			float u1 = uw * (i + 1) / sides;
			quad(new Vector3f[] {b0, b1, t1, t0}, n0 == null ? null : new Vector3f[] {n0, n1, n1, n0},
					new float[] {u0, 0, u1, 0, u1, h, u0, h}, new float[] {0, 0, 1, 1}, o);
			cap(x, y, z, r0, e0, a0, a1, b0, b1, n0, n1, -1, o);
			cap(x, y + h, z, r1, e1, a0, a1, t0, t1, n0, n1, 1, o);
		}
		return this;
	}

	private void cap(float x, float y, float z, float r, float e, double a0, double a1, Vector3f p0, Vector3f p1, Vector3f n0, Vector3f n1, int dir, Vector3f o) {
		if (r <= 0) {
			return;
		}
		Vector3f up = v(0, dir, 0);
		Vector3f c0 = p0;
		Vector3f c1 = p1;
		float[] t = dir < 0 ? new float[4] : new float[] {1, 1, 1, 1};
		if (e > 0) {
			c0 = at(x, y, z, r - e, a0);
			c1 = at(x, y, z, r - e, a1);
			quad(new Vector3f[] {p0, p1, c1, c0}, new Vector3f[] {n0, n1, up, up}, null, t, o);
		}
		Vector3f mid = v(x, y, z);
		quad(new Vector3f[] {c0, c1, mid, mid}, null, null, t, o);
	}

	private static Vector3f at(float x, float y, float z, float r, double a) {
		return v(x + r * (float) Math.cos(a), y, z + r * (float) Math.sin(a));
	}

	/** Anello orizzontale. */
	public Mesh torus(float x, float y, float z, float radius, float thickness) {
		return push().at(x, y, z).hoop(0, 2, radius, thickness, thickness, 0).pop();
	}

	/**
	 * Fascia orizzontale alla quota {@code y}; con {@code n} 2 è un cerchio, con 4 o 5 un quadrato arrotondato che
	 * segue la testa. {@code tr} e {@code ty} sono le semi-larghezze della sezione, {@code bumps} la rende di pelo.
	 */
	public Mesh hoop(float y, float n, float radius, float tr, float ty, float bumps) {
		int seg = radius > 2.5f ? 48 : 24;
		int tube = tr > 0.5f ? 14 : tr > 0.2f ? 10 : 6;
		Vector3f[][] p = new Vector3f[seg + 1][tube];
		Vector3f[] centers = new Vector3f[seg + 1];
		for (int i = 0; i <= seg; i++) {
			double a = Math.PI * 2 * i / seg;
			float q = squircle(a, n);
			centers[i] = at(0, y, 0, radius * q, a);
			for (int j = 0; j < tube; j++) {
				double b = Math.PI * 2 * j / tube;
				float k = 1 + bumps * (float) (Math.sin(i % seg * 2.1 + j * 1.7) * Math.sin(i % seg * 0.9 + j * 2.9));
				p[i][j] = at(0, y + ty * k * (float) Math.sin(b), 0, radius * q + tr * k * (float) Math.cos(b), a);
			}
		}
		grid(p, true, centers, 0);
		return this;
	}

	/**
	 * Guscio attorno alla testa con un'apertura ovale sul davanti: {@code open} è la sua semi-larghezza in gradi,
	 * {@code low} e {@code high} le quote tra cui si apre. Il bordo è rifinito con un tubo di raggio {@code rim}.
	 */
	public Mesh shell(float n, float y0, float y1, float radius, float open, float low, float high, float rim) {
		int rows = 22;
		int cols = 40;
		float mid = (y0 + y1) / 2;
		float half = (y1 - y0) / 2;
		Vector3f[][] p = new Vector3f[rows][cols];
		Vector3f[] centers = new Vector3f[rows];
		List<Vector3f> right = new ArrayList<>();
		for (int i = 0; i < rows; i++) {
			double t = Math.PI * (0.16 + 0.84 * i / (rows - 1));
			float y = mid - half * (float) Math.cos(t);
			// più pieno di una sfera: segue la forma a cubo della testa
			float ring = radius * (float) Math.pow(Math.max(0, Math.sin(t)), 0.55);
			float h = (y - (low + high) / 2) / ((high - low) / 2);
			float gap = Math.abs(h) >= 1 ? 0 : open * (float) Math.sqrt(1 - h * h);
			centers[i] = v(0, mid + (y - mid) * 0.5f, 0);
			for (int j = 0; j < cols; j++) {
				double a = Math.toRadians(90 + gap + (360 - 2 * gap) * j / (cols - 1));
				p[i][j] = at(0, y, 0, ring * squircle(a, n), a);
			}
			if (gap > 0) {
				right.add(p[i][cols - 1]);
			}
		}
		grid(p, false, centers, 0);
		if (rim > 0 && right.size() > 2) {
			float[] loop = new float[(right.size() * 2 + 1) * 4];
			for (int i = 0; i <= right.size() * 2; i++) {
				int k = i % (right.size() * 2);
				boolean back = k >= right.size();
				Vector3f q = right.get(back ? right.size() * 2 - 1 - k : k);
				loop[i * 4] = back ? -q.x : q.x;
				loop[i * 4 + 1] = q.y;
				loop[i * 4 + 2] = q.z;
				loop[i * 4 + 3] = rim;
			}
			tube(loop);
		}
		return this;
	}

	private static float squircle(double a, float n) {
		return (float) Math.pow(Math.pow(Math.abs(Math.cos(a)), n) + Math.pow(Math.abs(Math.sin(a)), n), -1 / n);
	}

	/**
	 * Superficie tornita attorno all'asse verticale: {@code profile} è una serie di quota, raggio, spostamento x,
	 * spostamento z. {@code n} come in {@link #hoop}; salendo la sezione diventa tonda. Prima del profilo si possono
	 * mettere due numeri: quante pieghe verticali e quanto profonde, come gli spicchi di una zucca.
	 */
	public Mesh lathe(float n, float... values) {
		boolean folded = values.length % 4 == 2;
		float[] profile = folded ? Arrays.copyOfRange(values, 2, values.length) : values;
		int folds = folded ? Math.round(values[0]) : 0;
		float depth = folded ? values[1] : 0;
		int keys = profile.length / 4;
		int sub = 3;
		int rows = (keys - 1) * sub + 1;
		int seg = folds > 0 ? Math.max(32, folds * 4) : 32;
		Vector3f[][] p = new Vector3f[rows][seg];
		Vector3f[] centers = new Vector3f[rows];
		for (int i = 0; i < rows; i++) {
			float t = i / (float) sub;
			float[] k = new float[4];
			for (int c = 0; c < 4; c++) {
				k[c] = spline(profile, 4, c, t);
			}
			float shape = n + (2 - n) * (float) Math.pow(i / (float) (rows - 1), 1.5);
			centers[i] = v(k[2], k[0], k[3]);
			for (int j = 0; j < seg; j++) {
				double a = Math.PI * 2 * j / seg;
				float r = Math.max(0, k[1]) * squircle(a, shape) * (1 - depth * (folds == 0 ? 0 : 0.5f + 0.5f * (float) Math.cos(a * folds)));
				p[i][j] = at(k[2], k[0], k[3], r, a);
			}
		}
		// il centro sta un po' verso il mezzo del solido, così anche la cima piatta guarda in fuori
		Vector3f mid = new Vector3f(centers[0]).add(centers[rows - 1]).mul(0.5f);
		for (int i = 0; i < rows; i++) {
			centers[i] = new Vector3f(centers[i]).lerp(mid, 0.35f);
		}
		grid(p, true, centers, 0);
		return this;
	}

	private static float spline(float[] a, int stride, int c, float t) {
		int n = a.length / stride;
		int i = Math.min((int) t, n - 2);
		float f = t - i;
		float p0 = a[Math.max(0, i - 1) * stride + c];
		float p1 = a[i * stride + c];
		float p2 = a[(i + 1) * stride + c];
		float p3 = a[Math.min(n - 1, i + 2) * stride + c];
		return 0.5f * (2 * p1 + (p2 - p0) * f + (2 * p0 - 5 * p1 + 4 * p2 - p3) * f * f + (3 * p1 - p0 - 3 * p2 + p3) * f * f * f);
	}

	/**
	 * Tubo curvo che passa per i punti dati (x, y, z, raggio), con le estremità tonde. Un numero in più all'inizio
	 * schiaccia la sezione, per nastri e fasce.
	 */
	public Mesh tube(float... values) {
		float flatness = values.length % 4 == 1 ? values[0] : 1;
		float[] points = values.length % 4 == 1 ? Arrays.copyOfRange(values, 1, values.length) : values;
		int keys = points.length / 4;
		int sub = keys > 4 ? 4 : 5;
		int rows = (keys - 1) * sub + 1;
		List<Vector3f> c = new ArrayList<>();
		List<Float> r = new ArrayList<>();
		float big = 0;
		for (int i = 0; i < rows; i++) {
			float t = i / (float) sub;
			c.add(v(spline(points, 4, 0, t), spline(points, 4, 1, t), spline(points, 4, 2, t)));
			r.add(Math.max(0, spline(points, 4, 3, t)));
			big = Math.max(big, r.get(i));
		}
		Vector3f first = new Vector3f(c.get(0)).sub(c.get(1)).normalize();
		Vector3f last = new Vector3f(c.get(rows - 1)).sub(c.get(rows - 2)).normalize();
		float r0 = r.get(0);
		float r1 = r.get(rows - 1);
		Vector3f c0 = c.get(0);
		Vector3f c1 = c.get(rows - 1);
		for (double a = 30; a <= 90; a += 30) {
			float s = (float) Math.sin(Math.toRadians(a));
			float k = a == 90 ? 0 : (float) Math.cos(Math.toRadians(a));
			// una base larga resta piatta: è l'imboccatura di un cappello
			c.add(0, new Vector3f(first).mul(r0 > 2 ? 0 : r0 * s).add(c0));
			r.add(0, r0 * k);
			c.add(new Vector3f(last).mul(r1 * s).add(c1));
			r.add(r1 * k);
		}
		int seg = big < 0.35f ? 6 : big < 1 ? 10 : 16;
		int n = c.size();
		Vector3f[][] p = new Vector3f[n][seg];
		Vector3f side = null;
		Vector3f before = null;
		for (int i = 0; i < n; i++) {
			Vector3f dir = new Vector3f(c.get(Math.min(n - 1, i + 1))).sub(c.get(Math.max(0, i - 1)));
			dir = dir.lengthSquared() < 1e-9f ? new Vector3f(before == null ? v(0, 1, 0) : before) : dir.normalize();
			if (side == null) {
				side = Math.abs(dir.z) > 0.9f ? v(1, 0, 0) : v(0, 0, 1);
			} else {
				new Quaternionf().rotationTo(before, dir).transform(side);
			}
			side.sub(new Vector3f(dir).mul(side.dot(dir))).normalize();
			Vector3f other = new Vector3f(dir).cross(side);
			before = dir;
			for (int j = 0; j < seg; j++) {
				double a = Math.PI * 2 * j / seg;
				p[i][j] = new Vector3f(side).mul((float) Math.cos(a) * r.get(i) * flatness).add(new Vector3f(other).mul((float) Math.sin(a) * r.get(i))).add(c.get(i));
			}
		}
		grid(p, true, c.toArray(Vector3f[]::new), 0);
		return this;
	}

	/**
	 * Sagoma nel piano XY spessa {@code depth}, centrata in z = 0, con i bordi smussati. I punti (x, y alternati)
	 * devono essere tutti visibili dal loro baricentro.
	 */
	public Mesh plate(float depth, float... xy) {
		int n = xy.length / 2;
		float cx = 0;
		float cy = 0;
		for (int i = 0; i < n; i++) {
			cx += xy[i * 2] / n;
			cy += xy[i * 2 + 1] / n;
		}
		float d = depth / 2;
		float b = Math.min(0.3f, depth * 0.4f);
		Vector3f o = v(cx, cy, 0);
		Vector3f[] outer = new Vector3f[n];
		Vector3f[] inner = new Vector3f[n];
		Vector3f[] normal = new Vector3f[n];
		for (int i = 0; i < n; i++) {
			outer[i] = v(xy[i * 2], xy[i * 2 + 1], 0);
			Vector3f in = new Vector3f(o).sub(outer[i]);
			float len = in.length();
			inner[i] = new Vector3f(in).mul(Math.min(0.5f, b * 1.4f / Math.max(0.01f, len))).add(outer[i]);
			normal[i] = len < 0.01f ? v(0, 1, 0) : in.mul(-1 / len);
		}
		for (int i = 0; i < n; i++) {
			int k = (i + 1) % n;
			for (int s = -1; s <= 1; s += 2) {
				Vector3f up = v(0, 0, s);
				Vector3f i0 = new Vector3f(inner[i]).setComponent(2, s * d);
				Vector3f i1 = new Vector3f(inner[k]).setComponent(2, s * d);
				Vector3f o0 = new Vector3f(outer[i]).setComponent(2, s * (d - b));
				Vector3f o1 = new Vector3f(outer[k]).setComponent(2, s * (d - b));
				Vector3f mid = v(cx, cy, s * d);
				quad(new Vector3f[] {i0, i1, mid, mid}, new Vector3f[] {up, up, up, up}, null, new float[] {0.8f, 0.8f, 0, 0}, o);
				quad(new Vector3f[] {o0, o1, i1, i0}, new Vector3f[] {normal[i], normal[k], up, up}, null, new float[] {1, 1, 0.8f, 0.8f}, o);
			}
			flat(new Vector3f(outer[i]).setComponent(2, b - d), new Vector3f(outer[k]).setComponent(2, b - d),
					new Vector3f(outer[k]).setComponent(2, d - b), new Vector3f(outer[i]).setComponent(2, d - b), o);
		}
		return this;
	}

	/** Stella nel piano XY. */
	public Mesh star(float x, float y, float z, int points, float outer, float inner, float depth) {
		float[] xy = new float[points * 4];
		for (int i = 0; i < points * 2; i++) {
			double a = Math.PI * i / points;
			float r = i % 2 == 0 ? outer : inner;
			xy[i * 2] = r * (float) Math.sin(a);
			xy[i * 2 + 1] = r * (float) Math.cos(a);
		}
		return push().at(x, y, z).plate(depth, xy).pop();
	}

	/** Cuore nel piano XY, largo circa 2 {@code s}. */
	public Mesh heart(float x, float y, float z, float s, float depth) {
		float[] xy = new float[48];
		for (int i = 0; i < 24; i++) {
			double t = Math.PI * 2 * i / 24;
			xy[i * 2] = s * (float) Math.pow(Math.sin(t), 3);
			xy[i * 2 + 1] = s / 16f * (float) (13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t));
		}
		return push().at(x, y, z).plate(depth, xy).pop();
	}

	/** Bastoncino tra due punti, con raggio che varia. */
	public Mesh rod(float x0, float y0, float z0, float x1, float y1, float z1, float r0, float r1) {
		Vector3f dir = v(x1 - x0, y1 - y0, z1 - z0);
		float len = dir.length();
		push();
		at(x0, y0, z0);
		m.rotate(new Quaternionf().rotationTo(v(0, 1, 0), dir.normalize()));
		cone(0, 0, 0, r0, r1, len, Math.max(r0, r1) > 1 ? 14 : 8);
		return pop();
	}

	/** Piuma appesa all'origine, che scende lungo -y e si incurva verso dietro; larga 2 {@code w}. */
	public Mesh feather(float len, float w, float curve) {
		int rows = 8;
		int cols = 5;
		for (int face = 0; face < 2; face++) {
			Vector3f[][] p = new Vector3f[rows][cols];
			Vector3f[] centers = new Vector3f[rows];
			for (int i = 0; i < rows; i++) {
				float t = i / (float) (rows - 1);
				float tip = Math.max(0, (t - 0.5f) / 0.5f);
				float half = w * Math.min(1, 0.3f + t * 3) * (float) Math.sqrt(Math.max(0, 1 - tip * tip));
				float bend = curve * t * t;
				for (int j = 0; j < cols; j++) {
					float u = j / (cols - 1f) * 2 - 1;
					// dietro è appena più piatta: al centro la piuma ha spessore, ai bordi si chiude
					p[i][j] = v(u * half, -len * t, (face == 0 ? 0.28f * w * (1 - u * u) : 0) - bend);
				}
				centers[i] = v(0, -len * t, (face == 0 ? -8 : 8) - bend);
			}
			grid(p, false, centers, 8);
		}
		return this;
	}

	/** Telo verticale da y0 a y1 (verso il basso) con pieghe morbide, largo {@code w0} in alto e {@code w1} in basso. */
	public Mesh sheet(float y0, float y1, float w0, float w1, float folds, float depth0, float depth1) {
		int rows = 3;
		int cols = 25;
		for (int face = 0; face < 2; face++) {
			Vector3f[][] p = new Vector3f[rows][cols];
			Vector3f[] centers = new Vector3f[rows];
			for (int i = 0; i < rows; i++) {
				float t = i / (rows - 1f);
				float y = y0 + (y1 - y0) * t;
				for (int j = 0; j < cols; j++) {
					float u = j / (cols - 1f) * 2 - 1;
					float z = (depth0 + (depth1 - depth0) * t) * (float) Math.cos(u * Math.PI * folds) + 0.9f * u * u;
					p[i][j] = v(u * (w0 + (w1 - w0) * t) / 2, y, z + (face == 0 ? -0.12f : 0.12f));
				}
				centers[i] = v(0, y, face == 0 ? 60 : -60);
			}
			grid(p, false, centers, 12);
		}
		return this;
	}

	/** Esegue {@code body} due volte, la seconda specchiata rispetto a x = 0. */
	public Mesh mirrored(Runnable body) {
		body.run();
		push().scale(-1, 1, 1);
		body.run();
		return pop();
	}
}
