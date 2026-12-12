package dev.buzclient.legacy.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.buzclient.cosmetic.LegacyCosmetics;
import dev.buzclient.cosmetic.Pose;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Il balletto muove anche tutto il corpo (salti, inchini): si applica allo spazio del modello, così i cosmetici seguono. */
@Mixin(PlayerEntityRenderer.class)
abstract class PlayerDanceRootMixin {
	@Inject(method = "scale(Lnet/minecraft/client/network/AbstractClientPlayerEntity;F)V", at = @At("TAIL"))
	private void buzclient$root(AbstractClientPlayerEntity player, float tickDelta, CallbackInfo ci) {
		LegacyCosmetics.Dance dance = LegacyCosmetics.dance(player.getUuid());
		if (dance == null) {
			return;
		}
		float[] pos = dance.pose().pos[Pose.ROOT];
		float[] rot = dance.pose().rot[Pose.ROOT];
		float w = dance.weight();
		float deg = (float) (180 / Math.PI);
		// stesso perno delle altre versioni: l'origine del modello, in cima (il renderer poi scende di 1.5)
		GlStateManager.translate(0, -1.5f, 0);
		GlStateManager.translate(pos[0] * w / 16, pos[1] * w / 16, pos[2] * w / 16);
		GlStateManager.rotate(rot[2] * w * deg, 0, 0, 1);
		GlStateManager.rotate(rot[1] * w * deg, 0, 1, 0);
		GlStateManager.rotate(rot[0] * w * deg, 1, 0, 0);
		GlStateManager.translate(0, 1.5f, 0);
	}
}
