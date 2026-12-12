package dev.buzclient.mixin;

import dev.buzclient.gui.VanillaStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
//? if >=26.1 {
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//?} else
/*import com.mojang.blaze3d.pipeline.RenderPipeline;*/

/** Caselle da spuntare di Minecraft nello stile di BuzClient. */
@Mixin(Checkbox.class)
public abstract class VanillaCheckboxMixin {
	//? if >=26.1 {
	@Redirect(method = "extractContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", ordinal = 0))
	//?} else
	/*@Redirect(method = "renderContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", ordinal = 0))*/
	private void buzclient$box(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color) {
		if (!VanillaStyle.enabled()) {
			g.blitSprite(pipeline, sprite, x, y, w, h, color);
			return;
		}
		Checkbox self = (Checkbox) (Object) this;
		VanillaStyle.checkbox(g, x, y, w, self.selected(), ((AbstractWidget) (Object) this).isHoveredOrFocused());
	}
}
