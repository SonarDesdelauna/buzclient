package dev.buzclient.module.hud;

import dev.buzclient.BuzClient;
import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.hud.TextHudModule;
import dev.buzclient.core.setting.ModeSetting;
import dev.buzclient.core.stats.FrameStats;
import java.util.List;
import net.minecraft.client.Minecraft;

/** FPS correnti e, a scelta, minimo / media / 1% low degli ultimi 5 secondi. */
public final class FpsModule extends TextHudModule {
	private final ModeSetting display;

	public FpsModule() {
		super("fps", true, new HudPosition(HudAnchor.TOP_LEFT, 0.005f, 0.09f));
		this.display = add(new ModeSetting("display", "buzclient.setting.fps_display", "simple",
				List.of("simple", "compact", "detailed")));
	}

	@Override
	protected long refreshMs() {
		return 250;
	}

	@Override
	protected void collect(Minecraft mc, boolean editing, List<String> out) {
		int fps = mc.getFps();
		switch (display.get()) {
			case "compact" -> {
				FrameStats.Result r = BuzClient.get().stats().frames().compute();
				out.add(fps + " FPS  (1% " + r.low1() + ")");
			}
			case "detailed" -> {
				FrameStats.Result r = BuzClient.get().stats().frames().compute();
				out.add(fps + " FPS");
				out.add(tr("buzclient.hud.fps_stats", r.min(), r.avg(), r.low1()));
			}
			default -> out.add(fps + " FPS");
		}
	}
}
