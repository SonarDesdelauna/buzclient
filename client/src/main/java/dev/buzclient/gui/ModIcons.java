package dev.buzclient.gui;

import dev.buzclient.BuzClient;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;

/**
 * Icone originali delle mod nella griglia: bianche su trasparente, colorate al momento del disegno.
 * Si rigenerano con {@code tools/make_mod_icons.py}.
 */
final class ModIcons {
	private static final Set<String> IDS = Set.of("watermark", "fps", "cps", "keystrokes", "ping", "coordinates", "compass",
			"armor", "effects", "item_counter", "totem_pops", "crystal_pvp", "clock", "server", "combo", "reach", "speed",
			"freelook", "zoom", "flight_speed",
			"memory", "saturation", "scoreboard", "bossbar", "now_playing", "lyrics_karaoke");

	private static final Map<String, Identifier> CACHE = new HashMap<>();

	private ModIcons() {
	}

	/** Texture dell'icona, o {@code null} se la mod non ne ha una (si usa l'iniziale). */
	static Identifier icon(String moduleId) {
		return IDS.contains(moduleId)
				? CACHE.computeIfAbsent(moduleId, k -> BuzClient.id("textures/mods/" + k + ".png"))
				: null;
	}
}
