package dev.buzclient.module.hud;

import dev.buzclient.BuzClient;
import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.hud.TextHudModule;
import dev.buzclient.core.setting.ModeSetting;
import dev.buzclient.core.stats.ClickTracker;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

/** Clic al secondo del tasto sinistro e/o destro (finestra mobile di 1 s). */
public final class CpsModule extends TextHudModule {
	private final ModeSetting buttons;

	public CpsModule() {
		super("cps", false, new HudPosition(HudAnchor.TOP_LEFT, 0.005f, 0.31f));
		this.buttons = add(new ModeSetting("buttons", "buzclient.setting.cps_buttons", "both", List.of("both", "left", "right")));
	}

	@Override
	protected long refreshMs() {
		return 50;
	}

	@Override
	protected void collect(Minecraft mc, boolean editing, List<String> out) {
		ClickTracker clicks = BuzClient.get().stats().clicks();
		long now = Util.getMillis();
		int left = clicks.cps(ClickTracker.LEFT, now);
		int right = clicks.cps(ClickTracker.RIGHT, now);
		out.add(switch (buttons.get()) {
			case "left" -> left + " CPS";
			case "right" -> right + " CPS";
			default -> left + " | " + right + " CPS";
		});
	}
}
