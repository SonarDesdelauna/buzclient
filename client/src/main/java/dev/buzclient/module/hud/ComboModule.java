package dev.buzclient.module.hud;

import dev.buzclient.BuzClient;
import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.hud.TextHudModule;
import dev.buzclient.core.setting.BoolSetting;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

/** Colpi consecutivi inflitti senza subire danno. Solo visualizzazione, calcolata lato client. */
public final class ComboModule extends TextHudModule {
	private final BoolSetting hideWhenZero;

	public ComboModule() {
		super("combo", false, new HudPosition(HudAnchor.BOTTOM_CENTER, -0.09f, -0.2f));
		this.hideWhenZero = add(new BoolSetting("hide_zero", "buzclient.setting.hide_zero", false));
	}

	@Override
	protected long refreshMs() {
		return 50;
	}

	@Override
	protected void collect(Minecraft mc, boolean editing, List<String> out) {
		int combo = BuzClient.get().stats().combat().combo(Util.getMillis());
		if (editing && combo == 0) {
			combo = 3;
		}
		if (combo > 0) {
			out.add(tr("buzclient.hud.combo", combo));
		} else if (!hideWhenZero.get()) {
			out.add(tr("buzclient.hud.no_combo"));
		}
	}
}
