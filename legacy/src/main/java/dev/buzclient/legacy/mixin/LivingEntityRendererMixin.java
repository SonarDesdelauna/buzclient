package dev.buzclient.legacy.mixin;

import dev.buzclient.legacy.BuzLegacy;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Colore del lampo quando un'entità viene colpita: i quattro valori (rosso, verde, blu, opacità) presi dalle impostazioni. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	private static final String PUT = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;";

	@ModifyArg(method = "method_10252", at = @At(value = "INVOKE", target = PUT, ordinal = 0))
	private float buzclient$red(float v) {
		return (BuzLegacy.config().hitColor >> 16 & 0xFF) / 255f;
	}

	@ModifyArg(method = "method_10252", at = @At(value = "INVOKE", target = PUT, ordinal = 1))
	private float buzclient$green(float v) {
		return (BuzLegacy.config().hitColor >> 8 & 0xFF) / 255f;
	}

	@ModifyArg(method = "method_10252", at = @At(value = "INVOKE", target = PUT, ordinal = 2))
	private float buzclient$blue(float v) {
		return (BuzLegacy.config().hitColor & 0xFF) / 255f;
	}

	@ModifyArg(method = "method_10252", at = @At(value = "INVOKE", target = PUT, ordinal = 3))
	private float buzclient$alpha(float v) {
		return (BuzLegacy.config().hitColor >>> 24) / 255f;
	}
}
