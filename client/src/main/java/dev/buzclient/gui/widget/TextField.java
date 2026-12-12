package dev.buzclient.gui.widget;

import dev.buzclient.gui.Theme;
import dev.buzclient.render.Render2D;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Campo di testo minimale (una riga) con segnaposto, filtro caratteri e callback a ogni modifica. */
public final class TextField extends Widget {
	private static final int KEY_BACKSPACE = com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE;
	private static final int KEY_ENTER = com.mojang.blaze3d.platform.InputConstants.KEY_RETURN;
	private static final int KEY_KP_ENTER = com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER;
	private static final int KEY_ESCAPE = com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;

	private String placeholder;
	private final int maxLength;
	private Predicate<Character> filter = c -> true;
	private Consumer<String> onChange = s -> { };
	private Consumer<String> onSubmit = s -> { };
	private String value = "";
	private boolean focused;
	private int heightPx = 14;

	public TextField(String placeholderKey, int maxLength) {
		this.placeholder = placeholderKey == null ? "" : Component.translatable(placeholderKey).getString();
		this.maxLength = maxLength;
	}

	public TextField filter(Predicate<Character> f) {
		this.filter = f;
		return this;
	}

	public TextField onChange(Consumer<String> c) {
		this.onChange = c;
		return this;
	}

	public TextField onSubmit(Consumer<String> c) {
		this.onSubmit = c;
		return this;
	}

	public TextField height(int h) {
		this.heightPx = h;
		return this;
	}

	/** Cambia il testo grigio mostrato quando il campo è vuoto. */
	public void setPlaceholder(String text) {
		placeholder = text == null ? "" : text;
	}

	public String value() {
		return value;
	}

	public void setValue(String v) {
		value = v.length() > maxLength ? v.substring(0, maxLength) : v;
	}

	public boolean focused() {
		return focused;
	}

	public void setFocused(boolean f) {
		if (focused == f) {
			return;
		}
		focused = f;
		// con SDL (26.x) i caratteri arrivano solo se l'input di testo è attivo; con GLFW (1.21) arrivano sempre
		//? if >=26.1 {
		var tim = net.minecraft.client.Minecraft.getInstance().textInputManager();
		if (f) {
			tim.startTextInput(this);
		} else {
			tim.stopTextInput(this);
		}
		//?}
	}

	@Override
	public int height() {
		return heightPx;
	}

	@Override
	public boolean capturesKeyboard() {
		return focused;
	}

	@Override
	public void render(GuiGraphicsExtractor g, int mx, int my) {
		int bg = focused ? Theme.SURFACE_ACTIVE : hovered(mx, my) ? Theme.SURFACE_HOVER : Theme.SURFACE;
		Render2D.roundRect(g, x, y, w, heightPx, 3, bg);
		if (focused) {
			Render2D.roundOutline(g, x, y, w, heightPx, 3, 0.5f, Theme.accent());
		}
		int ty = y + (heightPx - 8) / 2;
		if (value.isEmpty() && !focused) {
			g.text(font(), Render2D.ellipsize(font(), placeholder, w - 8), x + 4, ty, Theme.FAINT, false);
			return;
		}
		String shown = value;
		while (font().width(shown) > w - 10 && !shown.isEmpty()) {
			shown = shown.substring(1);
		}
		g.text(font(), shown, x + 4, ty, Theme.TEXT, false);
		if (focused && (System.currentTimeMillis() / 500) % 2 == 0) {
			int cx = x + 4 + font().width(shown);
			g.fill(cx, ty - 1, cx + 1, ty + 9, Theme.TEXT);
		}
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		setFocused(hovered(mx, my));
		if (focused && button == 1) {
			setValue("");
			onChange.accept(value);
		}
		return focused;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (!focused) {
			return false;
		}
		int key = e.key();
		if (key == KEY_BACKSPACE && !value.isEmpty()) {
			value = e.hasControlDown() ? "" : value.substring(0, value.offsetByCodePoints(value.length(), -1));
			onChange.accept(value);
		} else if (key == KEY_ENTER || key == KEY_KP_ENTER) {
			onSubmit.accept(value);
			setFocused(false);
		} else if (key == KEY_ESCAPE) {
			setFocused(false);
		} else if (e.isPaste()) {
			String clip = net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard();
			for (char c : clip.toCharArray()) {
				if (value.length() < maxLength && c >= ' ' && filter.test(c)) {
					value += c;
				}
			}
			onChange.accept(value);
		}
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (!focused) {
			return false;
		}
		String s = e.codepointAsString();
		if (s.length() == 1 && filter.test(s.charAt(0)) && value.length() < maxLength && e.isAllowedChatCharacter()) {
			value += s;
			onChange.accept(value);
		}
		return true;
	}
}
