package dev.buzclient.mixin;

import dev.buzclient.BuzClient;
import dev.buzclient.cosmetic.Cosmetic;
import dev.buzclient.cosmetic.Look;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Aggancia cosmetici e balletto del giocatore locale al suo stato di rendering. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
	private void buzclient$look(Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
		Look look = entity == Minecraft.getInstance().player && dev.buzclient.sync.SyncClient.DEBUG_AS == null ? BuzClient.get().currentLook() : BuzClient.get().sync().lookFor(entity);
		state.setData(Look.KEY, look);
		dev.buzclient.cosmetic.CosmeticParticles.emit(entity, look);
		if (look != null && look.emote != null) {
			look.wearing(!state.chestEquipment.isEmpty() && !state.chestEquipment.has(net.minecraft.core.component.DataComponents.GLIDER),
					!state.legsEquipment.isEmpty() || !state.feetEquipment.isEmpty());
			// mentre si balla le mani sono libere
			state.rightHandItemState.clear();
			state.leftHandItemState.clear();
		}
		if (look != null && look.wears(Cosmetic.Slot.BACK)) {
			state.showCape = false;
		}
	}
}
