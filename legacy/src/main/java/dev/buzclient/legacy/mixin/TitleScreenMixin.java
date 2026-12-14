package dev.buzclient.legacy.mixin;

import dev.buzclient.legacy.ui.Style;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Il menu principale con lo sfondo BuzClient al posto del panorama. */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
	@Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/TitleScreen;renderBackground(IIF)V"))
	private void buzclient$background(TitleScreen self, int mouseX, int mouseY, float delta) {
		Style.background(width, height);
	}

	@Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/TitleScreen;fillGradient(IIIIII)V"))
	private void buzclient$noWash(TitleScreen self, int x1, int y1, int x2, int y2, int top, int bottom) {
		// le sfumature chiare sopra il panorama: sul fondo scuro non servono
	}
}
