package dev.buzclient.mixin;

import dev.buzclient.gui.VanillaStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
//? if >=26.1 {
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//?} else
/*import com.mojang.blaze3d.pipeline.RenderPipeline;*/

/** Caselle di testo di Minecraft nello stile di BuzClient. */
@Mixin(EditBox.class)
public abstract class VanillaEditBoxMixin {
	//? if >=26.1 {
	@Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V", ordinal = 0))
	//?} else
	/*@Redirect(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V", ordinal = 0))*/
	private void buzclient$box(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h) {
		if (!VanillaStyle.enabled()) {
			g.blitSprite(pipeline, sprite, x, y, w, h);
			return;
		}
		VanillaStyle.editBox(g, x, y, w, h, ((AbstractWidget) (Object) this).isFocused());
	}
}
