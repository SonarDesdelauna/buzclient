package dev.buzclient.mixin;

import dev.buzclient.BuzClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Aggiunge "BuzClient" al titolo della finestra del gioco. */
@Mixin(Minecraft.class)
public abstract class MinecraftTitleMixin {
	@Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
	private void buzclient$brandTitle(CallbackInfoReturnable<String> cir) {
		cir.setReturnValue("BuzClient " + BuzClient.version() + " — " + cir.getReturnValue());
	}
}
