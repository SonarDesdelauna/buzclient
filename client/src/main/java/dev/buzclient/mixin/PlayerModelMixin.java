package dev.buzclient.mixin;

import dev.buzclient.cosmetic.Look;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Balletti: la posa sostituisce quella normale. Armature e mantello usano lo stesso modello, quindi seguono da sole. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
	private static final boolean DEBUG = System.getenv("BUZ_DEBUG_SYNC") != null;
	private static long lastLog;
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
	private void buzclient$emotePose(AvatarRenderState state, CallbackInfo ci) {
		Look look = state.getData(Look.KEY);
		if (look != null) {
			if (DEBUG && look.emote != null && System.currentTimeMillis() - lastLog > 1000) {
				lastLog = System.currentTimeMillis();
				dev.buzclient.BuzClient.LOG.info("[BuzClient] debug: posa del balletto {} (peso {})", look.emote.id(), look.bend(0));
			}
			look.applyPose((PlayerModel) (Object) this);
		}
	}
}
