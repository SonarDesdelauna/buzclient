package dev.buzclient.mixin;

import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Chiusura più veloce: uscendo dal gioco dopo un server con texture pack, Minecraft toglie la pack e ricarica tutte
 * le risorse proprio mentre si chiude. Mentre il gioco si sta chiudendo il ricaricamento si salta.
 */
@Mixin(Minecraft.class)
public abstract class StopReloadMixin {
	@Shadow
	private volatile boolean running;

	@Inject(method = "reloadResourcePacks", at = @At("HEAD"), cancellable = true)
	private void buzclient$skipWhenStopping(CallbackInfoReturnable<CompletableFuture<Void>> cir) {
		if (!running) {
			cir.setReturnValue(CompletableFuture.completedFuture(null));
		}
	}
}
