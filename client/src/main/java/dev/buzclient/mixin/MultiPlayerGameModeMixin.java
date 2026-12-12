package dev.buzclient.mixin;

import dev.buzclient.module.pvp.CrystalPvpModule;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fast Crystals: rimuove subito lato client il cristallo colpito (il pacchetto di attacco è già partito). */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
	@Inject(method = "attack", at = @At("TAIL"))
	private void buzclient$fastCrystals(Player player, Entity target, CallbackInfo ci) {
		if (!(target instanceof EndCrystal) || !CrystalPvpModule.fastCrystals() || target.isRemoved()) {
			return;
		}
		// con Debolezza senza un'arma il colpo non fa danno e il server non rompe il cristallo:
		// in quel caso non lo togliamo, altrimenti resterebbe un cristallo "fantasma"
		if (player.getAttributeValue(Attributes.ATTACK_DAMAGE) <= 0) {
			return;
		}
		target.remove(Entity.RemovalReason.KILLED);
	}
}
