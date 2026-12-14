package dev.buzclient.legacy.ui;

import dev.buzclient.legacy.BuzLegacy;
import dev.buzclient.legacy.Config;
import dev.buzclient.legacy.Lang;
import dev.buzclient.legacy.Pvp;
import dev.buzclient.legacy.hud.Hud;
import dev.buzclient.legacy.hud.HudEditorScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Mouse;

/** Il menu delle mod BuzClient per la 1.8.9 (Shift destro), con le card come nelle versioni nuove. */
public final class BuzMenuScreen extends Screen {
	private static final int[] HIT_COLORS = {0x4DFF0000, 0x66FFFFFF, 0x6600A0FF, 0x6633FF55, 0x66B040FF, 0x00000000};
	private static final String[] HIT_NAMES = {"red", "white", "blue", "green", "purple", "off"};
	private static final int[] CROSS_COLORS = {0xFFFFFFFF, 0xFF55FF55, 0xFFFF5555, 0xFF55FFFF, 0xFFFFFF55};
	private static final String[] CROSS_COLOR_NAMES = {"white", "green", "red", "aqua", "yellow"};
	private static final int[] PARTICLES = {0, 1, 2, 4};
	private static final int[] DISTANCES = {0, 32, 48, 64, 96};
	private static final int CARD_W = 128;
	private static final int CARD_H = 34;
	private static final int GAP = 6;

	/** Una card: un interruttore (valore null) o un'opzione a scelta che cambia a ogni clic. */
	private record Card(String name, Supplier<Boolean> on, Supplier<String> value, Consumer<Integer> click) {
	}

	private final List<Card> cards = new ArrayList<>();
	private String fpsMessage;
	private float scroll;
	private int left;
	private int top;
	private int columns;
	private int viewHeight;

	public BuzMenuScreen() {
		Config c = BuzLegacy.config();
		toggle(Lang.get("buzclient.pvp.fullbright"), () -> c.fullbright, () -> c.fullbright = !c.fullbright);
		toggle(Lang.get("buzclient.pvp.animations"), () -> c.animations17, () -> c.animations17 = !c.animations17);
		cards.add(new Card(Lang.get("buzclient.pvp.hit_color"), null, () -> color(HIT_NAMES[indexOf(HIT_COLORS, c.hitColor)]), d -> c.hitColor = step(HIT_COLORS, c.hitColor, d)));
		cards.add(new Card(Lang.get("buzclient.pvp.crosshair"), null, () -> Lang.get("buzclient.pvp.crosshair." + c.crosshair), d -> c.crosshair = Math.floorMod(c.crosshair + d, 5)));
		cards.add(new Card(Lang.get("buzclient.pvp.crosshair_color"), null, () -> color(CROSS_COLOR_NAMES[indexOf(CROSS_COLORS, c.crosshairColor)]), d -> c.crosshairColor = step(CROSS_COLORS, c.crosshairColor, d)));
		cards.add(new Card(Lang.get("buzclient.pvp.particles"), null, () -> c.hitParticles == 0 ? Lang.get("buzclient.pvp.none") : "x" + c.hitParticles, d -> c.hitParticles = step(PARTICLES, c.hitParticles, d)));
		cards.add(new Card(Lang.get("buzclient.pvp.entity_distance"), null,
				() -> c.entityDistance == 0 ? Lang.get("buzclient.pvp.all") : c.entityDistance + " " + Lang.get("buzclient.pvp.blocks"), d -> c.entityDistance = step(DISTANCES, c.entityDistance, d)));
		toggle("Zoom", () -> c.zoomEnabled, () -> c.zoomEnabled = !c.zoomEnabled);
		for (Hud.Element e : Hud.ELEMENTS) {
			Config.Element ce = c.element(e.id);
			if (ce != null) {
				toggle(e.name, () -> ce.enabled, () -> ce.enabled = !ce.enabled);
			}
		}
	}

	private void toggle(String name, Supplier<Boolean> on, Runnable flip) {
		cards.add(new Card(name, on, null, d -> flip.run()));
	}

	private static String color(String name) {
		return Lang.get("buzclient.pvp.color." + name);
	}

	private static int indexOf(int[] values, int v) {
		for (int i = 0; i < values.length; i++) {
			if (values[i] == v) {
				return i;
			}
		}
		return 0;
	}

	private static int step(int[] values, int v, int d) {
		return values[Math.floorMod(indexOf(values, v) + d, values.length)];
	}

	@Override
	public void init() {
		columns = Math.max(1, Math.min(4, (width - 40 + GAP) / (CARD_W + GAP)));
		left = (width - (columns * (CARD_W + GAP) - GAP)) / 2;
		top = 44;
		viewHeight = height - top - 40;
	}

	private int contentHeight() {
		return (cards.size() + columns - 1) / columns * (CARD_H + GAP);
	}

	@Override
	public void render(int mouseX, int mouseY, float delta) {
		if (client.world == null) {
			Style.background(width, height);
		} else {
			fill(0, 0, width, height, 0xC8000000);
		}
		float max = Math.max(0, contentHeight() - viewHeight);
		scroll = Math.max(0, Math.min(scroll, max));
		textRenderer.drawWithShadow("BuzClient", left, 16, 0xFFFFFFFF);
		textRenderer.draw(Lang.get("buzclient.menu.subtitle"), left, 28, Style.MUTED, false);

		for (int i = 0; i < cards.size(); i++) {
			int[] r = cardRect(i);
			if (r[1] + CARD_H < top || r[1] > top + viewHeight) {
				continue;
			}
			Card card = cards.get(i);
			boolean hover = inside(mouseX, mouseY, r) && mouseY >= top && mouseY < top + viewHeight;
			Style.round(r[0], r[1], CARD_W, CARD_H, hover ? Style.SURFACE_HOVER : Style.SURFACE);
			Style.outline(r[0], r[1], CARD_W, CARD_H, Style.EDGE);
			textRenderer.draw(fit(card.name, CARD_W - 40), r[0] + 8, r[1] + 7, Style.TEXT, false);
			if (card.value == null) {
				boolean on = card.on.get();
				textRenderer.draw(Lang.get(on ? "options.on" : "options.off"), r[0] + 8, r[1] + 20, on ? Style.ON : Style.MUTED, false);
				// interruttore a pillola
				int px = r[0] + CARD_W - 26;
				int py = r[1] + CARD_H / 2 - 5;
				Style.round(px, py, 18, 10, on ? Style.ON : 0x40FFFFFF);
				Style.round(on ? px + 10 : px + 2, py + 2, 6, 6, 0xFFFFFFFF);
			} else {
				textRenderer.draw(fit("< " + card.value.get() + " >", CARD_W - 16), r[0] + 8, r[1] + 20, Style.MUTED, false);
			}
		}
		// bordi sfumati dell'area che scorre
		if (scroll > 0) {
			fillGradient(0, top - 2, width, top + 8, 0x60000000, 0x00000000);
		}
		int by = height - 30;
		int bw = Math.min(150, (width - 40) / 3 - 4);
		int bx = width / 2 - (bw * 3 + 8) / 2;
		Style.button(client, bx, by, bw, 20, Lang.get("buzclient.key.hud"), insideButton(mouseX, mouseY, bx, by, bw), true);
		Style.button(client, bx + bw + 4, by, bw, 20, fpsMessage != null ? fpsMessage : Lang.get("buzclient.menu.fps"), insideButton(mouseX, mouseY, bx + bw + 4, by, bw), true);
		Style.button(client, bx + 2 * (bw + 4), by, bw, 20, Lang.get("gui.done"), insideButton(mouseX, mouseY, bx + 2 * (bw + 4), by, bw), true);
		if (fpsMessage != null && insideButton(mouseX, mouseY, bx + bw + 4, by, bw)) {
			renderTooltip(Lang.get("buzclient.pvp.fps_done"), mouseX, mouseY);
		}
	}

	private String fit(String s, int w) {
		while (s.length() > 1 && textRenderer.getStringWidth(s) > w) {
			s = s.substring(0, s.length() - 1);
		}
		return s;
	}

	private int[] cardRect(int i) {
		int x = left + i % columns * (CARD_W + GAP);
		int y = top + i / columns * (CARD_H + GAP) - Math.round(scroll);
		return new int[] {x, y};
	}

	private static boolean inside(int mx, int my, int[] r) {
		return mx >= r[0] && my >= r[1] && mx < r[0] + CARD_W && my < r[1] + CARD_H;
	}

	private static boolean insideButton(int mx, int my, int x, int y, int w) {
		return mx >= x && my >= y && mx < x + w && my < y + 20;
	}

	@Override
	protected void mouseClicked(int mouseX, int mouseY, int button) {
		int by = height - 30;
		int bw = Math.min(150, (width - 40) / 3 - 4);
		int bx = width / 2 - (bw * 3 + 8) / 2;
		if (button == 0 && insideButton(mouseX, mouseY, bx, by, bw)) {
			client.setScreen(new HudEditorScreen());
			return;
		}
		if (button == 0 && insideButton(mouseX, mouseY, bx + bw + 4, by, bw)) {
			Pvp.applyFpsSettings(client);
			fpsMessage = Lang.get("buzclient.menu.fps_applied");
			return;
		}
		if (button == 0 && insideButton(mouseX, mouseY, bx + 2 * (bw + 4), by, bw)) {
			client.setScreen(null);
			return;
		}
		if (mouseY < top || mouseY >= top + viewHeight) {
			return;
		}
		for (int i = 0; i < cards.size(); i++) {
			if (inside(mouseX, mouseY, cardRect(i))) {
				cards.get(i).click.accept(button == 1 ? -1 : 1);
				BuzLegacy.config().save();
				client.getSoundManager().play(net.minecraft.client.sound.PositionedSoundInstance.master(new net.minecraft.util.Identifier("gui.button.press"), 1.0F));
				return;
			}
		}
	}

	@Override
	public void handleMouse() {
		super.handleMouse();
		int wheel = Mouse.getEventDWheel();
		if (wheel != 0) {
			scroll -= Math.signum(wheel) * (CARD_H + GAP) / 2f;
		}
	}

	@Override
	public boolean shouldPauseGame() {
		return false;
	}

	@Override
	public void removed() {
		BuzLegacy.config().save();
	}
}
