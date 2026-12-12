package dev.buzclient.gui.widget;

import dev.buzclient.gui.Theme;
import dev.buzclient.render.Anim;
import dev.buzclient.render.Colors;
import dev.buzclient.render.Render2D;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Interruttore a pillola: chiaro quando è acceso, grigio scuro quando è spento; il pallino scivola. */
public final class PillToggle extends Widget {
	public static final int PILL_W = 26;
	public static final int PILL_H = 11;

	private final String label;
	private final BooleanSupplier getter;
	private final Consumer<Boolean> setter;
	private final Anim knob;

	public PillToggle(String labelKey, BooleanSupplier getter, Consumer<Boolean> setter) {
		this.label = labelKey == null ? "" : Component.translatable(labelKey).getString();
		this.getter = getter;
		this.setter = setter;
		this.knob = new Anim(getter.getAsBoolean() ? 1 : 0, 16);
	}

	@Override
	public int height() {
		return 14;
	}

	/** Disegna solo la pillola in (px, py): usato anche dalle card della griglia. */
	public static void drawPill(GuiGraphicsExtractor g, float px, float py, float t, boolean hovered) {
		int bg = Colors.lerp(0xFF2E2E31, Theme.accent(), t);
		if (hovered) {
			bg = Colors.lerp(bg, 0xFFFFFFFF, 0.1f);
		}
		int knobColor = Colors.lerp(0xFF9A9A9E, 0xFF0A0A0B, t);
		Render2D.roundRect(g, px, py, PILL_W, PILL_H, PILL_H / 2f, bg);
		// a metà corsa il pallino si allunga, come se scivolasse
		float d = PILL_H - 3;
		float stretch = 4f * t * (1 - t) * 4f;
		float kx = px + 1.5f + t * (PILL_W - PILL_H) - stretch / 2f;
		Render2D.roundRect(g, kx, py + 1.5f, d + stretch, d, d / 2f, knobColor);
	}

	@Override
	public void render(GuiGraphicsExtractor g, int mx, int my) {
		knob.target(getter.getAsBoolean() ? 1 : 0);
		float t = Theme.animations() ? knob.get() : knob.target();
		float py = y + (height() - PILL_H) / 2f;
		drawPill(g, x, py, t, hovered(mx, my));
		g.text(font(), Render2D.ellipsize(font(), label, w - PILL_W - 8), x + PILL_W + 6, y + (height() - 8) / 2, Theme.TEXT, false);
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (button == 0 && hovered(mx, my)) {
			setter.accept(!getter.getAsBoolean());
			return true;
		}
		return false;
	}
}
