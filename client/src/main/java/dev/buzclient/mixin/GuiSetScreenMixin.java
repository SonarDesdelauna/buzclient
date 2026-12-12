package dev.buzclient.mixin;

import dev.buzclient.BuzClient;
import dev.buzclient.gui.BuzTitleScreen;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Sostituisce la schermata principale vanilla con quella di BuzClient (disattivabile dalle impostazioni). */
//? if >=26.1 {
@Mixin(Gui.class)
//?} else
/*@Mixin(net.minecraft.client.Minecraft.class)*/
public abstract class GuiSetScreenMixin {
	/** Tornando al gioco dal menu ESC, prima l'animazione di chiusura. */
	@org.spongepowered.asm.mixin.injection.Inject(method = "setScreen", at = @At("HEAD"), cancellable = false)
	private void buzclient$animatePauseClose(Screen screen, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (screen != null) {
			return;
		}
		//? if >=26.1 {
		Screen current = net.minecraft.client.Minecraft.getInstance().gui.screen();
		//?} else
		/*Screen current = net.minecraft.client.Minecraft.getInstance().screen;*/
		dev.buzclient.gui.PauseAnim.leaving(current, screen);
	}

	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen buzclient$replaceTitleScreen(Screen screen) {
		BuzClient client = BuzClient.get();
		if (screen != null && screen.getClass() == TitleScreen.class && client != null
				&& client.clientSettings() != null && client.clientSettings().customTitleScreen.get()) {
			return new BuzTitleScreen();
		}
		return screen;
	}

	/** Anche quando il gioco torna da solo al menu (setScreen(null) senza mondo, per esempio "Annulla" nella creazione del mondo). */
	@ModifyVariable(method = "setScreen", at = @At("STORE"), argsOnly = true)
	private Screen buzclient$replaceFallbackTitle(Screen screen) {
		return buzclient$replaceTitleScreen(screen);
	}
}
