package dev.buzclient.legacy.mixin;

import dev.buzclient.legacy.BuzLegacy;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom (campo visivo quattro volte più stretto finché il tasto è premuto) e Fullbright. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void buzclient$zoom(float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
		if (BuzLegacy.zooming(MinecraftClient.getInstance())) {
			cir.setReturnValue(cir.getReturnValue() / 4f);
		}
	}

	/** Fullbright: la luce si calcola come con la luminosità al massimo, senza toccare l'impostazione salvata. */
	@Redirect(method = "updateLightmap", at = @At(value = "FIELD", target = "Lnet/minecraft/client/option/GameOptions;gamma:F"))
	private float buzclient$fullbright(GameOptions options) {
		return BuzLegacy.config().fullbright ? 100f : options.gamma;
	}
}
