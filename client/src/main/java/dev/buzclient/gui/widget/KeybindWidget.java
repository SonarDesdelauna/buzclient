package dev.buzclient.gui.widget;

import com.mojang.blaze3d.platform.InputConstants;
import dev.buzclient.core.module.Module;
import dev.buzclient.core.setting.KeySetting;
import dev.buzclient.gui.Theme;
import dev.buzclient.render.Render2D;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Assegna un tasto: quello rapido di un modulo o un'impostazione {@link KeySetting}. Esc annulla, Backspace/Canc rimuove il tasto. */
public final class KeybindWidget extends Widget {
	private static final int BUTTON_W = 80;
	private static final int KEY_ESCAPE = com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
	private static final int KEY_BACKSPACE = com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE;
	private static final int KEY_DELETE = com.mojang.blaze3d.platform.InputConstants.KEY_DELETE;

	private final String labelKey;
	private final IntSupplier getter;
	private final IntConsumer setter;
	private boolean listening;

	/** Tasto che attiva/disattiva il modulo. */
	public KeybindWidget(Module module) {
		this("buzclient.keybind.label", module::toggleKey, module::setToggleKey);
	}

	public KeybindWidget(KeySetting setting) {
		this(setting.nameKey(), setting::get, setting::set);
	}

	private KeybindWidget(String labelKey, IntSupplier getter, IntConsumer setter) {
		this.labelKey = labelKey;
		this.getter = getter;
		this.setter = setter;
	}

	@Override
	public int height() {
		return 14;
	}

	@Override
	public boolean capturesKeyboard() {
		return listening;
	}

	private String keyName() {
		if (listening) {
			return Component.translatable("buzclient.keybind.listening").getString();
		}
		if (getter.getAsInt() == Module.NO_KEY) {
			return Component.translatable("buzclient.keybind.none").getString();
		}
		return InputConstants.Type.KEYBOARD.getOrCreate(getter.getAsInt()).getDisplayName().getString();
	}

	private final dev.buzclient.gui.ButtonFx fx = new dev.buzclient.gui.ButtonFx();

	@Override
	public void render(GuiGraphicsExtractor g, int mx, int my) {
		g.text(font(), Component.translatable(labelKey).getString(), x, y + 3, Theme.TEXT, false);
		int bx = x + w - BUTTON_W;
		boolean hot = Render2D.inside(mx, my, bx, y, BUTTON_W, height());
		fx.update(hot, listening);
		fx.box(g, bx, y, BUTTON_W, height(), 3,
				dev.buzclient.render.Colors.lerp(dev.buzclient.render.Colors.lerp(Theme.SURFACE, Theme.SURFACE_HOVER, fx.hover), Theme.SURFACE_ACTIVE, fx.active),
				dev.buzclient.render.Colors.lerp(Theme.EDGE, Theme.accent(), Math.max(fx.active, fx.hover * 0.6f)));
		String name = Render2D.ellipsize(font(), keyName().toUpperCase(), BUTTON_W - 8);
		Render2D.label(g, font(), name, bx + BUTTON_W / 2f, y + height() / 2f, 1f, 0f, listening ? Theme.accent() : Theme.TEXT);
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		int bx = x + w - BUTTON_W;
		boolean inside = Render2D.inside(mx, my, bx, y, BUTTON_W, height());
		if (inside && button == 1) {
			setter.accept(Module.NO_KEY);
			listening = false;
			return true;
		}
		listening = inside && button == 0 && !listening;
		return inside;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (!listening) {
			return false;
		}
		int key = e.key();
		if (key == KEY_BACKSPACE || key == KEY_DELETE) {
			setter.accept(Module.NO_KEY);
		} else if (key != KEY_ESCAPE) {
			setter.accept(key);
		}
		listening = false;
		return true;
	}
}
