package dev.buzclient.legacy.mixin;

import dev.buzclient.legacy.BuzLegacy;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.item.HeldItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Animazioni 1.7: in prima persona la spada parata, il cibo e l'arco seguono anche il movimento del colpo,
 * come nella 1.7. Cambia solo il disegno della mano.
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
	@Unique
	private float buzclient$swing;

	@Inject(method = "renderArmHoldingItem", at = @At("HEAD"))
	private void buzclient$swing(float tickDelta, CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		buzclient$swing = mc.player == null ? 0 : mc.player.getHandSwingProgress(tickDelta);
	}

	@ModifyArg(method = "renderArmHoldingItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/item/HeldItemRenderer;applyEquipAndSwingOffset(FF)V"), index = 1)
	private float buzclient$animations17(float swing) {
		return BuzLegacy.config().animations17 ? buzclient$swing : swing;
	}
}
