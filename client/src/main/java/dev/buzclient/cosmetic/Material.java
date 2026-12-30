package dev.buzclient.cosmetic;

/**
 * Materiale di un modello: una piccola trama in scala di grigi, generata da codice e ripetuta, che moltiplica il
 * colore, più la forza e la larghezza del riflesso.
 */
public enum Material {
	SMOOTH(0.14f, 14),
	GLOSS(0.6f, 40),
	METAL(0.95f, 10),
	CLOTH(0, 1),
	VELVET(0.06f, 4),
	KNIT(0, 1),
	FUR(0, 1),
	WOOD(0.1f, 12),
	LEATHER(0.2f, 12),
	FEATHER(0.08f, 8),
	SCALES(0.4f, 18),
	STRAW(0.05f, 8),
	PAPER(0.2f, 16),
	/** Pixel a tinta piatta: il tono è già nel colore. */
	PIXEL(0, 1);

	/** Lato della trama; un pixel di Minecraft ne copre {@link #DENSITY}. */
	public static final int SIZE = 32;
	public static final int DENSITY = 4;

	public final float shine;
	public final float sharpness;
	/** Sotto questo coseno il riflesso cambia il colore di meno di mezzo livello: si può saltare. */
	public final float shineCut;
	private int[] pixels;

	Material(float shine, float sharpness) {
		this.shine = shine;
		this.sharpness = sharpness;
		this.shineCut = shine <= 0 ? 1 : (float) Math.pow(1 / (510.0 * shine), 1 / (double) sharpness);
	}

	/** Trama ARGB di {@link #SIZE}x{@link #SIZE}. */
	public synchronized int[] pixels() {
		if (pixels == null) {
			int[] out = new int[SIZE * SIZE];
			for (int i = 0; i < out.length; i++) {
				int v = Math.round(255 * Math.clamp(value(i % SIZE, i / SIZE), 0, 1));
				out[i] = 0xFF000000 | v * 0x010101;
			}
			pixels = out;
		}
		return pixels;
	}

	private float value(int x, int y) {
		return switch (this) {
			case SMOOTH -> 0.95f + 0.05f * noise(x, y, 4, 4);
			case GLOSS, PIXEL -> 1;
			case METAL -> 0.95f + 0.05f * noise(x, y, 8, 8);
			case CLOTH -> ((x + y) % 4 < 2 ? 1 : 0.9f) - 0.07f * noise(x, y, 8, 8);
			case VELVET -> 0.88f + 0.12f * (0.5f * noise(x, y, 8, 8) + 0.5f * noise(x, y, 2, 2));
			case KNIT -> {
				int cx = x % 8;
				float d = Math.abs(cx - 3.5f);
				int row = Math.floorMod(Math.round(y - d * 0.9f), 4);
				float v = row == 0 ? 0.7f : row == 2 ? 1 : 0.9f;
				yield cx == 0 || cx == 7 ? v * 0.8f : v;
			}
			case FUR -> {
				float n = 0.6f * noise(x + y / 4, y, 2, 8) + 0.4f * noise(x, y, 4, 8);
				yield 0.76f + 0.24f * n * (2 - n);
			}
			case WOOD -> {
				float n = noise(x, y, 4, 16);
				float g = (float) Math.sin((x / 32f * 5 + n * 0.9f) * Math.PI * 2);
				yield 0.86f + 0.1f * g - 0.08f * noise(x, y, 1, 16);
			}
			case LEATHER -> {
				float n = noise(x, y, 4, 4);
				yield 0.9f + 0.1f * noise(x, y, 8, 8) - (Math.abs(n - 0.5f) < 0.07f ? 0.12f : 0);
			}
			case FEATHER -> {
				float d = Math.abs(x - 15.5f);
				if (d < 1) {
					yield 0.8f;
				}
				yield (Math.floorMod(y - (int) (d * 0.8f), 4) == 0 ? 0.84f : 1) - 0.05f * noise(x, y, 4, 8);
			}
			case SCALES -> {
				int row = y / 8;
				float cx = Math.floorMod(x + (row % 2) * 4, 8) - 3.5f;
				float cy = y % 8;
				float d = (float) Math.sqrt(cx * cx + cy * cy * 0.45f);
				yield d > 4.4f ? 0.64f : 1 - 0.06f * d;
			}
			case STRAW -> {
				boolean across = (x / 4 + y / 4) % 2 == 0;
				int k = across ? y % 4 : x % 4;
				yield k == 0 ? 0.74f : k == 3 ? 0.88f : 1;
			}
			case PAPER -> {
				int cx = Math.floorMod(x + (y / 8 % 2) * 4, 8);
				int cy = y % 8;
				yield Math.abs(cx - 3) + Math.abs(cy - 3) <= 1 ? 1 : 0.84f;
			}
		};
	}

	/** Rumore morbido da 0 a 1 che si ripete senza giunture; {@code sx} e {@code sy} sono la dimensione delle macchie. */
	private static float noise(int x, int y, int sx, int sy) {
		x = Math.floorMod(x, SIZE);
		float fx = x / (float) sx;
		float fy = y / (float) sy;
		int x0 = (int) fx;
		int y0 = (int) fy;
		float tx = fx - x0;
		float ty = fy - y0;
		tx = tx * tx * (3 - 2 * tx);
		ty = ty * ty * (3 - 2 * ty);
		int nx = SIZE / sx;
		int ny = SIZE / sy;
		float a = hash(x0 % nx, y0 % ny, sx) * (1 - tx) + hash((x0 + 1) % nx, y0 % ny, sx) * tx;
		float b = hash(x0 % nx, (y0 + 1) % ny, sx) * (1 - tx) + hash((x0 + 1) % nx, (y0 + 1) % ny, sx) * tx;
		return a * (1 - ty) + b * ty;
	}

	private static float hash(int x, int y, int seed) {
		int h = x * 374761393 + y * 668265263 + seed * 1442695041;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
	}
}
