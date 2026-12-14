package dev.buzclient.legacy.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;

/** Lo stile BuzClient delle versioni nuove, rifatto con quello che offre la 1.8.9: grigi scuri, angoli smussati, particelle. */
public final class Style {
	public static final int TEXT = 0xFFF2F2F2;
	public static final int MUTED = 0xFFA6A6A6;
	public static final int SURFACE = 0x14FFFFFF;
	public static final int SURFACE_HOVER = 0x24FFFFFF;
	public static final int EDGE = 0x1CFFFFFF;
	public static final int ON = 0xFF4ADE80;
	public static final int FILL = 0xD0161617;
	public static final int FILL_HOVER = 0xE02A2A2D;
	public static final int FILL_OFF = 0x90111112;

	private Style() {
	}

	/** Rettangolo con gli angoli smussati di un pixel. */
	public static void round(int x, int y, int w, int h, int color) {
		DrawableHelper.fill(x + 1, y, x + w - 1, y + h, color);
		DrawableHelper.fill(x, y + 1, x + 1, y + h - 1, color);
		DrawableHelper.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	public static void outline(int x, int y, int w, int h, int color) {
		DrawableHelper.fill(x + 1, y, x + w - 1, y + 1, color);
		DrawableHelper.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
		DrawableHelper.fill(x, y + 1, x + 1, y + h - 1, color);
		DrawableHelper.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	/** Pulsante come nelle versioni nuove: scuro, bordo chiaro quando ci passi sopra. */
	public static void button(MinecraftClient mc, int x, int y, int w, int h, String text, boolean hovered, boolean active) {
		round(x, y, w, h, !active ? FILL_OFF : hovered ? FILL_HOVER : FILL);
		if (hovered && active) {
			outline(x, y, w, h, 0x59FFFFFF);
		}
		int color = active ? (hovered ? 0xFFFFFFFF : TEXT) : 0xFF6A6A6A;
		String s = text;
		while (s.length() > 1 && mc.textRenderer.getStringWidth(s) > w - 6) {
			s = s.substring(0, s.length() - 1);
		}
		mc.textRenderer.draw(s, x + (w - mc.textRenderer.getStringWidth(s)) / 2, y + (h - 8) / 2, color, false);
	}

	/** Lo sfondo dei menu del launcher: dal grigio scuro al nero con particelle chiare che salgono piano. */
	public static void background(int w, int h) {
		DrawableHelper.fill(0, 0, w, h, 0xFF0B0B0C);
		gradient(0, 0, w, h, 0xFF1B1B1E, 0xFF0B0B0C);
		glow(w * 0.5f, h * 0.42f, w * 1.3f, h * 1.1f, 0x2CFFFFFF);
		glow(w * 0.18f, h * 0.9f, w * 0.7f, h * 0.6f, 0x14FFFFFF);
		double time = System.currentTimeMillis() % 86_400_000L / 1000.0;
		for (int i = 0; i < 90; i++) {
			float depth = rnd(i, 1);
			float size = 1.5f + 4.5f * depth * depth;
			float x = wrap(rnd(i, 3) * w + Math.sin(time * 0.2 + i * 1.7) * 18, w + 20) - 10;
			float y = h + 10 - wrap(rnd(i, 2) * h + time * (4 + 12 * depth), h + 20);
			float twinkle = 0.55f + 0.45f * (float) Math.sin(time * (0.6 + rnd(i, 4)) + i);
			int grey = 0xB0 + Math.round(0x4F * rnd(i, 5));
			glow(x, y, size * 2.6f, size * 2.6f, Math.round((40 + 150 * depth) * twinkle) << 24 | grey << 16 | grey << 8 | grey);
		}
		gradient(0, h - 40, w, h, 0x00000000, 0x80000000);
	}

	private static final net.minecraft.util.Identifier GLOW = new net.minecraft.util.Identifier("buzclient", "glow");
	private static boolean glowLoaded;

	/** Senza Fabric API le immagini della mod non sono tra le risorse del gioco: si caricano dal jar a mano. */
	private static void loadGlow() {
		glowLoaded = true;
		try (java.io.InputStream in = Style.class.getResourceAsStream("/assets/buzclient/textures/glow.png")) {
			if (in != null) {
				MinecraftClient.getInstance().getTextureManager().loadTexture(GLOW, new net.minecraft.client.texture.NativeImageBackedTexture(javax.imageio.ImageIO.read(in)));
			}
		} catch (java.io.IOException ignored) {
			// senza luce lo sfondo resta solo scuro
		}
	}

	/** Alone morbido centrato in (cx, cy), dalla stessa immagine delle versioni nuove. */
	public static void glow(float cx, float cy, float w, float h, int color) {
		if (!glowLoaded) {
			loadGlow();
		}
		com.mojang.blaze3d.platform.GlStateManager.enableBlend();
		com.mojang.blaze3d.platform.GlStateManager.blendFuncSeparate(770, 771, 1, 0);
		com.mojang.blaze3d.platform.GlStateManager.color((color >> 16 & 0xFF) / 255f, (color >> 8 & 0xFF) / 255f, (color & 0xFF) / 255f, (color >>> 24) / 255f);
		MinecraftClient.getInstance().getTextureManager().bindTexture(GLOW);
		com.mojang.blaze3d.platform.GlStateManager.pushMatrix();
		com.mojang.blaze3d.platform.GlStateManager.translate(cx - w / 2, cy - h / 2, 0);
		com.mojang.blaze3d.platform.GlStateManager.scale(w / 100, h / 100, 1);
		DrawableHelper.drawTexture(0, 0, 0, 0, 100, 100, 100, 100);
		com.mojang.blaze3d.platform.GlStateManager.popMatrix();
		com.mojang.blaze3d.platform.GlStateManager.color(1, 1, 1, 1);
	}

	private static void gradient(int x1, int y1, int x2, int y2, int top, int bottom) {
		int steps = Math.max(1, (y2 - y1) / 2);
		for (int i = 0; i < steps; i++) {
			int a = y1 + (y2 - y1) * i / steps;
			int b = y1 + (y2 - y1) * (i + 1) / steps;
			DrawableHelper.fill(x1, a, x2, b, mix(top, bottom, i / (float) (steps - 1 == 0 ? 1 : steps - 1)));
		}
	}

	private static int mix(int a, int b, float t) {
		int r = 0;
		for (int s = 0; s < 32; s += 8) {
			int ca = a >>> s & 0xFF;
			int cb = b >>> s & 0xFF;
			r |= Math.round(ca + (cb - ca) * t) << s;
		}
		return r;
	}

	private static float rnd(int i, int salt) {
		int n = i * 374761393 + salt * 668265263;
		n = (n ^ (n >>> 13)) * 1274126177;
		return ((n ^ (n >>> 16)) & 0xFFFFFF) / (float) 0x1000000;
	}

	private static float wrap(double v, float size) {
		return (float) (v - Math.floor(v / size) * size);
	}
}
