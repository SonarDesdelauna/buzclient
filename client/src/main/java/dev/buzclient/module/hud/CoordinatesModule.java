package dev.buzclient.module.hud;

import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.hud.TextHudModule;
import dev.buzclient.core.setting.BoolSetting;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/** Coordinate XYZ con direzione cardinale e, opzionali, bioma e chunk. */
public final class CoordinatesModule extends TextHudModule {
	private static final String[] DIRECTIONS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
	private static final String[] AXES = {"+Z", "-X +Z", "-X", "-X -Z", "-Z", "+X -Z", "+X", "+X +Z"};

	private final BoolSetting showDirection;
	private final BoolSetting showBiome;
	private final BoolSetting showChunk;

	public CoordinatesModule() {
		super("coordinates", true, new HudPosition(HudAnchor.TOP_LEFT, 0.005f, 0.165f));
		this.showDirection = add(new BoolSetting("show_direction", "buzclient.setting.show_direction", true));
		this.showBiome = add(new BoolSetting("show_biome", "buzclient.setting.show_biome", false));
		this.showChunk = add(new BoolSetting("show_chunk", "buzclient.setting.show_chunk", false));
	}

	@Override
	protected void collect(Minecraft mc, boolean editing, List<String> out) {
		if (mc.player == null || mc.level == null) {
			out.add("X: 0.0");
			out.add("Y: 64.0");
			out.add("Z: 0.0");
			if (showDirection.get()) {
				out.add("N (-Z)");
			}
			if (showBiome.get()) {
				out.add(tr("biome.minecraft.plains"));
			}
			if (showChunk.get()) {
				out.add("Chunk: 0, 0");
			}
			return;
		}
		out.add(String.format(Locale.ROOT, "X: %.1f", mc.player.getX()));
		out.add(String.format(Locale.ROOT, "Y: %.1f", mc.player.getY()));
		out.add(String.format(Locale.ROOT, "Z: %.1f", mc.player.getZ()));
		if (showDirection.get()) {
			int i = directionIndex(mc.player.getYRot());
			out.add(DIRECTIONS[i] + " (" + AXES[i] + ")");
		}
		BlockPos pos = mc.player.blockPosition();
		if (showBiome.get()) {
			out.add(mc.level.getBiome(pos).unwrapKey()
					.map(k -> tr(k.identifier().toLanguageKey("biome")))
					.orElse("?"));
		}
		if (showChunk.get()) {
			ChunkPos c = mc.player.chunkPosition();
			out.add("Chunk: " + c.x() + ", " + c.z() + "  (" + (pos.getX() & 15) + ", " + (pos.getZ() & 15) + ")");
		}
	}

	/** Converte lo yaw di Minecraft (0 = sud, 90 = ovest) nell'indice di una delle 8 direzioni. */
	static int directionIndex(float yaw) {
		float normalized = ((yaw % 360) + 360) % 360;
		return Math.round(normalized / 45f) % 8;
	}

	static String direction(float yaw) {
		return DIRECTIONS[directionIndex(yaw)];
	}
}
