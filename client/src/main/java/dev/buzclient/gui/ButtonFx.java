package dev.buzclient.gui;

import dev.buzclient.render.Anim;
import dev.buzclient.render.Colors;
import dev.buzclient.render.Render2D;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Animazioni comuni a tutti i pulsanti: passaggio del mouse, pressione e stato attivo.
 * Si muovono lo sfondo e le icone, mai il testo, che così resta nitido. A riposo il costo è quasi nullo.
 */
public final class ButtonFx {
	private final Anim hoverAnim = new Anim(0, 16);
	private final Anim pressAnim = new Anim(0, 32);
	private final Anim activeAnim = new Anim(0, 14);
	private boolean first = true;

	/** Valori del frame corrente, da 0 a 1. */
	public float hover;
	public float press;
	public float active;

	public ButtonFx update(boolean hot, boolean isActive) {
		float h = hot ? 1 : 0;
		float p = hot && Minecraft.getInstance().mouseHandler.isLeftPressed() ? 1 : 0;
		float a = isActive ? 1 : 0;
		if (first || !Theme.animations()) {
			first = false;
			activeAnim.snap(a);
			if (!Theme.animations()) {
				hoverAnim.snap(h);
				pressAnim.snap(0);
				p = 0;
			}
		}
		hover = hoverAnim.target(h).get();
		press = pressAnim.target(p).get();
		active = activeAnim.target(a).get();
		return this;
	}

	public ButtonFx update(boolean hot) {
		return update(hot, false);
	}

	/** Scala da applicare alle icone: cresce col mouse sopra, si schiaccia al clic. */
	public float iconScale() {
		return 1f + 0.16f * hover - 0.3f * press;
	}

	/** Sfondo del pulsante: si gonfia di un pixel col mouse sopra e rientra al clic. */
	public void box(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int color, int edge) {
		box(g, x, y, w, h, r, color, edge, hover - 2f * press);
	}

	/** Come {@link #box}, ma senza mai uscire dai limiti dati. */
	public void boxInside(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int color, int edge) {
		box(g, x, y, w, h, r, color, edge, -1.5f * press);
	}

	private static void box(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int color, int edge, float e) {
		Render2D.roundRect(g, x - e, y - e, w + 2 * e, h + 2 * e, r, color);
		if (edge != 0) {
			Render2D.roundOutline(g, x - e, y - e, w + 2 * e, h + 2 * e, r, 0.5f, edge);
		}
	}

	/** Pulsante standard (pieno con l'accento, oppure neutro con bordo). */
	public void button(GuiGraphicsExtractor g, float x, float y, float w, float h, boolean primary) {
		if (primary) {
			box(g, x, y, w, h, 3, Colors.lerp(Theme.accent(), 0xFFFFFFFF, 0.22f * hover), 0);
			return;
		}
		box(g, x, y, w, h, 3, Colors.lerp(Theme.SURFACE, Theme.SURFACE_HOVER, hover), Colors.lerp(Theme.EDGE, 0x40FFFFFF, hover));
	}

	/** Effetti di una schermata, uno per pulsante. */
	public static final class Group {
		private final Map<Object, ButtonFx> map = new HashMap<>();

		public ButtonFx get(Object key, boolean hot) {
			return get(key, hot, false);
		}

		public ButtonFx get(Object key, boolean hot, boolean active) {
			return map.computeIfAbsent(key, k -> new ButtonFx()).update(hot, active);
		}
	}
}
