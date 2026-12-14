package dev.buzclient.legacy;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

/** Opzioni PvP e prestazioni della 1.8.9: ogni pulsante cambia valore a ogni clic. */
public final class PvpSettingsScreen extends Screen {
	private static final int[] HIT_COLORS = {0x4DFF0000, 0x66FFFFFF, 0x6600A0FF, 0x6633FF55, 0x66B040FF, 0x00000000};
	private static final String[] HIT_NAMES = {"red", "white", "blue", "green", "purple", "off"};
	private static final int[] CROSS_COLORS = {0xFFFFFFFF, 0xFF55FF55, 0xFFFF5555, 0xFF55FFFF, 0xFFFFFF55};
	private static final String[] CROSS_COLOR_NAMES = {"white", "green", "red", "aqua", "yellow"};
	private static final int[] PARTICLES = {0, 1, 2, 4};
	private static final int[] DISTANCES = {0, 32, 48, 64, 96};
	private static final int FPS = 100;
	private static final int DONE = 101;

	private final Screen parent;

	public PvpSettingsScreen(Screen parent) {
		this.parent = parent;
	}

	@Override
	public void init() {
		buttons.clear();
		Config c = BuzLegacy.config();
		int x = width / 2 - 155;
		int y = height / 6;
		String[] labels = {
				onOff("fullbright", c.fullbright),
				onOff("animations", c.animations17),
				Lang.get("buzclient.pvp.hit_color") + ": " + Lang.get("buzclient.pvp.color." + HIT_NAMES[indexOf(HIT_COLORS, c.hitColor)]),
				Lang.get("buzclient.pvp.crosshair") + ": " + Lang.get("buzclient.pvp.crosshair." + c.crosshair),
				Lang.get("buzclient.pvp.crosshair_color") + ": " + Lang.get("buzclient.pvp.color." + CROSS_COLOR_NAMES[indexOf(CROSS_COLORS, c.crosshairColor)]),
				Lang.get("buzclient.pvp.particles") + ": " + (c.hitParticles == 0 ? Lang.get("buzclient.pvp.none") : "x" + c.hitParticles),
				Lang.get("buzclient.pvp.entity_distance") + ": " + (c.entityDistance == 0 ? Lang.get("buzclient.pvp.all") : c.entityDistance + " " + Lang.get("buzclient.pvp.blocks")),
		};
		for (int i = 0; i < labels.length; i++) {
			buttons.add(new ButtonWidget(i, x + (i % 2) * 160, y + (i / 2) * 24, 150, 20, labels[i]));
		}
		int rows = (labels.length + 1) / 2;
		buttons.add(new ButtonWidget(FPS, width / 2 - 155, y + rows * 24 + 12, 310, 20, Lang.get("buzclient.pvp.fps_settings")));
		buttons.add(new ButtonWidget(DONE, width / 2 - 100, height - 28, 200, 20, Lang.get("gui.done")));
	}

	private static String onOff(String key, boolean on) {
		return Lang.get("buzclient.pvp." + key) + ": " + Lang.get(on ? "options.on" : "options.off");
	}

	private static int indexOf(int[] values, int v) {
		for (int i = 0; i < values.length; i++) {
			if (values[i] == v) {
				return i;
			}
		}
		return 0;
	}

	private static int next(int[] values, int v) {
		return values[(indexOf(values, v) + 1) % values.length];
	}

	@Override
	protected void buttonClicked(ButtonWidget b) {
		Config c = BuzLegacy.config();
		switch (b.id) {
			case 0 -> c.fullbright = !c.fullbright;
			case 1 -> c.animations17 = !c.animations17;
			case 2 -> c.hitColor = next(HIT_COLORS, c.hitColor);
			case 3 -> c.crosshair = (c.crosshair + 1) % 5;
			case 4 -> c.crosshairColor = next(CROSS_COLORS, c.crosshairColor);
			case 5 -> c.hitParticles = next(PARTICLES, c.hitParticles);
			case 6 -> c.entityDistance = next(DISTANCES, c.entityDistance);
			case FPS -> {
				Pvp.applyFpsSettings(client);
				b.message = Lang.get("buzclient.pvp.fps_done");
				return;
			}
			case DONE -> {
				client.setScreen(parent);
				return;
			}
			default -> {
			}
		}
		c.save();
		init();
	}

	@Override
	public void render(int mouseX, int mouseY, float tickDelta) {
		renderBackground();
		drawCenteredString(textRenderer, Lang.get("buzclient.pvp.title"), width / 2, 15, 0xFFFFFF);
		super.render(mouseX, mouseY, tickDelta);
	}

	@Override
	public void removed() {
		BuzLegacy.config().save();
	}
}
