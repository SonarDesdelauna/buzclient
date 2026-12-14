package dev.buzclient.legacy.mixin;

import dev.buzclient.legacy.BuzLegacy;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Disegna la HUD di BuzClient sopra quella del gioco. */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
	@Inject(method = "render", at = @At("TAIL"))
	private void buzclient$hud(float tickDelta, CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (!mc.options.hudHidden) {
			dev.buzclient.legacy.Pvp.drawCrosshair(mc);
			BuzLegacy.renderHud(mc);
		}
	}

	/** Con un mirino di BuzClient quello di Minecraft non si disegna. */
	@Inject(method = "showCrosshair", at = @At("HEAD"), cancellable = true)
	private void buzclient$crosshair(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
		if (BuzLegacy.config().crosshair != 0) {
			cir.setReturnValue(false);
		}
	}
}
