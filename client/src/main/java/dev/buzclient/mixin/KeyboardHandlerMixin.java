package dev.buzclient.mixin;

import dev.buzclient.BuzClient;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Scorciatoie musica (Ctrl+P, Ctrl+frecce…): intercettate solo in gioco, senza schermate aperte, e solo per quei
 * tasti. Tutti gli altri tasti passano a Minecraft senza modifiche.
 */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
	private void buzclient$musicHotkeys(long handle, int action, KeyEvent event, CallbackInfo ci) {
		BuzClient client = BuzClient.get();
		if (action != 0 && client != null && client.musicHooks() != null && handle == minecraft.getWindow().handle()
				&& minecraft.gui.screen() == null && minecraft.gui.overlay() == null
				&& client.musicHooks().onKey(event, action)) {
			ci.cancel();
		}
	}
}
