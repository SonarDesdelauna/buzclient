package dev.buzclient.module.hud;

import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.hud.TextHudModule;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.ModeSetting;
import java.time.LocalTime;
import java.util.List;
import net.minecraft.client.Minecraft;

/** Ora reale (12/24 h) e/o ora del mondo di gioco, con il giorno opzionale. */
public final class ClockModule extends TextHudModule {
	private final ModeSetting show;
	private final BoolSetting hours24;
	private final BoolSetting showDay;

	public ClockModule() {
		super("clock", false, new HudPosition(HudAnchor.TOP_RIGHT, -0.005f, 0.008f));
		this.show = add(new ModeSetting("show", "buzclient.setting.clock_show", "real", List.of("real", "game", "both")));
		this.hours24 = add(new BoolSetting("hours24", "buzclient.setting.hours24", true));
		this.showDay = add(new BoolSetting("show_day", "buzclient.setting.show_day", false));
	}

	@Override
	protected long refreshMs() {
		return 500;
	}

	@Override
	protected void collect(Minecraft mc, boolean editing, List<String> out) {
		boolean real = !"game".equals(show.get());
		boolean game = !"real".equals(show.get());
		if (real) {
			LocalTime t = LocalTime.now();
			out.add(format(t.getHour(), t.getMinute(), hours24.get()));
		}
		if (game) {
			long ticks = mc.level == null ? 6000 : mc.level.getOverworldClockTime();
			int[] hm = gameTime(ticks);
			String s = tr("buzclient.hud.game_time", format(hm[0], hm[1], hours24.get()));
			if (showDay.get()) {
				s += "  " + tr("buzclient.hud.day", ticks / 24000 + 1);
			}
			out.add(s);
		}
	}

	/** Ore e minuti del mondo: il tick 0 corrisponde alle 6:00. */
	static int[] gameTime(long ticks) {
		long dayTicks = Math.floorMod(ticks, 24000L);
		int hour = (int) ((dayTicks / 1000 + 6) % 24);
		int minute = (int) (dayTicks % 1000 * 60 / 1000);
		return new int[] {hour, minute};
	}

	static String format(int hour, int minute, boolean h24) {
		if (h24) {
			return String.format("%02d:%02d", hour, minute);
		}
		int h = hour % 12 == 0 ? 12 : hour % 12;
		return String.format("%d:%02d %s", h, minute, hour < 12 ? "AM" : "PM");
	}
}
