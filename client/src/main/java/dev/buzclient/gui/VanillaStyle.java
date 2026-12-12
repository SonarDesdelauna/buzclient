package dev.buzclient.gui;

import dev.buzclient.BuzClient;
import dev.buzclient.module.client.ClientSettingsModule;
import dev.buzclient.render.Colors;
import dev.buzclient.render.Render2D;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Aspetto dei menu di Minecraft (pulsanti, barre, caselle, sfondi) nello stile di BuzClient: neri e grigi,
 * angoli arrotondati, niente texture. Usato dai mixin dei widget; si spegne dalle impostazioni del client.
 */
public final class VanillaStyle {
	private static final int FILL = 0xD0161617;
	private static final int FILL_HOVER = 0xE02A2A2D;
	private static final int FILL_OFF = 0x90111112;
	private static final int EDGE_HOVER = 0x59FFFFFF;

	private VanillaStyle() {
	}

	public static boolean enabled() {
		BuzClient c = BuzClient.get();
		ClientSettingsModule s = c == null ? null : c.clientSettings();
		return s == null || s.vanillaStyle.get();
	}

	/** Animazioni dei pulsanti di Minecraft, una per widget (sparisce con il widget). */
	private static final java.util.Map<Object, ButtonFx> FX = new java.util.WeakHashMap<>();

	/** Pulsante animato: colore e bordo sfumano, lo sfondo si gonfia col mouse sopra e rientra al clic. */
	public static void button(GuiGraphicsExtractor g, Object key, int x, int y, int w, int h, boolean hovered, boolean active) {
		ButtonFx f = FX.computeIfAbsent(key, k -> new ButtonFx()).update(active && hovered);
		if (!active) {
			button(g, x, y, w, h, false, false);
			return;
		}
		f.box(g, x, y, w, h, 4, Colors.lerp(FILL, FILL_HOVER, f.hover), Colors.lerp(Theme.EDGE, EDGE_HOVER, f.hover));
	}

	public static void button(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hovered, boolean active) {
		int fill = !active ? FILL_OFF : hovered ? FILL_HOVER : FILL;
		Render2D.roundRect(g, x, y, w, h, 4, fill);
		Render2D.roundOutline(g, x, y, w, h, 4, 0.5f, active && hovered ? EDGE_HOVER : Theme.EDGE);
	}

	/** Pista della barra: piena fino alla maniglia. */
	public static void sliderTrack(GuiGraphicsExtractor g, int x, int y, int w, int h, double value, boolean hovered, boolean active) {
		button(g, x, y, w, h, hovered, active);
		float fillW = (float) (4 + value * (w - 8));
		Render2D.roundRect(g, x + 1, y + 1, Math.max(6, fillW), h - 2, 3, Colors.withAlpha(0xFFFFFF, hovered ? 58 : 42));
	}

	/** Maniglia: una linea chiara sottile, che copre poco il testo. */
	public static void sliderHandle(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hovered) {
		Render2D.roundRect(g, x + w / 2f - 1, y + 3, 2, h - 6, 1, hovered ? 0xFFFFFFFF : 0xFFCFCFD2);
	}

	public static void scrollbar(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean track) {
		float bw = 3;
		float bx = x + (w - bw) / 2f;
		if (track) {
			Render2D.roundRect(g, bx, y, bw, h, bw / 2, 0x1AFFFFFF);
		} else {
			Render2D.roundRect(g, bx, y + 1, bw, h - 2, bw / 2, 0x99FFFFFF);
		}
	}

	public static void editBox(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused) {
		Render2D.roundRect(g, x, y, w, h, 4, 0xE00C0C0D);
		Render2D.roundOutline(g, x, y, w, h, 4, 0.5f, focused ? 0x80FFFFFF : Theme.EDGE);
	}

	public static void checkbox(GuiGraphicsExtractor g, int x, int y, int size, boolean selected, boolean hovered) {
		if (selected) {
			Render2D.roundRect(g, x, y, size, size, 3, Theme.accent());
			Render2D.label(g, Theme.font(), "✓", x + size / 2f, y + size / 2f, 1f, 0f, Colors.readableTextOn(Theme.accent()));
		} else {
			button(g, x, y, size, size, hovered, true);
		}
	}

	/** Sfondo dei menu e delle liste: nero trasparente invece della texture. */
	public static void menuBackground(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		g.fill(x, y, x + w, y + h, 0x8C0A0A0B);
	}

	public static void separators(GuiGraphicsExtractor g, int x0, int x1, int top, int bottom) {
		g.fill(x0, top - 1, x1, top, Theme.EDGE);
		g.fill(x0, bottom, x1, bottom + 1, Theme.EDGE);
	}
}
