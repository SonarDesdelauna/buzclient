package dev.buzclient.mixin;

import dev.buzclient.gui.VanillaStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pulsanti di Minecraft nello stile di BuzClient. */
@Mixin(AbstractButton.class)
public abstract class VanillaButtonMixin {
	//? if >=26.1 {
	@Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
	//?} else
	/*@Inject(method = "renderDefaultSprite", at = @At("HEAD"), cancellable = true)*/
	private void buzclient$sprite(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (!VanillaStyle.enabled()) {
			return;
		}
		AbstractWidget w = (AbstractWidget) (Object) this;
		VanillaStyle.button(g, this, w.getX(), w.getY(), w.getWidth(), w.getHeight(), w.isHoveredOrFocused(), w.active);
		ci.cancel();
	}
}
