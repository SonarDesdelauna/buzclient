package dev.buzclient.gui;

import com.mojang.authlib.GameProfile;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.PlayerSkin;

/** Facce delle skin degli amici: il profilo si chiede a Mojang una volta sola per amico, senza bloccare il disegno. */
final class FriendFaces {
	private static final Map<String, CompletableFuture<Supplier<PlayerSkin>>> SKINS = new HashMap<>();

	private FriendFaces() {
	}

	/** Disegna la faccia; falso se non è ancora pronta (o l'UUID non è valido). */
	static boolean draw(GuiGraphicsExtractor g, String uuid, int x, int y, int size) {
		CompletableFuture<Supplier<PlayerSkin>> future = SKINS.computeIfAbsent(uuid, FriendFaces::lookup);
		if (future == null || !future.isDone() || future.isCompletedExceptionally()) {
			return false;
		}
		PlayerSkin skin = future.join().get();
		//? if >=26.1 {
		net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g, skin, x, y, size);
		//?} else
		/*net.minecraft.client.gui.components.PlayerFaceRenderer.draw(g, skin, x, y, size);*/
		return true;
	}

	private static CompletableFuture<Supplier<PlayerSkin>> lookup(String uuid) {
		UUID id;
		try {
			id = UUID.fromString(uuid.replaceFirst("(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{12})", "$1-$2-$3-$4-$5"));
		} catch (IllegalArgumentException e) {
			return null;
		}
		Minecraft mc = Minecraft.getInstance();
		return CompletableFuture.supplyAsync(() -> {
			var result = mc.services().sessionService().fetchProfile(id, true);
			GameProfile profile = result != null ? result.profile() : new GameProfile(id, "");
			return mc.getSkinManager().createLookup(profile, false);
		});
	}
}
