package dev.buzclient.gui;

import dev.buzclient.BuzClient;
import dev.buzclient.render.Colors;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Sfondo dei menu, come il launcher: nero e grigi con un po' di luce al centro e particelle chiare che salgono piano
 * e si muovono appena con il mouse. Tutto è calcolato dal tempo, nessuno stato da aggiornare.
 */
public final class TitleTheme {
	private static final Identifier GLOW = BuzClient.id("textures/title/glow.png");
	private static float parallaxX;
	private static float parallaxY;
	private static long lastFrame;

	private TitleTheme() {
	}

	public static void drawBackground(GuiGraphicsExtractor g, int w, int h, int mx, int my) {
		boolean moving = Theme.animations();
		long now = System.currentTimeMillis();
		if (moving) {
			float k = 1 - (float) Math.exp(-Math.min(100, now - lastFrame) / 250f);
			parallaxX += (Math.clamp(mx / (float) w, 0f, 1f) - 0.5f - parallaxX) * k;
			parallaxY += (Math.clamp(my / (float) h, 0f, 1f) - 0.5f - parallaxY) * k;
		}
		lastFrame = now;
		double time = moving ? now % 86_400_000L / 1000.0 : 12;

		// fondo: dal grigio scuro in alto al quasi nero in basso, con una luce morbida al centro
		g.fillGradient(0, 0, w, h, 0xFF1B1B1E, 0xFF0B0B0C);
		drawGlow(g, w * 0.5f - parallaxX * w * 0.02f, h * 0.42f - parallaxY * h * 0.02f, w * 1.3f, h * 1.1f, 0x2CFFFFFF);
		drawGlow(g, w * 0.18f, h * 0.9f, w * 0.7f, h * 0.6f, 0x14FFFFFF);

		// particelle: le più vicine sono più grandi, più chiare, più veloci e si spostano di più con il mouse
		for (int i = 0; i < 90; i++) {
			float depth = rnd(i, 1);
			float size = 1.5f + 4.5f * depth * depth;
			float x = wrap(rnd(i, 3) * w + Math.sin(time * 0.2 + i * 1.7) * 18 - parallaxX * w * 0.04f * depth, w + 20) - 10;
			float y = h + 10 - wrap(rnd(i, 2) * h + time * (4 + 12 * depth), h + 20);
			float twinkle = 0.55f + 0.45f * (float) Math.sin(time * (0.6 + rnd(i, 4)) + i);
			int grey = 0xB0 + Math.round(0x4F * rnd(i, 5));
			int rgb = grey << 16 | grey << 8 | grey;
			drawGlow(g, x, y - parallaxY * h * 0.03f * depth, size * 2.6f, size * 2.6f, Colors.withAlpha(rgb, Math.round((40 + 150 * depth) * twinkle)));
		}
		// più scuro ai bordi e in basso, dove ci sono i testi
		g.fillGradient(0, h - 60, w, h, 0x00000000, 0x80000000);
	}

	/** Numero pseudo-casuale fisso in [0, 1) per la particella {@code i}. */
	private static float rnd(int i, int salt) {
		int n = i * 374761393 + salt * 668265263;
		n = (n ^ (n >>> 13)) * 1274126177;
		return ((n ^ (n >>> 16)) & 0xFFFFFF) / (float) 0x1000000;
	}

	private static float wrap(double v, float size) {
		return (float) (v - Math.floor(v / size) * size);
	}

	/** Alone morbido centrato in (cx, cy). */
	public static void drawGlow(GuiGraphicsExtractor g, float cx, float cy, float w, float h, int color) {
		if (Colors.alpha(color) == 0 || w <= 0 || h <= 0) {
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().scale(w / 100, h / 100);
		g.blit(RenderPipelines.GUI_TEXTURED, GLOW, -50, -50, 0f, 0f, 100, 100, 100, 100, 100, 100, color);
		g.pose().popMatrix();
	}
}
