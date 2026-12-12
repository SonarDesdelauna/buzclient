package dev.buzclient.mixin;

import dev.buzclient.gui.LoadingEggs;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Easter egg sulla schermata di avvio del gioco, e dissolvenze più brevi: Minecraft tiene la schermata di caricamento
 * almeno un secondo in entrata e due in uscita anche quando le risorse sono già pronte (pack dei server, F3+T,
 * cambio di texture pack). Qui diventano un quarto: il gioco torna giocabile circa 1,5 secondi prima.
 */
@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
	/** Millisecondi per ogni unità delle dissolvenze (Minecraft: 1000 in uscita, 500 in entrata). */
	private static final float FADE_OUT = 250f;
	private static final float FADE_IN = 125f;

	@Shadow
	private float currentProgress;

	@Shadow
	private long fadeOutStart;

	//? if >=26.1 {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	//?} else
	/*@Inject(method = "render", at = @At("TAIL"))*/
	private void buzclient$eggs(GuiGraphicsExtractor g, int mouseX, int mouseY, float a, CallbackInfo ci) {
		float alpha = fadeOutStart < 0 ? 1 : 1 - (Util.getMillis() - fadeOutStart) / FADE_OUT;
		if (alpha > 0) {
			int w = g.guiWidth();
			int h = g.guiHeight();
			int half = (int) (Math.min(w * 0.75, h) * 0.25 * 4 * 0.5);
			LoadingEggs.drawStartup(g, w, h, mouseX, mouseY, w / 2 - half, w / 2 + half, (int) (h * 0.8325) - 5, currentProgress, alpha);
		}
	}

	//? if >=26.1 {
	@ModifyConstant(method = "extractRenderState", constant = @Constant(floatValue = 1000.0f))
	//?} else
	/*@ModifyConstant(method = "render", constant = @Constant(floatValue = 1000.0f))*/
	private float buzclient$fadeOut(float original) {
		return FADE_OUT;
	}

	//? if >=26.1 {
	@ModifyConstant(method = "extractRenderState", constant = @Constant(floatValue = 500.0f))
	//?} else
	/*@ModifyConstant(method = "render", constant = @Constant(floatValue = 500.0f))*/
	private float buzclient$fadeIn(float original) {
		return FADE_IN;
	}
}
