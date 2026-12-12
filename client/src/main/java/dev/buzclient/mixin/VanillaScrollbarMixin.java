package dev.buzclient.mixin;

import dev.buzclient.gui.VanillaStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
//? if >=26.1 {
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//?} else
/*import com.mojang.blaze3d.pipeline.RenderPipeline;*/

/** Barre di scorrimento di Minecraft: sottili e arrotondate. */
@Mixin(AbstractScrollArea.class)
public abstract class VanillaScrollbarMixin {
	//? if >=26.1 {
	@Redirect(method = "extractScrollbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
	//?} else
	/*@Redirect(method = "renderScrollbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))*/
	private void buzclient$scrollbar(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h) {
		if (!VanillaStyle.enabled()) {
			g.blitSprite(pipeline, sprite, x, y, w, h);
			return;
		}
		VanillaStyle.scrollbar(g, x, y, w, h, sprite.getPath().contains("background"));
	}
}
