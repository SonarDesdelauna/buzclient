package dev.buzclient.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * Primitive 2D per la GUI di BuzClient.
 * <p>
 * Le forme arrotondate vengono disegnate in pixel <b>fisici</b> con angoli antialias presi da {@link ShapeAtlas},
 * quindi restano lisce con ogni GUI scale. Le coordinate in ingresso sono sempre in pixel GUI.
 */
public final class Render2D {
	private Render2D() {
	}

	private static int guiScale() {
		return Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
	}

	/** Passa a coordinate in pixel fisici assoluti; va chiuso con {@code popMatrix}. */
	private static void pushPhysical(GuiGraphicsExtractor g) {
		g.pose().pushMatrix();
		g.pose().identity();
		g.pose().scale(1f / guiScale(), 1f / guiScale());
	}

	/** Pezzo della texture delle forme, disegnato 1:1 (o stirato, per il pixel bianco). */
	private static void quad(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int u, int v, int regionW, int regionH, int color) {
		if (x1 > x0 && y1 > y0) {
			g.blit(RenderPipelines.GUI_TEXTURED, ShapeAtlas.ID, x0, y0, u, v, x1 - x0, y1 - y0, regionW, regionH,
					ShapeAtlas.SIZE, ShapeAtlas.SIZE, color);
		}
	}

	private static void solid(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		quad(g, x0, y0, x1, y1, 1, 1, 1, 1, color);
	}

	private static void corners(GuiGraphicsExtractor g, ShapeAtlas.Region c, int rad, int x0, int y0, int x1, int y1, int color) {
		quad(g, x0, y0, x0 + rad, y0 + rad, c.u(), c.v(), rad, rad, color);
		quad(g, x1 - rad, y0, x1, y0 + rad, c.u() + rad, c.v(), rad, rad, color);
		quad(g, x0, y1 - rad, x0 + rad, y1, c.u(), c.v() + rad, rad, rad, color);
		quad(g, x1 - rad, y1 - rad, x1, y1, c.u() + rad, c.v() + rad, rad, rad, color);
	}

	/** Rettangolo pieno con angoli arrotondati e lisci di raggio {@code r} (pixel GUI, anche frazionario). */
	public static void roundRect(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int color) {
		if (w <= 0 || h <= 0 || Colors.alpha(color) == 0) {
			return;
		}
		float gs = guiScale();
		float sx = g.pose().m00() * gs;
		float sy = g.pose().m11() * gs;
		float ox = g.pose().m20() * gs;
		float oy = g.pose().m21() * gs;
		int x0 = Math.round(ox + x * sx), y0 = Math.round(oy + y * sy);
		int x1 = Math.round(ox + (x + w) * sx), y1 = Math.round(oy + (y + h) * sy);
		int rad = Math.min(Math.round(r * sx), Math.min((x1 - x0) / 2, (y1 - y0) / 2));
		ShapeAtlas.Region c = ShapeAtlas.get(rad, 0);
		pushPhysical(g);
		if (rad <= 0) {
			g.fill(x0, y0, x1, y1, color);
		} else if (c != null) {
			solid(g, x0 + rad, y0, x1 - rad, y0 + rad, color);
			solid(g, x0, y0 + rad, x1, y1 - rad, color);
			solid(g, x0 + rad, y1 - rad, x1 - rad, y1, color);
			corners(g, c, rad, x0, y0, x1, y1, color);
		} else {
			g.fill(x0, y0 + rad, x1, y1 - rad, color);
			// le righe consecutive con lo stesso rientro diventano un solo rettangolo
			for (int i = 0; i < rad; ) {
				int inset = cornerInset(rad, i);
				int end = i + 1;
				while (end < rad && cornerInset(rad, end) == inset) {
					end++;
				}
				g.fill(x0 + inset, y0 + i, x1 - inset, y0 + end, color);
				g.fill(x0 + inset, y1 - end, x1 - inset, y1 - i, color);
				i = end;
			}
		}
		g.pose().popMatrix();
	}

	/** Bordo arrotondato e liscio di spessore {@code t} pixel GUI. */
	public static void roundOutline(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, float t, int color) {
		if (w <= 0 || h <= 0 || Colors.alpha(color) == 0) {
			return;
		}
		float gs = guiScale();
		float sx = g.pose().m00() * gs;
		float sy = g.pose().m11() * gs;
		float ox = g.pose().m20() * gs;
		float oy = g.pose().m21() * gs;
		int x0 = Math.round(ox + x * sx), y0 = Math.round(oy + y * sy);
		int x1 = Math.round(ox + (x + w) * sx), y1 = Math.round(oy + (y + h) * sy);
		int rad = Math.min(Math.round(r * sx), Math.min((x1 - x0) / 2, (y1 - y0) / 2));
		int th = Math.max(1, Math.round(t * sx));
		ShapeAtlas.Region c = rad > th ? ShapeAtlas.get(rad, th) : null;
		pushPhysical(g);
		if (c != null) {
			solid(g, x0 + rad, y0, x1 - rad, y0 + th, color);
			solid(g, x0 + rad, y1 - th, x1 - rad, y1, color);
			solid(g, x0, y0 + rad, x0 + th, y1 - rad, color);
			solid(g, x1 - th, y0 + rad, x1, y1 - rad, color);
			corners(g, c, rad, x0, y0, x1, y1, color);
		} else {
			// angoli vivi (o raggio non maggiore dello spessore)
			g.fill(x0, y0, x1, y0 + th, color);
			g.fill(x0, y1 - th, x1, y1, color);
			g.fill(x0, y0 + th, x0 + th, y1 - th, color);
			g.fill(x1 - th, y0 + th, x1, y1 - th, color);
		}
		g.pose().popMatrix();
	}

	/** Quanti pixel rientra la riga {@code i} (0 = la più esterna) di un angolo di raggio {@code rad}. */
	static int cornerInset(int rad, int i) {
		double dy = rad - i - 0.5;
		return (int) Math.round(rad - Math.sqrt(Math.max(0, rad * (double) rad - dy * dy)));
	}

	/** Cerchio pieno (usato per i cursori degli slider e del color picker). */
	public static void circle(GuiGraphicsExtractor g, float cx, float cy, float radius, int color) {
		roundRect(g, cx - radius, cy - radius, radius * 2, radius * 2, radius, color);
	}

	/** Ombra morbida approssimata con alcuni rettangoli arrotondati sovrapposti a bassa opacità. */
	public static void shadow(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int layers, int alpha) {
		for (int i = layers; i >= 1; i--) {
			int a = alpha / (i + 1);
			roundRect(g, x - i, y - i + 1, w + i * 2, h + i * 2, r + i, Colors.withAlpha(0, a));
		}
	}

	/**
	 * Scala del testo: invariata. I layout dell'HUD sono pensati per le scale frazionarie; nelle schermate
	 * di BuzClient il testo usa Inter (TTF), che resta leggibile anche ridimensionato.
	 */
	public static float snapScale(float scale) {
		return scale;
	}

	/**
	 * Lo stesso font Inter, ma rasterizzato per la scala con cui verrà davvero disegnato (scala del testo per quella
	 * già nella matrice: animazioni, scala dell'HUD). Così ogni lettera cade sui pixel dello schermo e non si sgrana.
	 * Il font di Minecraft resta com'è.
	 */
	public static Font crisp(GuiGraphicsExtractor g, Font font, float scale) {
		if (!dev.buzclient.gui.Theme.isInter(font)) {
			return font;
		}
		var m = g.pose();
		float pose = (float) Math.sqrt(m.m00() * m.m00() + m.m01() * m.m01());
		return dev.buzclient.gui.Theme.font(pose * scale);
	}

	/** Testo scalato con origine in (x, y), sempre allineato ai pixel. */
	public static void text(GuiGraphicsExtractor g, Font font, String text, float x, float y, float scale, int color, boolean shadow) {
		scale = snapScale(scale);
		font = crisp(g, font, scale);
		g.pose().pushMatrix();
		g.pose().translate(snap(x), snap(y));
		g.pose().scale(scale, scale);
		g.text(font, text, 0, 0, color, shadow);
		g.pose().popMatrix();
	}

	/** Testo in MAIUSCOLO con spaziatura fra le lettere, per titoli e schede. */
	public static void spacedText(GuiGraphicsExtractor g, Font font, String text, float x, float y, float scale, float spacing, int color) {
		scale = snapScale(scale);
		font = crisp(g, font, scale);
		g.pose().pushMatrix();
		g.pose().translate(snap(x), snap(y));
		g.pose().scale(scale, scale);
		if (spacing == 0) {
			g.text(font, text, 0, 0, color, false);
			g.pose().popMatrix();
			return;
		}
		float cx = 0;
		for (int i = 0; i < text.length(); ) {
			int cp = text.codePointAt(i);
			String ch = new String(Character.toChars(cp));
			g.pose().pushMatrix();
			g.pose().translate(snap(cx * scale) / scale, 0);
			g.text(font, ch, 0, 0, color, false);
			g.pose().popMatrix();
			cx += width(font, ch) + spacing;
			i += Character.charCount(cp);
		}
		g.pose().popMatrix();
	}

	public static float spacedWidth(Font font, String text, float scale, float spacing) {
		if (spacing == 0) {
			return width(font, text) * snapScale(scale);
		}
		float w = 0;
		int count = 0;
		for (int i = 0; i < text.length(); ) {
			int cp = text.codePointAt(i);
			w += width(font, new String(Character.toChars(cp)));
			count++;
			i += Character.charCount(cp);
		}
		return (w + Math.max(0, count - 1) * spacing) * snapScale(scale);
	}

	/** Larghezza esatta (non arrotondata al pixel GUI). */
	private static float width(Font font, String text) {
		return font.getSplitter().stringWidth(text);
	}

	/** Allinea una coordinata GUI al pixel fisico più vicino. */
	public static float snap(float v) {
		int s = guiScale();
		return Math.round(v * s) / (float) s;
	}

	/**
	 * Testo centrato esattamente su (cx, cy): in orizzontale sulla larghezza reale, in verticale sull'altezza
	 * delle maiuscole. Da usare per tutte le etichette dei pulsanti.
	 */
	public static void label(GuiGraphicsExtractor g, Font font, String text, float cx, float cy, float scale, float spacing, int color) {
		// centro delle maiuscole sotto l'origine: 3,5 px nel font di Minecraft, 4 in Inter (spostato di mezzo pixel)
		float capCenter = font == Minecraft.getInstance().font ? 3.5f : 4f;
		spacedText(g, font, text, cx - spacedWidth(font, text, scale, spacing) / 2f, cy - capCenter * scale, scale, spacing, color);
	}

	private record EllipsisKey(Font font, String text, int maxWidth, int guiScale) {
	}

	/** Risultati recenti di {@link #ellipsize}: misurare il testo a ogni frame sarebbe la parte più costosa. */
	private static final java.util.Map<EllipsisKey, String> ELLIPSIS = new java.util.LinkedHashMap<>(256, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(java.util.Map.Entry<EllipsisKey, String> eldest) {
			return size() > 512;
		}
	};

	/** Testo troncato con "…" se più largo di {@code maxWidth}. Solo dal thread di rendering. */
	public static String ellipsize(Font font, String text, int maxWidth) {
		EllipsisKey key = new EllipsisKey(font, text, maxWidth, guiScale());
		String cached = ELLIPSIS.get(key);
		if (cached == null) {
			cached = computeEllipsis(font, text, maxWidth);
			ELLIPSIS.put(key, cached);
		}
		return cached;
	}

	private static String computeEllipsis(Font font, String text, int maxWidth) {
		if (font.width(text) <= maxWidth) {
			return text;
		}
		String dots = "…";
		int end = text.length();
		while (end > 0 && font.width(text.substring(0, end)) + font.width(dots) > maxWidth) {
			end--;
		}
		return text.substring(0, end) + dots;
	}

	public static boolean inside(double mx, double my, float x, float y, float w, float h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}
}
