package dev.buzclient.mixin;

import java.util.List;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Nella 1.21 Fabric non ha ancora il registro dei riquadri 3D: l'anteprima dei cosmetici ({@code Stage}) si aggiunge qui
 * all'elenco con cui Minecraft crea il {@link GuiRenderer}. Nella 26.x lo fa il registro e questa iniezione non cambia nulla.
 */
@Mixin(GuiRenderer.class)
public class GuiRendererMixin {
	@ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, require = 0)
	private static List<PictureInPictureRenderer<?>> buzclient$addStage(List<PictureInPictureRenderer<?>> renderers) {
		//? if <26.1 {
		/*var all = new java.util.ArrayList<PictureInPictureRenderer<?>>(renderers);
		all.add(new dev.buzclient.cosmetic.Stage());
		return all;
		*///?} else
		return renderers;
	}
}
