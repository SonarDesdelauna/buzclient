package dev.buzclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.buzclient.module.utility.FlightSpeedModule;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Velocità di volo verticale (salto e accovacciamento mentre si vola). */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
	@ModifyExpressionValue(method = "aiStep",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Abilities;getFlyingSpeed()F"))
	private float buzclient$verticalFlightSpeed(float original) {
		return original * FlightSpeedModule.vertical(this);
	}
}
