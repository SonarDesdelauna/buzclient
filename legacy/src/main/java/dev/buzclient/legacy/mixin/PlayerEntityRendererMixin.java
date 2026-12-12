package dev.buzclient.legacy.mixin;

import dev.buzclient.cosmetic.LegacyCosmetics;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Aggiunge i cosmetici al modello del giocatore. */
@Mixin(PlayerEntityRenderer.class)
abstract class PlayerEntityRendererMixin extends LivingEntityRenderer<net.minecraft.client.network.AbstractClientPlayerEntity> {
	private PlayerEntityRendererMixin(EntityRenderDispatcher dispatcher, EntityModel model, float shadow) {
		super(dispatcher, model, shadow);
	}

	@Inject(method = "<init>(Lnet/minecraft/client/render/entity/EntityRenderDispatcher;Z)V", at = @At("TAIL"))
	private void buzclient$cosmetics(EntityRenderDispatcher dispatcher, boolean slim, CallbackInfo ci) {
		addFeature(new LegacyCosmetics((PlayerEntityRenderer) (Object) this));
	}
}
