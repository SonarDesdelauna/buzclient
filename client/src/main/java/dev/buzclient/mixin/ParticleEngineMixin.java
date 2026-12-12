package dev.buzclient.mixin;

import dev.buzclient.module.pvp.CrystalPvpModule;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Riduce le particelle delle esplosioni (cristalli, ancore): meno lag e visuale più pulita. */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {
	@Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
	private void buzclient$fewerExplosions(ParticleOptions options, double x, double y, double z, double dx, double dy, double dz,
			CallbackInfoReturnable<Particle> cir) {
		var type = options.getType();
		if ((type == ParticleTypes.EXPLOSION || type == ParticleTypes.EXPLOSION_EMITTER)
				&& CrystalPvpModule.dropExplosionParticle()) {
			cir.setReturnValue(null);
		}
	}
}
