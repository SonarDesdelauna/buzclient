package dev.buzclient.module.hud;

import dev.buzclient.BuzClient;
import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudModule;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.ColorSetting;
import dev.buzclient.core.setting.NumberSetting;
import dev.buzclient.core.stats.ClickTracker;
import dev.buzclient.render.Colors;
import dev.buzclient.render.Render2D;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/** Tasti WASD, mouse (con CPS) e barra spaziatrice, con animazione alla pressione. */
public final class KeystrokesModule extends HudModule {
	private static final int GAP = 2;
	private static final int SPACE_HEIGHT = 10;

	private final NumberSetting keySize;
	private final BoolSetting showMouse;
	private final BoolSetting showCps;
	private final BoolSetting showSpace;
	private final BoolSetting rounded;
	private final NumberSetting fadeMs;
	private final ColorSetting keyColor;
	private final ColorSetting pressedColor;
	private final ColorSetting pressedTextColor;

	/** Avanzamento dell'animazione per W, A, S, D, LMB, RMB, spazio (0 = rilasciato, 1 = premuto). */
	private final float[] progress = new float[7];
	private long lastFrame;

	public KeystrokesModule() {
		super("keystrokes", true, new HudPosition(HudAnchor.MIDDLE_LEFT, 0.005f, 0.12f), false);
		this.keySize = add(new NumberSetting("key_size", "buzclient.setting.key_size", 20, 14, 32, 1));
		this.showMouse = add(new BoolSetting("show_mouse", "buzclient.setting.show_mouse", true));
		this.showCps = add(new BoolSetting("show_cps", "buzclient.setting.show_cps", true));
		this.showSpace = add(new BoolSetting("show_space", "buzclient.setting.show_space", true));
		this.rounded = add(new BoolSetting("rounded", "buzclient.setting.rounded", true));
		this.fadeMs = add(new NumberSetting("fade_ms", "buzclient.setting.fade_ms", 80, 0, 300, 10));
		this.keyColor = add(new ColorSetting("key_color", "buzclient.setting.key_color", 0x8C14161E));
		this.pressedColor = add(new ColorSetting("pressed_color", "buzclient.setting.pressed_color", 0xE6FFFFFF));
		this.pressedTextColor = add(new ColorSetting("pressed_text_color", "buzclient.setting.pressed_text_color", 0xFF14161E));
	}

	private int size() {
		return (int) Math.round(keySize.get());
	}

	@Override
	public int contentWidth(Minecraft mc) {
		return size() * 3 + GAP * 2;
	}

	@Override
	public int contentHeight(Minecraft mc) {
		int s = size();
		int h = s * 2 + GAP;
		if (showMouse.get()) {
			h += GAP + s;
		}
		if (showSpace.get()) {
			h += GAP + SPACE_HEIGHT;
		}
		return h;
	}

	private void animate(Minecraft mc) {
		long now = Util.getMillis();
		float dt = lastFrame == 0 ? 0 : Math.min(now - lastFrame, 100);
		lastFrame = now;
		float speed = fadeMs.get() <= 0 ? 1f : (float) (dt / fadeMs.get());
		var o = mc.options;
		KeyMapping[] keys = {o.keyUp, o.keyLeft, o.keyDown, o.keyRight, o.keyAttack, o.keyUse, o.keyJump};
		for (int i = 0; i < keys.length; i++) {
			float target = keys[i].isDown() ? 1f : 0f;
			if (speed >= 1f) {
				progress[i] = target;
			} else if (progress[i] < target) {
				progress[i] = Math.min(target, progress[i] + speed);
			} else {
				progress[i] = Math.max(target, progress[i] - speed);
			}
		}
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
		animate(mc);
		var o = mc.options;
		int s = size();
		key(g, mc, label(o.keyUp), null, s + GAP, 0, s, s, progress[0]);
		int y = s + GAP;
		key(g, mc, label(o.keyLeft), null, 0, y, s, s, progress[1]);
		key(g, mc, label(o.keyDown), null, s + GAP, y, s, s, progress[2]);
		key(g, mc, label(o.keyRight), null, (s + GAP) * 2, y, s, s, progress[3]);
		y += s + GAP;
		int full = contentWidth(mc);
		if (showMouse.get()) {
			int half = (full - GAP) / 2;
			String lCps = null;
			String rCps = null;
			if (showCps.get()) {
				ClickTracker clicks = BuzClient.get().stats().clicks();
				long now = Util.getMillis();
				lCps = clicks.cps(ClickTracker.LEFT, now) + " CPS";
				rCps = clicks.cps(ClickTracker.RIGHT, now) + " CPS";
			}
			key(g, mc, "LMB", lCps, 0, y, half, s, progress[4]);
			key(g, mc, "RMB", rCps, half + GAP, y, full - half - GAP, s, progress[5]);
			y += s + GAP;
		}
		if (showSpace.get()) {
			drawBox(g, 0, y, full, SPACE_HEIGHT, progress[6]);
			int bar = Colors.lerp(textColor.argb(), pressedTextColor.argb(), progress[6]);
			int lineW = full / 3;
			g.fill((full - lineW) / 2, y + SPACE_HEIGHT / 2 - 1, (full + lineW) / 2, y + SPACE_HEIGHT / 2, bar);
		}
	}

	private static String label(KeyMapping key) {
		String s = key.getTranslatedKeyMessage().getString();
		return s.length() > 3 ? s.substring(0, 3) : s;
	}

	private void drawBox(GuiGraphicsExtractor g, int x, int y, int w, int h, float p) {
		int color = Colors.lerp(keyColor.argb(), pressedColor.argb(), p);
		if (rounded.get()) {
			Render2D.roundRect(g, x, y, w, h, 3, color);
		} else {
			g.fill(x, y, x + w, y + h, color);
		}
	}

	private void key(GuiGraphicsExtractor g, Minecraft mc, String label, String sub, int x, int y, int w, int h, float p) {
		drawBox(g, x, y, w, h, p);
		int color = Colors.lerp(textColor.argb(), pressedTextColor.argb(), p);
		boolean sh = shadow.get() && p < 0.5f;
		if (sub == null) {
			int tw = font().width(label);
			g.text(font(), label, x + (w - tw) / 2, y + (h - 8) / 2, color, sh);
		} else {
			int tw = font().width(label);
			g.text(font(), label, x + (w - tw) / 2, y + h / 2 - 8, color, sh);
			float sw = font().width(sub) * 0.5f;
			Render2D.text(g, font(), sub, x + (w - sw) / 2f, y + h / 2f + 1.5f, 0.5f, color, sh);
		}
	}
}
