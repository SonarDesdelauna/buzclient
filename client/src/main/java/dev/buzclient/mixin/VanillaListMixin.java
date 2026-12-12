package dev.buzclient.mixin;

import dev.buzclient.gui.VanillaStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Linee sopra e sotto le liste di Minecraft: sottili e grigie. */
@Mixin(AbstractSelectionList.class)
public abstract class VanillaListMixin {
	//? if >=26.1 {
	@Inject(method = "extractListSeparators", at = @At("HEAD"), cancellable = true)
	//?} else
	/*@Inject(method = "renderListSeparators", at = @At("HEAD"), cancellable = true)*/
	private void buzclient$separators(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (VanillaStyle.enabled()) {
			AbstractWidget w = (AbstractWidget) (Object) this;
			VanillaStyle.separators(g, w.getX(), w.getRight(), w.getY(), w.getBottom());
			ci.cancel();
		}
	}
}
