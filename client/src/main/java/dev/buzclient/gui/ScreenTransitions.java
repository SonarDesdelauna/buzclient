package dev.buzclient.gui;

import dev.buzclient.BuzClient;
import dev.buzclient.render.Colors;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Animazione di chiusura delle schermate di BuzClient. La schermata si chiude subito e i comandi tornano
 * al gioco senza attese: per qualche fotogramma se ne disegna solo l'immagine che esce dallo schermo.
 */
public final class ScreenTransitions {
	private static final long CLOSE_MS = 220;
	private static final int BACKDROP_ALPHA = 0x66;

	/** Schermata che sa disegnarsi mentre esce; {@code t} va da 0 (al suo posto) a 1 (fuori dallo schermo). */
	public interface Closing {
		void extractClosing(GuiGraphicsExtractor g, float t);
	}

	private static Screen closing;
	private static long since;

	private ScreenTransitions() {
	}

	public static void register() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) ->
				ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> draw(g, s)));
	}

	/** Per le schermate di Minecraft che implementano {@link Closing} con un mixin. */
	public static void startAny(Screen screen) {
		if (Theme.animations() && screen instanceof Closing) {
			closing = screen;
			since = System.currentTimeMillis();
		}
	}

	/** Da chiamare in {@code removed()}. */
	static <T extends Screen & Closing> void start(T screen) {
		if (Theme.animations()) {
			closing = screen;
			since = System.currentTimeMillis();
		}
	}

	/** Dall'HUD: disegna solo se non c'è una schermata aperta, che altrimenti ci pensa da sé. */
	public static void drawOnHud(GuiGraphicsExtractor g) {
		if (closing != null && Minecraft.getInstance().gui.screen() == null) {
			draw(g, null);
		}
	}

	private static void draw(GuiGraphicsExtractor g, Screen current) {
		Screen s = closing;
		if (s == null) {
			return;
		}
		float t = (System.currentTimeMillis() - since) / (float) CLOSE_MS;
		if (t >= 1 || s == current) {
			closing = null;
			return;
		}
		// parte piano e accelera
		float e = t * t;
		g.pose().pushMatrix();
		try {
			g.fill(0, 0, s.width, s.height, Colors.withAlpha(0, Math.round(BACKDROP_ALPHA * (1 - t))));
			((Closing) s).extractClosing(g, e);
		} catch (RuntimeException ex) {
			closing = null;
			BuzClient.LOG.debug("[BuzClient] Animazione di chiusura interrotta", ex);
		} finally {
			g.pose().popMatrix();
		}
	}
}
