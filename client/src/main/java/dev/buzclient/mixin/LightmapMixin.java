package dev.buzclient.mixin;

import dev.buzclient.module.visual.FullbrightModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Fullbright: la luce del mondo si calcola come con l'effetto Visione notturna al massimo, quindi si vede tutto
 * anche al buio, senza toccare la luminosità delle impostazioni.
 */
//? if >=26.1 {
@Mixin(net.minecraft.client.renderer.LightmapRenderStateExtractor.class)
//?} else
/*@Mixin(net.minecraft.client.renderer.LightTexture.class)*/
public abstract class LightmapMixin {
	//? if >=26.1 {
	@org.spongepowered.asm.mixin.injection.Inject(method = "extract", at = @At("TAIL"))
	private void buzclient$fullbright(net.minecraft.client.renderer.state.LightmapRenderState state, float partialTick,
			org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		boolean on = FullbrightModule.active();
		if (on) {
			state.nightVisionEffectIntensity = 1f;
		}
		if (FullbrightModule.changed(on)) {
			state.needsUpdate = true;
		}
	}
	//?} else {
	/*@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "updateLightTexture",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/core/Holder;)Z", ordinal = 0))
	private boolean buzclient$fullbright(net.minecraft.client.player.LocalPlayer player, net.minecraft.core.Holder<?> effect,
			com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
		return FullbrightModule.active() || original.call(player, effect);
	}

	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "updateLightTexture",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"))
	private float buzclient$fullbrightScale(net.minecraft.world.entity.LivingEntity entity, float partialTick,
			com.llamalad7.mixinextras.injector.wrapoperation.Operation<Float> original) {
		return FullbrightModule.active() ? 1f : original.call(entity, partialTick);
	}
	*///?}
}
