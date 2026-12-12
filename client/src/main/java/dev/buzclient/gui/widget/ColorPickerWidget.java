package dev.buzclient.gui.widget;

import dev.buzclient.core.setting.ColorSetting;
import dev.buzclient.gui.Theme;
import dev.buzclient.render.Colors;
import dev.buzclient.render.Render2D;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * Color picker completo per {@link ColorSetting}: chiuso mostra etichetta, campione e codice esadecimale;
 * cliccando sul campione si apre con quadrato saturazione/luminosità, barra della tinta, barra dell'opacità,
 * colori predefiniti e campo hex modificabile.
 */
public final class ColorPickerWidget extends Widget {
	private static final int ROW_H = 14;
	private static final int AREA_H = 64;
	private static final int[] PRESETS = {
			0xFFFFFFFF, 0xFFB0B4C0, 0xFF5A6175, 0xFF000000,
			0xFFFF4D4D, 0xFFFF9F1C, 0xFFFFD23F, 0xFF7BE36A,
			0xFF2EC4B6, 0xFF3A86FF, 0xFF8338EC, 0xFFFF5DA2,
			0xFFFFB020, 0xFF27B26E, 0xFF00B4D8, 0xC8000000,
	};

	private final ColorSetting setting;
	private final String label;
	private final TextField hex = new TextField(null, 9);
	private boolean open;
	private int dragTarget; // 0 nessuno, 1 quadrato, 2 tinta, 3 opacità
	private float hue;
	private float sat;
	private float val;

	public ColorPickerWidget(ColorSetting setting) {
		this.setting = setting;
		this.label = Component.translatable(setting.nameKey()).getString();
		hex.filter(c -> c == '#' || Character.digit(c, 16) >= 0).onSubmit(this::applyHex);
		syncFromSetting();
	}

	private void syncFromSetting() {
		float[] hsv = Colors.toHsv(setting.argb());
		// mantiene la tinta corrente se il colore è grigio (saturazione 0)
		if (hsv[1] > 0.001f && hsv[2] > 0.001f) {
			hue = hsv[0];
		}
		sat = hsv[1];
		val = hsv[2];
		if (!hex.focused()) {
			hex.setValue(ColorSetting.toHex(setting.argb()));
		}
	}

	private void applyHex(String s) {
		Integer parsed = ColorSetting.parseHex(s.trim());
		if (parsed != null) {
			setting.set(parsed);
		}
		syncFromSetting();
	}

	private void applyHsv() {
		int rgb = Colors.hsv(hue, sat, val);
		setting.set(Colors.withAlpha(rgb, Colors.alpha(setting.argb())));
		hex.setValue(ColorSetting.toHex(setting.argb()));
	}

	@Override
	public int height() {
		return open ? ROW_H + AREA_H + 6 : ROW_H;
	}

	private int swatchX() {
		return x + w - 66;
	}

	// geometria dell'area aperta
	private int areaY() {
		return y + ROW_H + 4;
	}

	private int svX() {
		return x + 4;
	}

	private int svW() {
		return Math.max(60, Math.min(130, w - 110));
	}

	private int hueX() {
		return svX() + svW() + 6;
	}

	private int alphaX() {
		return hueX() + 12;
	}

	private int presetsX() {
		return alphaX() + 14;
	}

	@Override
	public boolean capturesKeyboard() {
		return hex.capturesKeyboard();
	}

	@Override
	public void render(GuiGraphicsExtractor g, int mx, int my) {
		if (dragTarget == 0) {
			syncFromSetting();
		}
		int sx = swatchX();
		g.text(font(), Render2D.ellipsize(font(), label, sx - x - 6), x, y + 3, Theme.TEXT, false);
		checker(g, sx, y + 2, 10, 10);
		Render2D.roundRect(g, sx, y + 2, 10, 10, 2, setting.argb());
		Render2D.roundOutline(g, sx, y + 2, 10, 10, 2, 0.5f, open ? Theme.accent() : Theme.EDGE);
		hex.x = sx + 14;
		hex.y = y;
		hex.w = 52;
		hex.height(ROW_H);
		hex.render(g, mx, my);
		if (!open) {
			return;
		}

		int ay = areaY();
		// quadrato saturazione (orizzontale) / luminosità (verticale): una colonna di gradiente per pixel
		int svW = svW();
		for (int i = 0; i < svW; i++) {
			int top = Colors.hsv(hue, i / (float) (svW - 1), 1f);
			g.fillGradient(svX() + i, ay, svX() + i + 1, ay + AREA_H, top, 0xFF000000);
		}
		Render2D.roundOutline(g, svX(), ay, svW, AREA_H, 0, 0.5f, Theme.EDGE);
		float cx = svX() + sat * (svW - 1);
		float cy = ay + (1 - val) * AREA_H;
		Render2D.roundOutline(g, cx - 3, cy - 3, 6, 6, 3, 1, 0xFFFFFFFF);

		// barra della tinta
		int segs = 6;
		for (int i = 0; i < segs; i++) {
			int y0 = ay + i * AREA_H / segs;
			int y1 = ay + (i + 1) * AREA_H / segs;
			g.fillGradient(hueX(), y0, hueX() + 8, y1, Colors.hsv(i / (float) segs, 1, 1), Colors.hsv((i + 1) / (float) segs, 1, 1));
		}
		float hy = ay + hue * AREA_H;
		g.fill(hueX() - 1, Math.round(hy) - 1, hueX() + 9, Math.round(hy) + 1, 0xFFFFFFFF);

		// barra dell'opacità su scacchiera
		checker(g, alphaX(), ay, 8, AREA_H);
		int rgb = setting.argb() & 0xFFFFFF;
		g.fillGradient(alphaX(), ay, alphaX() + 8, ay + AREA_H, 0xFF000000 | rgb, rgb);
		float alphaY = ay + (1 - Colors.alpha(setting.argb()) / 255f) * AREA_H;
		g.fill(alphaX() - 1, Math.round(alphaY) - 1, alphaX() + 9, Math.round(alphaY) + 1, 0xFFFFFFFF);

		// colori predefiniti
		int px = presetsX();
		for (int i = 0; i < PRESETS.length; i++) {
			int bx = px + (i % 4) * 11;
			int by = ay + (i / 4) * 11;
			checker(g, bx, by, 9, 9);
			Render2D.roundRect(g, bx, by, 9, 9, 2, PRESETS[i]);
			if (Render2D.inside(mx, my, bx, by, 9, 9)) {
				Render2D.roundOutline(g, bx - 1, by - 1, 11, 11, 2.5f, 0.5f, 0xFFFFFFFF);
			}
		}
	}

	/** Scacchiera grigia per vedere la trasparenza. */
	private static void checker(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int cell = 3;
		for (int yy = 0; yy < h; yy += cell) {
			for (int xx = 0; xx < w; xx += cell) {
				boolean dark = ((xx / cell) + (yy / cell)) % 2 == 0;
				g.fill(x + xx, y + yy, x + Math.min(w, xx + cell), y + Math.min(h, yy + cell), dark ? 0xFF6A6F7C : 0xFF9DA2AE);
			}
		}
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (hex.mouseClicked(mx, my, button)) {
			return true;
		}
		if (Render2D.inside(mx, my, swatchX(), y, 12, ROW_H)) {
			open = !open;
			return true;
		}
		if (!open) {
			return false;
		}
		int ay = areaY();
		if (Render2D.inside(mx, my, svX(), ay, svW(), AREA_H)) {
			dragTarget = 1;
		} else if (Render2D.inside(mx, my, hueX() - 1, ay, 10, AREA_H)) {
			dragTarget = 2;
		} else if (Render2D.inside(mx, my, alphaX() - 1, ay, 10, AREA_H)) {
			dragTarget = 3;
		} else {
			int px = presetsX();
			for (int i = 0; i < PRESETS.length; i++) {
				if (Render2D.inside(mx, my, px + (i % 4) * 11, ay + (i / 4) * 11, 9, 9)) {
					setting.set(PRESETS[i]);
					syncFromSetting();
					return true;
				}
			}
			return hovered(mx, my);
		}
		mouseDragged(mx, my, button);
		return true;
	}

	@Override
	public void mouseDragged(double mx, double my, int button) {
		int ay = areaY();
		float fy = (float) Math.clamp((my - ay) / AREA_H, 0, 1);
		switch (dragTarget) {
			case 1 -> {
				sat = (float) Math.clamp((mx - svX()) / (svW() - 1), 0, 1);
				val = 1 - fy;
				applyHsv();
			}
			case 2 -> {
				hue = Math.min(fy, 0.999f);
				applyHsv();
			}
			case 3 -> {
				setting.set(Colors.withAlpha(setting.argb(), Math.round((1 - fy) * 255)));
				hex.setValue(ColorSetting.toHex(setting.argb()));
			}
			default -> {
			}
		}
	}

	@Override
	public void mouseReleased(double mx, double my, int button) {
		dragTarget = 0;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		return hex.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		return hex.charTyped(event);
	}
}
