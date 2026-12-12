package dev.buzclient.mixin;

import dev.buzclient.gui.VanillaStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sfondo dei menu di Minecraft (texture scura a righe) sostituito da un nero trasparente. */
@Mixin(Screen.class)
public abstract class VanillaBackgroundMixin {
	//? if >=26.1 {
	@Inject(method = "extractMenuBackgroundTexture", at = @At("HEAD"), cancellable = true)
	//?} else
	/*@Inject(method = "renderMenuBackgroundTexture", at = @At("HEAD"), cancellable = true)*/
	private static void buzclient$background(GuiGraphicsExtractor g, Identifier texture, int x, int y, float u, float v, int w, int h, CallbackInfo ci) {
		if (VanillaStyle.enabled()) {
			VanillaStyle.menuBackground(g, x, y, w, h);
			ci.cancel();
		}
	}
}
