package dev.buzclient.mixin;

import dev.buzclient.gui.VanillaStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
//? if >=26.1 {
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//?} else
/*import com.mojang.blaze3d.pipeline.RenderPipeline;*/

/** Barre delle opzioni di Minecraft nello stile di BuzClient: pista piena fino alla maniglia. */
@Mixin(AbstractSliderButton.class)
public abstract class VanillaSliderMixin {
	@Shadow
	protected double value;

	//? if >=26.1 {
	@Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", ordinal = 0))
	//?} else
	/*@Redirect(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", ordinal = 0))*/
	private void buzclient$track(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color) {
		if (!VanillaStyle.enabled()) {
			g.blitSprite(pipeline, sprite, x, y, w, h, color);
			return;
		}
		AbstractWidget self = (AbstractWidget) (Object) this;
		VanillaStyle.sliderTrack(g, x, y, w, h, value, self.isHoveredOrFocused(), self.active);
	}

	//? if >=26.1 {
	@Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", ordinal = 1))
	//?} else
	/*@Redirect(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", ordinal = 1))*/
	private void buzclient$handle(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color) {
		if (!VanillaStyle.enabled()) {
			g.blitSprite(pipeline, sprite, x, y, w, h, color);
			return;
		}
		VanillaStyle.sliderHandle(g, x, y, w, h, ((AbstractWidget) (Object) this).isHoveredOrFocused());
	}
}
