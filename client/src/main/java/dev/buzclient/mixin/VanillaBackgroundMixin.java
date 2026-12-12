package dev.buzclient.mixin;

import dev.buzclient.gui.VanillaStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sfondo dei menu di Minecraft (texture scura a righe) sostituito da un nero trasparente; fuori dal mondo, al posto del
 * panorama sfocato, lo stesso sfondo della schermata principale di BuzClient (multigiocatore, mondi, opzioni...).
 */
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

	//? if >=26.1 {
	@Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
	//?} else
	/*@Inject(method = "renderPanorama", at = @At("HEAD"), cancellable = true)*/
	private void buzclient$panorama(GuiGraphicsExtractor g, float delta, CallbackInfo ci) {
		if (VanillaStyle.enabled()) {
			Screen self = (Screen) (Object) this;
			var mc = net.minecraft.client.Minecraft.getInstance();
			var win = mc.getWindow();
			int mx = (int) (mc.mouseHandler.xpos() * win.getGuiScaledWidth() / Math.max(1, win.getScreenWidth()));
			int my = (int) (mc.mouseHandler.ypos() * win.getGuiScaledHeight() / Math.max(1, win.getScreenHeight()));
			dev.buzclient.gui.TitleTheme.drawBackground(g, self.width, self.height, mx, my);
			ci.cancel();
		}
	}

	/** Niente sfocatura sopra il nostro sfondo: le particelle devono restare nitide. */
	//? if >=26.1 {
	@Inject(method = "extractBlurredBackground", at = @At("HEAD"), cancellable = true)
	//?} else
	/*@Inject(method = "renderBlurredBackground", at = @At("HEAD"), cancellable = true)*/
	private void buzclient$noBlur(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (VanillaStyle.enabled() && net.minecraft.client.Minecraft.getInstance().level == null) {
			ci.cancel();
		}
	}
}
