package dev.buzclient.legacy.mixin;

import dev.buzclient.legacy.Pvp;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ogni attacco del giocatore: serve per Combo e Reach (si legge soltanto, l'attacco non cambia). */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
	@Inject(method = "attackEntity", at = @At("HEAD"))
	private void buzclient$attack(PlayerEntity player, Entity target, CallbackInfo ci) {
		if (player instanceof ClientPlayerEntity p) {
			Pvp.attacked(p, target);
		}
	}
}
