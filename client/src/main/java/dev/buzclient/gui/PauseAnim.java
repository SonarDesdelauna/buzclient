package dev.buzclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;

/**
 * Apertura e chiusura animate del menu ESC: la scheda con i pulsanti entra crescendo e salendo, ed esce al contrario
 * (con {@link ScreenTransitions}: i comandi tornano subito al gioco). Lo sfondo del gioco non si muove.
 */
public final class PauseAnim {
	static final long OPEN_MS = 260;

	private static PauseScreen screen;
	private static long openedAt;

	private PauseAnim() {
	}

	/** Il menu è stato aperto (non ridimensionato). */
	public static void opened(PauseScreen s) {
		if (s != screen) {
			screen = s;
			openedAt = System.currentTimeMillis();
		}
	}

	/** Si torna al gioco dal menu ESC: parte l'animazione d'uscita. */
	public static void leaving(Screen current, Screen next) {
		if (next == null && current instanceof PauseScreen p && current instanceof ScreenTransitions.Closing
				&& p.showsPauseMenu() && VanillaStyle.enabled() && Minecraft.getInstance().level != null) {
			screen = null;
			ScreenTransitions.startAny(current);
		}
	}

	/** Prima di disegnare scheda e pulsanti durante l'apertura. Restituisce true se ha aperto una trasformazione. */
	public static boolean push(PauseScreen s, GuiGraphicsExtractor g, int width, int height) {
		if (s != screen || !Theme.animations()) {
			return false;
		}
		float o = Math.min(1f, (System.currentTimeMillis() - openedAt) / (float) OPEN_MS);
		if (o >= 1f) {
			return false;
		}
		transform(g, width, height, 1 - (1 - o) * (1 - o) * (1 - o));
		return true;
	}

	/** {@code t} 1 = al suo posto, 0 = più piccola e più in basso. */
	public static void transform(GuiGraphicsExtractor g, int width, int height, float t) {
		float scale = 0.82f + 0.18f * t;
		g.pose().pushMatrix();
		g.pose().translate(width / 2f, height / 2f + (1 - t) * 24);
		g.pose().scale(scale, scale);
		g.pose().translate(-width / 2f, -height / 2f);
	}

	public static void pop(GuiGraphicsExtractor g) {
		g.pose().popMatrix();
	}
}
