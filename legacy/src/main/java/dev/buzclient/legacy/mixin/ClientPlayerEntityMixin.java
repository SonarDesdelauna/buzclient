package dev.buzclient.legacy.mixin;

import dev.buzclient.legacy.BuzLegacy;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.ParticleType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Particelle dei colpi critici e incantati: nessuna, normali o moltiplicate. */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin {
	@Inject(method = "addCritParticles", at = @At("HEAD"), cancellable = true)
	private void buzclient$crit(Entity target, CallbackInfo ci) {
		buzclient$particles(target, ParticleType.CRIT, ci);
	}

	@Inject(method = "addEnchantedHitParticles", at = @At("HEAD"), cancellable = true)
	private void buzclient$magic(Entity target, CallbackInfo ci) {
		buzclient$particles(target, ParticleType.CRIT_MAGIC, ci);
	}

	private static void buzclient$particles(Entity target, ParticleType type, CallbackInfo ci) {
		int n = BuzLegacy.config().hitParticles;
		if (n == 0) {
			ci.cancel();
		}
		// quelle in più; la prima la aggiunge il gioco
		for (int i = 1; i < n; i++) {
			MinecraftClient.getInstance().particleManager.addEmitter(target, type);
		}
	}
}
