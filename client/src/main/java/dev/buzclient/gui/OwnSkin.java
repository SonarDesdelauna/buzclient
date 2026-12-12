package dev.buzclient.gui;

import com.mojang.authlib.GameProfile;
import dev.buzclient.mixin.MinecraftAccessor;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.PlayerSkin;

/** Skin dell'account in uso, anche senza un mondo aperto. */
final class OwnSkin {
	private static Supplier<PlayerSkin> skin;
	private static String skinFor;

	private OwnSkin() {
	}

	/** Profilo corrente senza bloccare il rendering: finché il profilo completo non è arrivato usa nome e UUID. */
	private static GameProfile profile(Minecraft mc) {
		var future = ((MinecraftAccessor) mc).buzclient$getProfileFuture();
		if (future != null && future.isDone() && !future.isCompletedExceptionally()) {
			var result = future.join();
			if (result != null) {
				return result.profile();
			}
		}
		return new GameProfile(mc.getUser().getProfileId(), mc.getUser().getName());
	}

	static PlayerSkin get() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			return mc.player.getSkin();
		}
		GameProfile profile = profile(mc);
		String key = profile.id() + profile.name();
		if (skin == null || !key.equals(skinFor)) {
			skin = mc.getSkinManager().createLookup(profile, false);
			skinFor = key;
		}
		return skin.get();
	}
}
