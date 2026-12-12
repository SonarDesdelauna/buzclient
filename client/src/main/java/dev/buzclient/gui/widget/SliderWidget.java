package dev.buzclient.gui.widget;

import dev.buzclient.core.setting.NumberSetting;
import dev.buzclient.gui.Theme;
import dev.buzclient.render.Render2D;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Slider per {@link NumberSetting}: etichetta a sinistra, barra a destra, valore numerico accanto. */
public final class SliderWidget extends Widget {
	private final NumberSetting setting;
	private final String label;
	private boolean dragging;

	public SliderWidget(NumberSetting setting) {
		this.setting = setting;
		this.label = Component.translatable(setting.nameKey()).getString();
	}

	@Override
	public int height() {
		return 14;
	}

	private int trackX() {
		return x + Math.min(w / 2, Math.max(70, w - 130));
	}

	private int trackW() {
		return x + w - 30 - trackX();
	}

	private String valueText() {
		double v = setting.get();
		return setting.step() >= 1 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.2f", v);
	}

	private final dev.buzclient.render.Anim knob = new dev.buzclient.render.Anim(4f, 18);

	@Override
	public void render(GuiGraphicsExtractor g, int mx, int my) {
		int tx = trackX();
		int tw = trackW();
		int cy = y + height() / 2;
		g.text(font(), Render2D.ellipsize(font(), label, tx - x - 6), x, y + 3, Theme.TEXT, false);
		double frac = (setting.get() - setting.min()) / Math.max(1e-9, setting.max() - setting.min());
		Render2D.roundRect(g, tx, cy - 1.5f, tw, 3, 1.5f, Theme.SURFACE_ACTIVE);
		Render2D.roundRect(g, tx, cy - 1.5f, (float) (tw * frac), 3, 1.5f, Theme.accent());
		boolean hot = dragging || Render2D.inside(mx, my, tx - 4, y, tw + 8, height());
		Render2D.circle(g, tx + (float) (tw * frac), cy, Theme.animations() ? knob.target(dragging ? 5.5f : hot ? 5f : 4f).get() : 4f, 0xFFFFFFFF);
		String v = valueText();
		Render2D.text(g, font(), v, x + w - font().width(v), y + 3, 1f, Theme.MUTED, false);
	}

	private void update(double mx) {
		double frac = Math.clamp((mx - trackX()) / Math.max(1, trackW()), 0, 1);
		setting.set(setting.min() + frac * (setting.max() - setting.min()));
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (button == 0 && Render2D.inside(mx, my, trackX() - 4, y, trackW() + 8, height())) {
			dragging = true;
			update(mx);
			return true;
		}
		return false;
	}

	@Override
	public void mouseDragged(double mx, double my, int button) {
		if (dragging) {
			update(mx);
		}
	}

	@Override
	public void mouseReleased(double mx, double my, int button) {
		dragging = false;
	}
}
