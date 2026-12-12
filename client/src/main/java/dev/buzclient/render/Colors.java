package dev.buzclient.render;

/** Utilità sui colori ARGB (int {@code 0xAARRGGBB}). Nessuna dipendenza da Minecraft: testabile. */
public final class Colors {
	private Colors() {
	}

	public static int alpha(int argb) {
		return argb >>> 24;
	}

	public static int withAlpha(int argb, int alpha) {
		return (Math.clamp(alpha, 0, 255) << 24) | (argb & 0xFFFFFF);
	}

	/** Moltiplica l'alpha esistente per {@code factor} (0..1), usato per le dissolvenze. */
	public static int fade(int argb, float factor) {
		return withAlpha(argb, Math.round(alpha(argb) * Math.clamp(factor, 0f, 1f)));
	}

	public static int lerp(int a, int b, float t) {
		t = Math.clamp(t, 0f, 1f);
		int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
		int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
		return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16)
				| (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
	}

	/** HSV (h 0..1, s 0..1, v 0..1) → RGB opaco. */
	public static int hsv(float h, float s, float v) {
		h = ((h % 1f) + 1f) % 1f;
		s = Math.clamp(s, 0f, 1f);
		v = Math.clamp(v, 0f, 1f);
		float c = v * s;
		float x = c * (1 - Math.abs((h * 6) % 2 - 1));
		float m = v - c;
		float r, g, b;
		switch ((int) (h * 6) % 6) {
			case 0 -> { r = c; g = x; b = 0; }
			case 1 -> { r = x; g = c; b = 0; }
			case 2 -> { r = 0; g = c; b = x; }
			case 3 -> { r = 0; g = x; b = c; }
			case 4 -> { r = x; g = 0; b = c; }
			default -> { r = c; g = 0; b = x; }
		}
		return 0xFF000000 | (Math.round((r + m) * 255) << 16) | (Math.round((g + m) * 255) << 8) | Math.round((b + m) * 255);
	}

	/** RGB → {h, s, v} con componenti 0..1 (l'alpha viene ignorato). */
	public static float[] toHsv(int argb) {
		float r = ((argb >> 16) & 255) / 255f;
		float g = ((argb >> 8) & 255) / 255f;
		float b = (argb & 255) / 255f;
		float max = Math.max(r, Math.max(g, b));
		float min = Math.min(r, Math.min(g, b));
		float d = max - min;
		float h;
		if (d == 0) {
			h = 0;
		} else if (max == r) {
			h = ((g - b) / d) / 6f;
		} else if (max == g) {
			h = ((b - r) / d + 2) / 6f;
		} else {
			h = ((r - g) / d + 4) / 6f;
		}
		h = ((h % 1f) + 1f) % 1f;
		return new float[] {h, max == 0 ? 0 : d / max, max};
	}

	/** Luminanza relativa WCAG (0..1). */
	public static double luminance(int argb) {
		double[] c = {((argb >> 16) & 255) / 255.0, ((argb >> 8) & 255) / 255.0, (argb & 255) / 255.0};
		for (int i = 0; i < 3; i++) {
			c[i] = c[i] <= 0.03928 ? c[i] / 12.92 : Math.pow((c[i] + 0.055) / 1.055, 2.4);
		}
		return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
	}

	/** Testo bianco o quasi-nero, quello più leggibile sul colore di sfondo dato. */
	public static int readableTextOn(int background) {
		return luminance(background) > 0.45 ? 0xFF14161E : 0xFFFFFFFF;
	}

	/** Rapporto di contrasto WCAG fra due colori (1..21). */
	public static double contrast(int a, int b) {
		double la = luminance(a), lb = luminance(b);
		return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
	}

	/**
	 * Schiarisce (o scurisce, se lo sfondo è chiaro) {@code color} finché il contrasto con {@code background}
	 * non raggiunge {@code ratio}. Usato per l'accento dinamico preso dalla copertina.
	 */
	public static int ensureContrast(int color, int background, double ratio) {
		if (contrast(color, background) >= ratio) {
			return color;
		}
		int target = luminance(background) > 0.45 ? 0xFF000000 : 0xFFFFFFFF;
		int alpha = color & 0xFF000000;
		for (int step = 1; step <= 20; step++) {
			int c = (lerp(color, target, step / 20f) & 0xFFFFFF) | alpha;
			if (contrast(c, background) >= ratio) {
				return c;
			}
		}
		return (target & 0xFFFFFF) | alpha;
	}
}
