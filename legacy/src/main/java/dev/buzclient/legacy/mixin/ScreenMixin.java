package dev.buzclient.legacy.mixin;

import dev.buzclient.legacy.ui.Style;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fuori dal mondo i menu hanno lo sfondo scuro con le particelle al posto della terra. */
@Mixin(Screen.class)
public abstract class ScreenMixin {
	@Shadow
	public int width;
	@Shadow
	public int height;

	@Inject(method = "renderBackground(I)V", at = @At("HEAD"), cancellable = true)
	private void buzclient$background(int alpha, CallbackInfo ci) {
		if (MinecraftClient.getInstance().world == null) {
			Style.background(width, height);
			ci.cancel();
		}
	}

	@Inject(method = "renderDirtBackground", at = @At("HEAD"), cancellable = true)
	private void buzclient$dirt(int alpha, CallbackInfo ci) {
		Style.background(width, height);
		ci.cancel();
	}
}
