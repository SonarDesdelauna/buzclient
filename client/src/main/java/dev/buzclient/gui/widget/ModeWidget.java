package dev.buzclient.gui.widget;

import dev.buzclient.core.setting.ModeSetting;
import dev.buzclient.gui.Theme;
import dev.buzclient.render.Render2D;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Selettore "‹ VALORE ›" per {@link ModeSetting}. La traduzione di ogni modalità è {@code <nameKey>.<modalità>}. */
public final class ModeWidget extends Widget {
	private static final int SELECTOR_W = 96;
	private final ModeSetting setting;
	private final String label;

	public ModeWidget(ModeSetting setting) {
		this.setting = setting;
		this.label = Component.translatable(setting.nameKey()).getString();
	}

	@Override
	public int height() {
		return 14;
	}

	private int selX() {
		return x + w - SELECTOR_W;
	}

	private final dev.buzclient.gui.ButtonFx leftFx = new dev.buzclient.gui.ButtonFx();
	private final dev.buzclient.gui.ButtonFx rightFx = new dev.buzclient.gui.ButtonFx();

	@Override
	public void render(GuiGraphicsExtractor g, int mx, int my) {
		g.text(font(), Render2D.ellipsize(font(), label, w - SELECTOR_W - 6), x, y + 3, Theme.TEXT, false);
		int sx = selX();
		boolean leftHot = Render2D.inside(mx, my, sx, y, 12, height());
		boolean rightHot = Render2D.inside(mx, my, sx + SELECTOR_W - 12, y, 12, height());
		dev.buzclient.gui.UiIcons.draw(g, dev.buzclient.gui.UiIcons.LEFT, sx + 6 - 1.5f * leftFx.update(leftHot).hover, y + 7, 8,
				dev.buzclient.render.Colors.lerp(Theme.MUTED, Theme.accent(), leftFx.hover), leftFx.iconScale(), 0f);
		dev.buzclient.gui.UiIcons.draw(g, dev.buzclient.gui.UiIcons.RIGHT, sx + SELECTOR_W - 6 + 1.5f * rightFx.update(rightHot).hover, y + 7, 8,
				dev.buzclient.render.Colors.lerp(Theme.MUTED, Theme.accent(), rightFx.hover), rightFx.iconScale(), 0f);
		String value = Component.translatable(setting.nameKey() + "." + setting.get()).getString();
		value = Render2D.ellipsize(font(), value, SELECTOR_W - 22);
		Render2D.label(g, font(), value, sx + SELECTOR_W / 2f, y + 7, 1f, 0f, Theme.TEXT);
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (button != 0 || !Render2D.inside(mx, my, selX(), y, SELECTOR_W, height())) {
			return false;
		}
		List<String> modes = setting.modes();
		int i = modes.indexOf(setting.get());
		boolean left = mx < selX() + SELECTOR_W / 2.0;
		setting.set(modes.get(Math.floorMod(i + (left ? -1 : 1), modes.size())));
		return true;
	}
}
