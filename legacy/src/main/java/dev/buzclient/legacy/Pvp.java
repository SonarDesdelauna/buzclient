package dev.buzclient.legacy;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.Window;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.ClientPlayerEntity;
import net.minecraft.util.math.Box;

/** Le funzioni PvP della 1.8.9: combo, reach, mirino, animazioni 1.7. Solo informazioni e grafica, nessun vantaggio. */
public final class Pvp {
	private static Entity target;
	private static long lastAttack;
	private static int countedHurt = -1;
	private static int combo;
	private static long lastCombo;
	private static double reach = -1;
	private static long reachTime;
	private static boolean swingPending;
	private static int lastOwnHurt;

	private Pvp() {
	}

	/** Il giocatore ha colpito {@code e}: si misura la distanza dagli occhi al punto più vicino del suo riquadro. */
	public static void attacked(ClientPlayerEntity player, Entity e) {
		Box b = e.getBoundingBox();
		double ex = player.x;
		double ey = player.y + player.getEyeHeight();
		double ez = player.z;
		double dx = Math.max(b.minX - ex, Math.max(0, ex - b.maxX));
		double dy = Math.max(b.minY - ey, Math.max(0, ey - b.maxY));
		double dz = Math.max(b.minZ - ez, Math.max(0, ez - b.maxZ));
		reach = Math.sqrt(dx * dx + dy * dy + dz * dz);
		reachTime = System.currentTimeMillis();
		if (e != target) {
			target = e;
			combo = 0;
		}
		lastAttack = System.currentTimeMillis();
	}

	/** Clic sinistro: con le animazioni 1.7, mentre si para con la spada il braccio colpisce lo stesso. */
	public static void leftClick() {
		swingPending = true;
	}

	public static void tick(MinecraftClient mc) {
		ClientPlayerEntity p = mc.player;
		if (p == null) {
			target = null;
			combo = 0;
			swingPending = false;
			return;
		}
		long now = System.currentTimeMillis();
		// combo: ogni colpo che va a segno (il bersaglio diventa rosso) poco dopo il nostro attacco
		if (target instanceof LivingEntity t) {
			if (t.hurtTime == t.maxHurtTime && t.hurtTime > 0 && now - lastAttack < 600 && countedHurt != t.ticksAlive) {
				countedHurt = t.ticksAlive;
				combo++;
				lastCombo = now;
			}
			if (!t.isAlive()) {
				target = null;
			}
		}
		// se ci colpiscono o passa troppo tempo, la combo riparte
		if (p.hurtTime == p.maxHurtTime && p.hurtTime > 0 && lastOwnHurt != p.ticksAlive) {
			lastOwnHurt = p.ticksAlive;
			combo = 0;
		}
		if (now - lastCombo > 2500) {
			combo = 0;
		}
		if (swingPending) {
			swingPending = false;
			if (BuzLegacy.config().animations17 && p.isUsingItem() && mc.currentScreen == null) {
				// solo l'animazione, sul nostro schermo: al server non si manda nulla
				if (!p.handSwinging || p.handSwingTicks >= 3 || p.handSwingTicks < 0) {
					p.handSwingTicks = -1;
					p.handSwinging = true;
				}
			}
		}
	}

	public static int combo() {
		return combo;
	}

	/** Ultimo reach in blocchi, o -1 se è passato troppo tempo. */
	public static double reach() {
		return System.currentTimeMillis() - reachTime < 3000 ? reach : -1;
	}

	/** Disegna il mirino scelto al centro dello schermo. */
	public static void drawCrosshair(MinecraftClient mc) {
		int style = BuzLegacy.config().crosshair;
		if (style == 0 || mc.options.perspective != 0 || mc.options.debugEnabled) {
			return;
		}
		Window w = new Window(mc);
		int cx = w.getWidth() / 2;
		int cy = w.getHeight() / 2;
		int c = BuzLegacy.config().crosshairColor;
		int shadow = 0x80000000;
		if (style == 1 || style == 3) {
			// croce con un piccolo spazio al centro
			box(cx - 6, cy, 4, 1, c, shadow);
			box(cx + 3, cy, 4, 1, c, shadow);
			box(cx, cy - 6, 1, 4, c, shadow);
			box(cx, cy + 3, 1, 4, c, shadow);
		}
		if (style == 2 || style == 3) {
			box(cx, cy, 1, 1, c, shadow);
		}
		if (style == 4) {
			for (int a = 0; a < 24; a++) {
				double r = a * Math.PI / 12;
				int x = cx + (int) Math.round(Math.cos(r) * 4);
				int y = cy + (int) Math.round(Math.sin(r) * 4);
				DrawableHelper.fill(x, y, x + 1, y + 1, c);
			}
			box(cx, cy, 1, 1, c, shadow);
		}
	}

	private static void box(int x, int y, int w, int h, int color, int shadow) {
		DrawableHelper.fill(x - 1, y - 1, x + w + 1, y + h + 1, shadow);
		DrawableHelper.fill(x, y, x + w, y + h, color);
	}

	/** Le impostazioni di Minecraft che danno più FPS senza cambiare il modo di giocare. */
	public static void applyFpsSettings(MinecraftClient mc) {
		var o = mc.options;
		o.fancyGraphics = false;
		o.cloudMode = 0;
		o.entityShadows = false;
		o.particle = 1;
		o.vbo = true;
		o.mipmapLevels = 0;
		o.maxFramerate = 260;
		o.save();
		mc.worldRenderer.reload();
	}
}
