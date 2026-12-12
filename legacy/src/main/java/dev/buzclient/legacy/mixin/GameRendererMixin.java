package dev.buzclient.legacy.mixin;

import dev.buzclient.legacy.BuzLegacy;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom: finché il tasto è premuto il campo visivo è quattro volte più stretto. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void buzclient$zoom(float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
		if (BuzLegacy.zooming(MinecraftClient.getInstance())) {
			cir.setReturnValue(cir.getReturnValue() / 4f);
		}
	}
}
