package dev.buzclient.gui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.buzclient.BuzClient;
import dev.buzclient.cosmetic.Collectible;
import dev.buzclient.cosmetic.MeshRaster;
import dev.buzclient.cosmetic.Wardrobe;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/** Icone di cosmetici e balletti: calcolate in sottofondo la prima volta che servono, poi tenute in memoria. */
public final class CollectibleIcons {
	private static final int SIZE = 128;
	private static final Map<Collectible, CompletableFuture<int[]>> PENDING = new HashMap<>();
	private static final Map<Collectible, Identifier> READY = new HashMap<>();

	private CollectibleIcons() {
	}

	private static Identifier get(Collectible item) {
		Identifier id = READY.get(item);
		if (id != null) {
			return id;
		}
		CompletableFuture<int[]> f = PENDING.computeIfAbsent(item, k -> CompletableFuture.supplyAsync(() -> MeshRaster.icon(k, SIZE), Util.backgroundExecutor()));
		if (!f.isDone() || f.isCompletedExceptionally()) {
			return null;
		}
		int[] px = f.join();
		NativeImage image = new NativeImage(SIZE, SIZE, false);
		for (int i = 0; i < px.length; i++) {
			image.setPixel(i % SIZE, i / SIZE, px[i]);
		}
		id = BuzClient.id("collectible/" + Wardrobe.key(item).replace(':', '/'));
		Minecraft.getInstance().getTextureManager().register(id, new Smooth(id.toString(), image));
		PENDING.remove(item);
		READY.put(item, id);
		return id;
	}

	/** Icona centrata in (cx, cy), lato {@code size} pixel GUI. */
	public static void draw(GuiGraphicsExtractor g, Collectible item, float cx, float cy, float size, int color) {
		Identifier id = get(item);
		if (id == null || size <= 0) {
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(cx - size / 2, cy - size / 2);
		g.pose().scale(size / SIZE, size / SIZE);
		g.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0f, 0f, SIZE, SIZE, SIZE, SIZE, SIZE, SIZE, color);
		g.pose().popMatrix();
	}

	/** Texture con filtro lineare, così l'icona resta morbida quando viene rimpicciolita. */
	private static final class Smooth extends DynamicTexture {
		Smooth(String label, NativeImage image) {
			super(() -> label, image);
			sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		}
	}
}
