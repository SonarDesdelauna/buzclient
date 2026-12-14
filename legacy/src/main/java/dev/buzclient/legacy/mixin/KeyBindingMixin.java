package dev.buzclient.legacy.mixin;

import dev.buzclient.legacy.Clicks;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ogni pressione di tasto o clic passa di qui: serve per contare i CPS. */
@Mixin(KeyBinding.class)
public abstract class KeyBindingMixin {
	@Inject(method = "onKeyPressed", at = @At("HEAD"))
	private static void buzclient$click(int keyCode, CallbackInfo ci) {
		Clicks.pressed(keyCode);
		if (keyCode == -100) {
			dev.buzclient.legacy.Pvp.leftClick();
		}
	}
}
