package dev.buzclient.module.hud;

import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.hud.TextHudModule;
import dev.buzclient.core.setting.ModeSetting;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;

/** Memoria RAM usata da Java rispetto al massimo assegnato. */
public final class MemoryModule extends TextHudModule {
	private static final double MB = 1024.0 * 1024.0;

	private final ModeSetting display;

	public MemoryModule() {
		super("memory", false, new HudPosition(HudAnchor.TOP_LEFT, 0.005f, 0.41f));
		this.display = add(new ModeSetting("display", "buzclient.setting.memory_display", "both", List.of("percent", "values", "both")));
	}

	@Override
	protected long refreshMs() {
		return 500;
	}

	@Override
	protected void collect(Minecraft mc, boolean editing, List<String> out) {
		Runtime rt = Runtime.getRuntime();
		long used = rt.totalMemory() - rt.freeMemory();
		long max = rt.maxMemory();
		out.add(format(used, max, display.get()));
	}

	static String format(long used, long max, String mode) {
		long percent = Math.round(used * 100.0 / max);
		String values = String.format(Locale.ROOT, "%d/%d MB", Math.round(used / MB), Math.round(max / MB));
		return switch (mode) {
			case "percent" -> "Mem: " + percent + "%";
			case "values" -> "Mem: " + values;
			default -> "Mem: " + percent + "% " + values;
		};
	}
}
