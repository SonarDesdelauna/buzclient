package dev.buzclient.module.hud;

import dev.buzclient.BuzClient;
import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.hud.TextHudModule;
import dev.buzclient.core.setting.NumberSetting;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

/**
 * Distanza (occhio → hitbox) dell'ultimo colpo inflitto. Solo visualizzazione: non cambia la reach
 * e non invia nulla al server.
 */
public final class ReachModule extends TextHudModule {
	private final NumberSetting keepSeconds;

	public ReachModule() {
		super("reach", false, new HudPosition(HudAnchor.BOTTOM_CENTER, 0.09f, -0.2f));
		this.keepSeconds = add(new NumberSetting("keep_seconds", "buzclient.setting.keep_seconds", 3, 1, 10, 1));
	}

	@Override
	protected long refreshMs() {
		return 50;
	}

	@Override
	protected void collect(Minecraft mc, boolean editing, List<String> out) {
		double reach = BuzClient.get().stats().combat().reach(Util.getMillis(), (long) (keepSeconds.get() * 1000));
		if (editing && reach < 0) {
			reach = 2.87;
		}
		out.add(reach < 0 ? tr("buzclient.hud.no_hits") : tr("buzclient.hud.reach", String.format(Locale.ROOT, "%.2f", reach)));
	}
}
