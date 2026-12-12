package dev.buzclient.gui;

import dev.buzclient.BuzClient;
import dev.buzclient.Today;
import dev.buzclient.render.Colors;
import java.time.LocalDate;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Temi della schermata principale. Ognuno ha due strati disegnati da {@code tools/make_title_themes.py} che si
 * muovono con il mouse, più personaggi e particelle calcolati dal tempo (nessuno stato da aggiornare).
 */
public enum TitleTheme {
	CHRISTMAS, WINTER, SPRING, SUMMER, AUTUMN, HALLOWEEN;

	private static final int SCENE_W = 1920;
	private static final int SCENE_H = 1080;
	private static final Identifier GLOW = sprite("glow");
	private static final Identifier SANTA = sprite("santa");
	private static final Identifier SANTA_ARM = sprite("santa_arm");
	private static final Identifier SLEIGH = sprite("sleigh");
	private static final Identifier BAT = sprite("bat");
	private static final Identifier PETAL = sprite("petal");
	private static final Identifier LEAF = sprite("leaf");
	private static final Identifier RAYS = sprite("rays");
	private static final Identifier HAT_SANTA = sprite("hat_santa");
	private static final Identifier HAT_WITCH = sprite("hat_witch");
	private static final int[] BULBS = {0xFF5050, 0xFFC93C, 0x55E08A, 0x5AB8FF, 0xFF85D8};
	private static final int[] PETALS = {0xFFFFCFE0, 0xFFF3A3C2, 0xFFFFE8F0};
	private static final int[] LEAVES = {0xFFDB6C2C, 0xFFF59A3B, 0xFFB5432A, 0xFFFFCB5C};

	/** Tema le cui immagini sono in memoria: al cambio le vecchie si liberano (circa 16 MB l'una). */
	private static TitleTheme loaded;
	private static float parallaxX;
	private static float parallaxY;
	private static long lastFrame;

	private final Identifier back = sprite(name().toLowerCase(Locale.ROOT) + "_back");
	private final Identifier front = sprite(name().toLowerCase(Locale.ROOT) + "_front");

	private static Identifier sprite(String name) {
		return BuzClient.id("textures/title/" + name + ".png");
	}

	/** Tema del periodo: feste prima, altrimenti la stagione. */
	public static TitleTheme forDate(LocalDate d) {
		int md = d.getMonthValue() * 100 + d.getDayOfMonth();
		if (md >= 1201 || md <= 106) {
			return CHRISTMAS;
		}
		if (md >= 1015 && md <= 1102) {
			return HALLOWEEN;
		}
		return switch (d.getMonthValue()) {
			case 1, 2 -> WINTER;
			case 3, 4, 5 -> SPRING;
			case 6, 7, 8 -> SUMMER;
			default -> AUTUMN;
		};
	}

	public static TitleTheme current() {
		return forDate(Today.get());
	}

	// ------------------------------------------------------------------ sfondo

	public static void drawBackground(GuiGraphicsExtractor g, int w, int h, int mx, int my) {
		TitleTheme t = current();
		if (t != loaded) {
			if (loaded != null) {
				var textures = Minecraft.getInstance().getTextureManager();
				textures.release(loaded.back);
				textures.release(loaded.front);
			}
			loaded = t;
		}
		t.draw(g, w, h, mx, my);
	}

	private void draw(GuiGraphicsExtractor g, int w, int h, int mx, int my) {
		boolean moving = Theme.animations();
		long now = System.currentTimeMillis();
		if (moving) {
			float k = 1 - (float) Math.exp(-Math.min(100, now - lastFrame) / 250f);
			parallaxX += (Math.clamp(mx / (float) w, 0f, 1f) - 0.5f - parallaxX) * k;
			parallaxY += (Math.clamp(my / (float) h, 0f, 1f) - 0.5f - parallaxY) * k;
		}
		lastFrame = now;
		// con le animazioni spente la scena resta ferma su un istante
		double time = moving ? now % 86_400_000L / 1000.0 : 12;

		// un po' più grande dello schermo, così il parallasse non scopre i bordi; ancorata in basso
		float scale = Math.max(w * 1.04f / SCENE_W, h * 1.04f / SCENE_H);
		float sw = SCENE_W * scale;
		float sh = SCENE_H * scale;
		float ox = (w - sw) / 2 - parallaxX * w * 0.012f;
		float oy = h - sh + h * 0.015f - parallaxY * h * 0.012f;
		sprite(g, back, ox, oy, sw, sh, 0, 0xFFFFFFFF);

		if (this == CHRISTMAS) {
			drawSleigh(g, w, h, time);
		} else if (this == HALLOWEEN) {
			drawBats(g, w, h, time);
		}
		float fx = (w - sw) / 2 - parallaxX * w * 0.03f;
		float fy = h - sh + h * 0.015f - parallaxY * h * 0.02f;
		sprite(g, front, fx, fy, sw, sh, 0, 0xFFFFFFFF);

		switch (this) {
			case CHRISTMAS -> {
				drawSanta(g, Math.min(fx + 1370 * scale, w - 50), fy + 1010 * scale, 300 * scale, time);
				drawSnow(g, w, h, time);
				drawLights(g, w, time);
			}
			case WINTER -> drawSnow(g, w, h, time);
			case SPRING -> drawFalling(g, w, h, time, PETAL, PETALS, 46, 5);
			case AUTUMN -> drawFalling(g, w, h, time, LEAF, LEAVES, 40, 8);
			case SUMMER -> drawFireflies(g, w, h, time, 0xFFE9A0);
			case HALLOWEEN -> drawFireflies(g, w, h, time, 0xFF9A3C);
			default -> {
			}
		}
		// più scuro in basso, dove ci sono i testi
		g.fillGradient(0, 0, w, h, 0x08000000, 0x40000000);
		g.fillGradient(0, h - 50, w, h, 0x00000000, 0x90000000);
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

	private static void drawSnow(GuiGraphicsExtractor g, int w, int h, double time) {
		for (int i = 0; i < 130; i++) {
			float depth = rnd(i, 1);
			float size = 2 + 4 * depth * depth;
			float y = wrap(rnd(i, 2) * h + time * (12 + 26 * depth), h + 12) - 8;
			float x = wrap(rnd(i, 3) * w + time * (3 + 5 * depth) + Math.sin(time * 0.7 + i) * 7, w + 12) - 6;
			sprite(g, GLOW, x, y, size, size, 0, Colors.withAlpha(0xFFFFFF, Math.round(130 + 125 * depth)));
		}
	}

	private static void drawFalling(GuiGraphicsExtractor g, int w, int h, double time, Identifier texture, int[] colors, int count, int baseSize) {
		for (int i = 0; i < count; i++) {
			float depth = rnd(i, 1);
			float size = baseSize * (0.7f + 0.8f * depth);
			float y = wrap(rnd(i, 2) * h + time * (14 + 16 * depth), h + 30) - 15;
			float x = wrap(rnd(i, 3) * w + time * (8 + 10 * depth) + Math.sin(time * 0.9 + i) * 14, w + 30) - 15;
			// la larghezza che oscilla dà l'idea della foglia che si gira in aria
			float flip = 0.45f + 0.55f * (float) Math.abs(Math.sin(time * (0.8 + rnd(i, 4)) + i));
			float angle = (float) (time * (rnd(i, 5) - 0.5) * 2 + i);
			sprite(g, texture, x, y, size * flip, size, angle, colors[i % colors.length]);
		}
	}

	private static void drawFireflies(GuiGraphicsExtractor g, int w, int h, double time, int rgb) {
		for (int i = 0; i < 34; i++) {
			float x = (float) (rnd(i, 3) * w + Math.sin(time * 0.31 + i * 2.1) * 22);
			float y = h - wrap(rnd(i, 2) * h * 0.75 + time * (3 + 5 * rnd(i, 1)), h * 0.75f);
			float life = (float) Math.max(0, Math.sin(time * (0.7 + rnd(i, 4)) + i * 1.7));
			float size = 3 + 5 * rnd(i, 1);
			sprite(g, GLOW, x, y, size, size, 0, Colors.withAlpha(rgb, Math.round(230 * life)));
		}
	}

	/** La slitta attraversa il cielo ogni 24 secondi, con una scia di scintille. */
	private static void drawSleigh(GuiGraphicsExtractor g, int w, int h, double time) {
		float p = (float) (time % 24 / 15);
		if (p > 1) {
			return;
		}
		float sw = Math.clamp(w * 0.26f, 110, 230);
		float sh = sw * 260 / 900;
		float x = -sw + p * (w + 2 * sw) - sw / 2;
		float y = sleighY(p, h, time);
		for (int i = 0; i < 26; i++) {
			float q = p - 0.012f * (i + 1) * 0.6f;
			float tx = -sw + q * (w + 2 * sw) - sw + 6;
			float ty = sleighY(q, h, time) + sh * 0.3f + (rnd(i, 6) - 0.5f) * (4 + i * 0.7f) + i * 0.4f;
			float s = 4.5f * (1 - i / 30f);
			float twinkle = 0.5f + 0.5f * (float) Math.sin(time * 9 + i * 2.3);
			sprite(g, GLOW, tx, ty, s, s, 0, Colors.withAlpha(0xFFE08A, Math.round(220 * (1 - i / 26f) * twinkle)));
		}
		sprite(g, SLEIGH, x - sw / 2, y - sh / 2, sw, sh, -0.06f + 0.03f * (float) Math.sin(time * 1.4), 0xFFFFFFFF);
	}

	private static float sleighY(float p, int h, double time) {
		return h * (0.36f - 0.16f * (float) Math.sin(Math.PI * Math.clamp(p, 0f, 1f))) + 3 * (float) Math.sin(p * 30);
	}

	private static void drawBats(GuiGraphicsExtractor g, int w, int h, double time) {
		for (int i = 0; i < 9; i++) {
			float size = 12 + 16 * rnd(i, 1);
			float x = wrap(rnd(i, 3) * w + time * (16 + 22 * rnd(i, 4)), w + 80) - 40;
			float y = h * (0.08f + 0.4f * rnd(i, 2)) + 10 * (float) Math.sin(time * 1.3 + i * 2);
			float flap = 0.62f + 0.38f * (float) Math.sin(time * (9 + 4 * rnd(i, 5)) + i);
			sprite(g, BAT, x - size * flap / 2, y, size * flap, size / 2, 0.12f * (float) Math.sin(time + i), 0xFFFFFFFF);
		}
	}

	/** Babbo Natale con i piedi in (cx, feet), alto circa {@code size}: si dondola e saluta. */
	private static void drawSanta(GuiGraphicsExtractor g, float cx, float feet, float size, double time) {
		float u = size / 380;
		float sway = 0.025f * (float) Math.sin(time * 1.6);
		g.pose().pushMatrix();
		g.pose().translate(cx, feet);
		g.pose().rotate(sway);
		g.pose().scale(u, u);
		// ogni 5 secondi saluta per 2, poi abbassa il braccio
		double phase = time % 5;
		float raise = (float) Math.clamp(Math.min(phase * 2.5, (3.2 - phase) * 2.5), 0, 1);
		raise = raise * raise * (3 - 2 * raise);
		g.pose().pushMatrix();
		g.pose().translate(68, -172);
		g.pose().rotate(1.35f * (1 - raise) + raise * 0.28f * (float) Math.sin(time * 9));
		blit(g, SANTA_ARM, -30, -124, 140, 150, 0xFFFFFFFF);
		g.pose().popMatrix();
		blit(g, SANTA, -150, -370, 300, 380, 0xFFFFFFFF);
		g.pose().popMatrix();
	}

	/** Filo di lucine lungo il bordo alto dello schermo. */
	private static void drawLights(GuiGraphicsExtractor g, int w, double time) {
		int spans = Math.max(3, Math.round(w / 110f));
		float span = w / (float) spans;
		int bulbs = 6;
		for (int s = 0; s < spans; s++) {
			for (int x = 0; x < span; x += 2) {
				g.fill(Math.round(s * span + x), Math.round(wire(x / span)), Math.round(s * span + x) + 2, Math.round(wire(x / span)) + 1, 0xFF14301F);
			}
			for (int b = 0; b < bulbs; b++) {
				float t = (b + 0.5f) / bulbs;
				int n = s * bulbs + b;
				float x = (s + t) * span;
				float y = wire(t) + 3;
				float on = 0.35f + 0.65f * (float) Math.pow(0.5 + 0.5 * Math.sin(time * 2.2 + n * Math.PI * 2 / 3), 2);
				int color = BULBS[n % BULBS.length];
				sprite(g, GLOW, x - 9, y - 9, 18, 18, 0, Colors.withAlpha(color, Math.round(150 * on)));
				dev.buzclient.render.Render2D.roundRect(g, x - 1.5f, y - 2, 3, 5, 1.5f, Colors.lerp(Colors.withAlpha(Colors.lerp(0xFF000000, color | 0xFF000000, 0.55f), 255), color | 0xFF000000, on));
			}
		}
	}

	private static float wire(float t) {
		return 1 + 9 * 4 * t * (1 - t);
	}

	// ------------------------------------------------------------------ decorazioni dell'interfaccia

	/** Cappello appoggiato sulla punta in alto del logo, oppure null. */
	private Identifier hat() {
		return this == CHRISTMAS ? HAT_SANTA : this == HALLOWEEN ? HAT_WITCH : null;
	}

	public boolean hasHat() {
		return hat() != null;
	}

	/** (cx, top) è la punta in alto del logo. */
	public void drawHat(GuiGraphicsExtractor g, float cx, float top, int logo, float alpha) {
		if (hat() == null) {
			return;
		}
		float w = logo * 0.62f;
		float h = w * 0.7f;
		float sway = Theme.animations() ? 0.03f * (float) Math.sin(System.currentTimeMillis() / 800.0) : 0;
		sprite(g, hat(), cx - w * 0.49f, top - h * 0.66f, w, h, 0.06f + sway, Colors.withAlpha(0xFFFFFF, Math.round(255 * alpha)));
	}

	/** Se i pulsanti sono coperti di neve. */
	public boolean snowy() {
		return this == CHRISTMAS || this == WINTER;
	}

	/** Raggi di luce attorno a (cx, cy). */
	static void drawRays(GuiGraphicsExtractor g, float cx, float cy, float size, float angle, int color) {
		sprite(g, RAYS, cx - size / 2, cy - size / 2, size, size, angle, color);
	}

	/** Alone morbido centrato in (cx, cy). */
	public static void drawGlow(GuiGraphicsExtractor g, float cx, float cy, float w, float h, int color) {
		sprite(g, GLOW, cx - w / 2, cy - h / 2, w, h, 0, color);
	}

	// ------------------------------------------------------------------ disegno

	/** Immagine intera nel rettangolo dato, ruotata attorno al centro; posizioni frazionarie per un moto fluido. */
	private static void sprite(GuiGraphicsExtractor g, Identifier texture, float x, float y, float w, float h, float angle, int color) {
		if (Colors.alpha(color) == 0 || w <= 0 || h <= 0) {
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(x + w / 2, y + h / 2);
		if (angle != 0) {
			g.pose().rotate(angle);
		}
		g.pose().scale(w / 100, h / 100);
		blit(g, texture, -50, -50, 100, 100, color);
		g.pose().popMatrix();
	}

	private static void blit(GuiGraphicsExtractor g, Identifier texture, int x, int y, int w, int h, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0f, 0f, w, h, w, h, w, h, color);
	}
}
