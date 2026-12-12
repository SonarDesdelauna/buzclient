package dev.buzclient.render;

import com.mojang.blaze3d.platform.NativeImage;
import dev.buzclient.BuzClient;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Cerchi e anelli con bordo sfumato (antialiasing), uno per ogni raggio in pixel fisici, in una sola texture.
 * Vengono disegnati 1:1, quindi gli angoli restano lisci con qualsiasi GUI scale, e una forma arrotondata
 * costa 7-8 quad invece di decine. Solo dal thread di rendering.
 */
final class ShapeAtlas {
	static final int SIZE = 512;
	static final int MAX_RADIUS = 48;
	static final Identifier ID = BuzClient.id("shape_atlas");

	/** Angolo in alto a sinistra della forma nella texture. */
	record Region(int u, int v) {
	}

	private static final Map<Integer, Region> REGIONS = new HashMap<>();
	private static DynamicTexture texture;
	private static int nextX = 4;
	private static int nextY;
	private static int rowH = 4;

	private ShapeAtlas() {
	}

	/**
	 * Cerchio di raggio {@code r} ({@code thickness} 0) o anello di quello spessore; {@code null} se il raggio è
	 * troppo grande o la texture è piena. Il pixel (1, 1) della texture è sempre bianco pieno.
	 */
	static Region get(int r, int thickness) {
		if (r < 1 || r > MAX_RADIUS) {
			return null;
		}
		int key = r << 8 | Math.min(thickness, 255);
		Region region = REGIONS.get(key);
		if (region == null && !REGIONS.containsKey(key)) {
			region = create(r, thickness);
			REGIONS.put(key, region);
		}
		return region;
	}

	private static Region create(int r, int thickness) {
		int d = r * 2;
		if (texture == null) {
			NativeImage img = new NativeImage(SIZE, SIZE, true);
			for (int y = 0; y < 3; y++) {
				for (int x = 0; x < 3; x++) {
					img.setPixel(x, y, 0xFFFFFFFF);
				}
			}
			texture = new DynamicTexture(() -> "BuzClient shapes", img);
			Minecraft.getInstance().getTextureManager().register(ID, texture);
		}
		if (nextX + d + 1 > SIZE) {
			nextX = 0;
			nextY += rowH;
			rowH = 0;
		}
		if (nextY + d + 1 > SIZE) {
			return null;
		}
		NativeImage img = texture.getPixels();
		for (int y = 0; y < d; y++) {
			for (int x = 0; x < d; x++) {
				img.setPixel(nextX + x, nextY + y, Colors.withAlpha(0xFFFFFF, Math.round(255 * coverage(r, thickness, x, y))));
			}
		}
		texture.upload();
		Region region = new Region(nextX, nextY);
		nextX += d + 1;
		rowH = Math.max(rowH, d + 1);
		return region;
	}

	/** Quanta parte del pixel (x, y) è coperta dalla forma, da 0 a 1. */
	static float coverage(int r, int thickness, int x, int y) {
		double dist = Math.hypot(x + 0.5 - r, y + 0.5 - r);
		double c = Math.clamp(r - dist + 0.5, 0.0, 1.0);
		if (thickness > 0) {
			c = Math.min(c, Math.clamp(dist - (r - thickness) + 0.5, 0.0, 1.0));
		}
		return (float) c;
	}
}
