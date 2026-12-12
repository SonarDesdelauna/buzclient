package dev.buzclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.buzclient.module.visual.FreelookModule;
import dev.buzclient.module.visual.ZoomModule;
import dev.buzclient.render.MouseButtons;
import dev.buzclient.BuzClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Conta i clic per il modulo CPS e, durante il freelook, gira la telecamera invece del giocatore. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@WrapOperation(method = "turnPlayer",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void buzclient$freelookTurn(LocalPlayer player, double dx, double dy, Operation<Void> original) {
		ZoomModule zoom = ZoomModule.get();
		if (zoom != null) {
			dx *= zoom.mouse();
			dy *= zoom.mouse();
		}
		FreelookModule m = FreelookModule.get();
		if (m != null && m.active()) {
			m.turn(dx, dy);
		} else {
			original.call(player, dx, dy);
		}
	}

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void buzclient$zoomScroll(long handle, double x, double y, CallbackInfo ci) {
		ZoomModule zoom = ZoomModule.get();
		if (zoom != null && handle == minecraft.getWindow().handle() && minecraft.gui.screen() == null && zoom.scrolled(Math.signum(y))) {
			ci.cancel();
		}
	}

	@Inject(method = "onButton", at = @At("HEAD"))
	private void buzclient$countClick(long handle, MouseButtonInfo info, int action, CallbackInfo ci) {
		if (action == 1 && handle == minecraft.getWindow().handle() && minecraft.gui.screen() == null
				&& minecraft.gui.overlay() == null && BuzClient.get() != null) {
			BuzClient.get().stats().onMouseClick(MouseButtons.fromInput(info.button()));
		}
	}
}
