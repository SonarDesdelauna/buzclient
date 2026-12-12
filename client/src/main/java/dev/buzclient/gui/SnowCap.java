package dev.buzclient.gui;

import dev.buzclient.render.Colors;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

/**
 * Neve posata su un pulsante. Passandoci sopra si stacca a partire dal mouse e cade in grumi e polvere;
 * qualche secondo dopo ricomincia ad accumularsi.
 */
final class SnowCap {
	private static final Identifier CAP = dev.buzclient.BuzClient.id("textures/title/snowcap.png");
	private static final Identifier CLUMP = dev.buzclient.BuzClient.id("textures/title/snowclump.png");
	/** Pixel della texture per pixel GUI; il bordo del pulsante è a metà altezza. */
	private static final int TEX = 4;
	private static final int TEX_W = 816;
	private static final int TEX_H = 80;
	private static final int SLICE = 24;
	private static final int SLICES = TEX_W / SLICE;
	private static final float GRAVITY = 300;
	/** Pixel al secondo con cui il distacco si allarga dal mouse. */
	private static final float SPREAD = 420;
	private static final float REST_SECONDS = 2.5f;
	private static final float GROW_SECONDS = 9;

	private static final class Flake {
		float x;
		float y;
		float vx;
		float vy;
		float angle;
		float spin;
		float size;
		float age;
		float life;
		/** Grumo da 0 a 3, oppure -1 per la polvere. */
		int kind;
	}

	private final Random random = new Random();
	private final float[] amount = new float[SLICES];
	/** Secondi che mancano al distacco di ogni tratto; negativo se non sta per cadere. */
	private final float[] release = new float[SLICES];
	private final List<Flake> flakes = new ArrayList<>();
	private long last = System.nanoTime();
	private float sinceHover = REST_SECONDS;
	private boolean hot;

	SnowCap() {
		java.util.Arrays.fill(amount, 1);
		java.util.Arrays.fill(release, -1);
	}

	/** (x, y) è l'angolo in alto a sinistra del pulsante, largo {@code w}. */
	void draw(GuiGraphicsExtractor g, float x, float y, float w, boolean hover, float mouseX) {
		float dt = Math.min(0.05f, (System.nanoTime() - last) / 1e9f);
		last = System.nanoTime();
		float sliceW = (w + 4) / SLICES;
		if (Theme.animations()) {
			update(dt, x - 2, y, sliceW, hover, mouseX);
		} else {
			java.util.Arrays.fill(amount, 1);
			flakes.clear();
		}

		float s = (w + 4) / TEX_W;
		g.pose().pushMatrix();
		g.pose().translate(x - 2, y + 0.5f);
		g.pose().scale(s, s * 0.86f);
		for (int i = 0; i < SLICES; ) {
			// i tratti vicini con la stessa altezza diventano un solo rettangolo
			int end = i + 1;
			while (end < SLICES && amount[end] == amount[i]) {
				end++;
			}
			if (amount[i] > 0.02f) {
				g.pose().pushMatrix();
				g.pose().scale(1, amount[i]);
				g.blit(RenderPipelines.GUI_TEXTURED, CAP, i * SLICE, -TEX_H / 2, i * SLICE, 0f, (end - i) * SLICE, TEX_H, (end - i) * SLICE, TEX_H, TEX_W, TEX_H, 0xFFFFFFFF);
				g.pose().popMatrix();
			}
			i = end;
		}
		g.pose().popMatrix();
	}

	/** La neve che cade, da disegnare sopra a tutti i pulsanti. */
	void drawFalling(GuiGraphicsExtractor g) {
		for (Flake f : flakes) {
			float fade = Math.min(1, (f.life - f.age) / (f.life * 0.4f));
			int color = Colors.withAlpha(0xFFFFFF, Math.round((f.kind < 0 ? 190 : 255) * fade));
			if (f.kind < 0) {
				TitleTheme.drawGlow(g, f.x, f.y, f.size, f.size, color);
				continue;
			}
			g.pose().pushMatrix();
			g.pose().translate(f.x, f.y);
			g.pose().rotate(f.angle);
			g.pose().scale(f.size / 34f, f.size / 34f);
			g.blit(RenderPipelines.GUI_TEXTURED, CLUMP, -24, -24, f.kind * 48f, 0f, 48, 48, 48, 48, 192, 48, color);
			g.pose().popMatrix();
		}
	}

	private void update(float dt, float left, float y, float sliceW, boolean hover, float mouseX) {
		if (hover && !hot) {
			boolean any = false;
			for (int i = 0; i < SLICES; i++) {
				if (amount[i] > 0.05f && release[i] < 0) {
					release[i] = Math.abs(left + (i + 0.5f) * sliceW - mouseX) / SPREAD + random.nextFloat() * 0.14f;
					any = true;
				}
			}
			if (any) {
				Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.SNOW_BREAK, 0.9f + random.nextFloat() * 0.2f, 0.35f));
			}
		}
		hot = hover;
		sinceHover = hover ? 0 : sinceHover + dt;
		for (int i = 0; i < SLICES; i++) {
			if (release[i] >= 0) {
				release[i] -= dt;
				if (release[i] < 0) {
					drop(left + (i + 0.5f) * sliceW, y, sliceW, amount[i]);
					amount[i] = 0;
				}
			} else if (sinceHover > REST_SECONDS && amount[i] < 1) {
				amount[i] = Math.min(1, amount[i] + dt / GROW_SECONDS * (0.75f + 0.5f * ((i * 7) % 11) / 11f));
			}
		}
		for (Flake f : flakes) {
			f.age += dt;
			// la polvere è leggera: l'aria la frena subito
			float drag = f.kind < 0 ? 3.2f : 0.5f;
			f.vx -= f.vx * drag * dt;
			f.vy += (GRAVITY * (f.kind < 0 ? 0.28f : 1) - f.vy * drag) * dt;
			f.x += f.vx * dt;
			f.y += f.vy * dt;
			f.angle += f.spin * dt;
		}
		flakes.removeIf(f -> f.age >= f.life);
	}

	private void drop(float x, float y, float sliceW, float snow) {
		for (int i = 0; i < 2; i++) {
			flake(x + (random.nextFloat() - 0.5f) * sliceW, y - 1 + i * 2, (3f + 7 * random.nextFloat() * random.nextFloat() + 2 * i) * (0.4f + 0.6f * snow), random.nextInt(4), 0.55f + 0.35f * random.nextFloat(), 16);
		}
		for (int i = 0; i < 5; i++) {
			flake(x + (random.nextFloat() - 0.5f) * sliceW * 2, y + random.nextFloat() * 3, 1.5f + 2.5f * random.nextFloat(), -1, 0.7f + 0.9f * random.nextFloat(), 46);
		}
	}

	private void flake(float x, float y, float size, int kind, float life, float speed) {
		Flake f = new Flake();
		f.x = x;
		f.y = y;
		f.vx = (random.nextFloat() - 0.5f) * 2 * speed;
		f.vy = (random.nextFloat() - 0.35f) * speed;
		f.angle = random.nextFloat() * 6.28f;
		f.spin = (random.nextFloat() - 0.5f) * 9;
		f.size = size;
		f.kind = kind;
		f.life = life;
		flakes.add(f);
	}
}
