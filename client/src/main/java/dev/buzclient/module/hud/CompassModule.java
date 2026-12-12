package dev.buzclient.module.hud;

import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudModule;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.ColorSetting;
import dev.buzclient.core.setting.NumberSetting;
import dev.buzclient.render.Colors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Bussola a barra orizzontale: punti cardinali, tacche ogni 15° e direzione in gradi. */
public final class CompassModule extends HudModule {
	private static final String[] LABELS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
	private static final int BAR_HEIGHT = 12;

	private final NumberSetting barWidth;
	private final NumberSetting fov;
	private final BoolSetting showDegrees;
	private final ColorSetting markerColor;

	public CompassModule() {
		super("compass", false, new HudPosition(HudAnchor.TOP_CENTER, 0f, 0.09f));
		this.barWidth = add(new NumberSetting("bar_width", "buzclient.setting.bar_width", 180, 80, 360, 10));
		this.fov = add(new NumberSetting("compass_fov", "buzclient.setting.compass_fov", 180, 90, 360, 15));
		this.showDegrees = add(new BoolSetting("show_degrees", "buzclient.setting.show_degrees", true));
		this.markerColor = add(new ColorSetting("marker_color", "buzclient.setting.marker_color", 0xFFEDEDED));
	}

	@Override
	public int contentWidth(Minecraft mc) {
		return (int) Math.round(barWidth.get());
	}

	@Override
	public int contentHeight(Minecraft mc) {
		return BAR_HEIGHT + (showDegrees.get() ? 10 : 0);
	}

	/** Direzione bussola in gradi (0 = nord, 90 = est) a partire dallo yaw di Minecraft (0 = sud). */
	static float heading(float yaw) {
		return (((yaw + 180f) % 360f) + 360f) % 360f;
	}

	/** Differenza con segno fra due angoli, nell'intervallo [-180, 180). */
	static float delta(float angle, float reference) {
		float d = (angle - reference) % 360f;
		if (d >= 180f) {
			d -= 360f;
		} else if (d < -180f) {
			d += 360f;
		}
		return d;
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
		float heading = mc.player == null ? 0f : heading(mc.player.getYRot());
		int w = contentWidth(mc);
		float half = w / 2f;
		float halfFov = (float) (fov.get() / 2);
		float pxPerDeg = half / halfFov;
		int text = textColor.argb();

		for (int deg = 0; deg < 360; deg += 15) {
			float d = delta(deg, heading);
			if (Math.abs(d) > halfFov) {
				continue;
			}
			int x = Math.round(half + d * pxPerDeg);
			// sbiadisce verso i bordi
			float fade = 1f - Math.abs(d) / halfFov * 0.8f;
			int color = Colors.fade(text, fade);
			if (deg % 45 == 0) {
				String label = LABELS[deg / 45];
				boolean cardinal = deg % 90 == 0;
				int tw = font().width(label);
				int c = cardinal && deg == 0 ? Colors.fade(0xFFFF5555, fade) : color;
				g.text(font(), label, x - tw / 2, 2, c, shadow.get());
			} else {
				g.fill(x, 4, x + 1, BAR_HEIGHT - 4, color);
			}
		}
		int cx = Math.round(half);
		g.fill(cx, 0, cx + 1, BAR_HEIGHT, markerColor.argb());
		if (showDegrees.get()) {
			String s = Math.round(heading) % 360 + "°";
			g.text(font(), s, cx - font().width(s) / 2, BAR_HEIGHT + 1, text, shadow.get());
		}
	}
}
