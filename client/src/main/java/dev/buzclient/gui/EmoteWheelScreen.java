package dev.buzclient.gui;

import dev.buzclient.BuzClient;
import dev.buzclient.cosmetic.Emote;
import dev.buzclient.cosmetic.Wardrobe;
import dev.buzclient.render.Anim;
import dev.buzclient.render.Colors;
import dev.buzclient.render.MouseButtons;
import dev.buzclient.render.Render2D;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Ruota dei balletti: si tiene premuto il tasto e si rilascia su quello voluto, oppure si clicca. */
public final class EmoteWheelScreen extends Screen {
	private static final long HOLD_MS = 220;

	private final Font font = Theme.font();
	private final KeyMapping key;
	private final long openedAt = System.currentTimeMillis();
	private final Anim open = new Anim(0, 16);
	private final ButtonFx.Group fx = new ButtonFx.Group();

	public EmoteWheelScreen(KeyMapping key) {
		super(Component.translatable("buzclient.wheel.title"));
		this.key = key;
	}

	private float radius() {
		return Math.min(86, height / 2f - 44);
	}

	/** Spicchio indicato dal mouse, -1 se è al centro. */
	private int hovered(double mx, double my) {
		double dx = mx - width / 2.0;
		double dy = my - height / 2.0;
		if (Math.hypot(dx, dy) < 22) {
			return -1;
		}
		double turn = Math.atan2(dx, -dy) / (Math.PI * 2) + 1;
		return (int) Math.round(turn * Wardrobe.WHEEL) % Wardrobe.WHEEL;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		TitleTheme.drawGlow(g, width / 2f, height / 2f, radius() * 4.4f, radius() * 4.4f, 0xD0080A12);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		float t = Theme.animations() ? Anim.easeOutCubic(open.target(1).get()) : 1;
		float cx = width / 2f;
		float cy = height / 2f;
		int hot = hovered(mx, my);
		Wardrobe w = BuzClient.get().wardrobe();
		for (int i = 0; i < Wardrobe.WHEEL; i++) {
			Emote e = w.wheel(i);
			double a = Math.PI * 2 * i / Wardrobe.WHEEL;
			ButtonFx f = fx.get(i, hot == i && e != null);
			float r = radius() * (0.5f + 0.5f * t) + 5 * f.hover;
			float x = cx + (float) Math.sin(a) * r;
			float y = cy - (float) Math.cos(a) * r;
			float s = (25 + 3 * f.hover - 2 * f.press) * t;
			int color = e == null ? Theme.FAINT : 0xFFB4B4BA;
			Render2D.circle(g, x, y, s + 1.2f, Colors.withAlpha(color, Math.round(90 + 165 * f.hover)));
			Render2D.circle(g, x, y, s, 0xFF111112);
			Render2D.circle(g, x, y, s, Colors.withAlpha(color, Math.round(36 + 60 * f.hover)));
			if (e != null) {
				CollectibleIcons.draw(g, e, x, y, s * 1.6f, 0xFFFFFFFF);
			} else {
				Render2D.roundRect(g, x - 4, y - 0.75f, 8, 1.5f, 0.75f, Theme.FAINT);
				Render2D.roundRect(g, x - 0.75f, y - 4, 1.5f, 8, 0.75f, Theme.FAINT);
			}
		}
		Emote e = hot < 0 ? null : w.wheel(hot);
		if (e != null) {
			String[] words = split(e.displayName(), Math.round(radius() * 1.15f));
			for (int i = 0; i < words.length; i++) {
				Render2D.label(g, font, words[i], cx, cy - (words.length - 1) * 5 + i * 10, 1f, 0f, Theme.TEXT);
			}
		} else {
			Render2D.label(g, font, Component.translatable("buzclient.wheel.title").getString(), cx, cy, 1f, 0f, Theme.MUTED);
		}
		Render2D.label(g, font, Component.translatable("buzclient.wheel.hint").getString(), cx, Math.min(height - 8, cy + radius() + 38), 1f, 0f, Theme.MUTED);
	}

	/** Nome su una o due righe. */
	private String[] split(String name, int max) {
		int space = name.lastIndexOf(' ');
		if (font.width(name) <= max || space < 0) {
			return new String[] {name};
		}
		return new String[] {Render2D.ellipsize(font, name.substring(0, space), max), name.substring(space + 1)};
	}

	private void play(int slot) {
		Emote e = slot < 0 || slot >= Wardrobe.WHEEL ? null : BuzClient.get().wardrobe().wheel(slot);
		minecraft.gui.setScreen(null);
		if (e != null) {
			BuzClient.get().emotes().play(e);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (MouseButtons.fromInput(e.button()) == 0) {
			play(hovered(e.x(), e.y()));
			return true;
		}
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (key.matches(e)) {
			// premuto di nuovo a ruota già aperta: chiude (la ripetizione automatica arriva entro la pressione lunga)
			if (released) {
				onClose();
			}
			return true;
		}
		return super.keyPressed(e);
	}

	private boolean released;

	@Override
	public boolean keyReleased(KeyEvent e) {
		if (key.matches(e) && !released) {
			released = true;
			int slot = hovered(mouseX(), mouseY());
			if (System.currentTimeMillis() - openedAt > HOLD_MS && slot >= 0) {
				play(slot);
			}
			return true;
		}
		return super.keyReleased(e);
	}

	private double mouseX() {
		return minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
	}

	private double mouseY() {
		return minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
