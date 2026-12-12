package dev.buzclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.buzclient.module.utility.FlightSpeedModule;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Velocità di volo orizzontale (solo il giocatore locale, in creativa o spettatore). */
@Mixin(Player.class)
public abstract class PlayerMixin {
	@ModifyReturnValue(method = "getFlyingSpeed", at = @At("RETURN"))
	private float buzclient$flightSpeed(float original) {
		return original * FlightSpeedModule.horizontal(this);
	}
}
