package dev.buzclient.module.hud;

import dev.buzclient.BuzClient;
import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.hud.TextHudModule;
import dev.buzclient.core.setting.BoolSetting;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;

/** Velocità del giocatore in blocchi al secondo. */
public final class SpeedModule extends TextHudModule {
	private final BoolSetting vertical;

	public SpeedModule() {
		super("speed", false, new HudPosition(HudAnchor.TOP_LEFT, 0.005f, 0.46f));
		this.vertical = add(new BoolSetting("include_vertical", "buzclient.setting.include_vertical", false));
	}

	@Override
	protected void collect(Minecraft mc, boolean editing, List<String> out) {
		double v = vertical.get() ? BuzClient.get().stats().speed3d() : BuzClient.get().stats().horizontalSpeed();
		if (editing && mc.player == null) {
			v = 5.61;
		}
		out.add(tr("buzclient.hud.speed", String.format(Locale.ROOT, "%.2f", v)));
	}
}
