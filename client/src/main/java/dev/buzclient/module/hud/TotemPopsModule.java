package dev.buzclient.module.hud;

import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.hud.TextHudModule;
import dev.buzclient.core.setting.NumberSetting;
import dev.buzclient.core.stats.TotemPopTracker;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

/** Totem consumati dagli altri giocatori (letti dagli eventi pubblici del server), più recenti in alto. */
public final class TotemPopsModule extends TextHudModule {
	private final NumberSetting maxRows;
	private final NumberSetting forgetSec;

	public TotemPopsModule() {
		super("totem_pops", true, new HudPosition(HudAnchor.TOP_RIGHT, -0.005f, 0.25f));
		this.maxRows = add(new NumberSetting("max_rows", "buzclient.setting.max_rows", 5, 1, 10, 1));
		this.forgetSec = add(new NumberSetting("forget_after", "buzclient.setting.forget_after", 60, 10, 600, 10));
	}

	@Override
	protected long refreshMs() {
		return 100;
	}

	@Override
	protected void collect(Minecraft mc, boolean editing, List<String> out) {
		long now = Util.getMillis();
		UUID self = mc.player == null ? null : mc.player.getUUID();
		List<Map.Entry<UUID, TotemPopTracker.Pops>> list = TotemPopTracker.snapshot().entrySet().stream()
				.filter(e -> !e.getKey().equals(self) && now - e.getValue().lastMs() < forgetSec.get() * 1000)
				.sorted((a, b) -> Long.compare(b.getValue().lastMs(), a.getValue().lastMs()))
				.limit(Math.round(maxRows.get()))
				.toList();
		for (var e : list) {
			out.add(tr("buzclient.hud.totem_pops", e.getValue().name(), e.getValue().count()));
		}
		if (out.isEmpty() && editing) {
			out.add(tr("buzclient.hud.totem_pops", "Steve", 3));
		}
	}
}
