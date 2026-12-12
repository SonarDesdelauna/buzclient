package dev.buzclient.mixin;

import dev.buzclient.gui.BuzMenuScreen;
import dev.buzclient.gui.Theme;
import dev.buzclient.gui.UiIcons;
import dev.buzclient.gui.VanillaStyle;
import dev.buzclient.render.Render2D;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Menu ESC in stile BuzClient: i pulsanti di Minecraft (con tutte le loro funzioni) dentro una scheda scura con il
 * logo, più il pulsante per aprire il menu di BuzClient.
 */
@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen implements dev.buzclient.gui.ScreenTransitions.Closing {
	@Unique
	private boolean buzclient$pushed;
	@Unique
	private int buzclient$x0, buzclient$y0, buzclient$x1, buzclient$y1;

	protected PauseScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void buzclient$init(CallbackInfo ci) {
		buzclient$x1 = 0;
		if (((PauseScreen) (Object) this).showsPauseMenu()) {
			dev.buzclient.gui.PauseAnim.opened((PauseScreen) (Object) this);
		}
		if (!((PauseScreen) (Object) this).showsPauseMenu() || !VanillaStyle.enabled()) {
			return;
		}
		int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE;
		AbstractWidget titleWidget = null;
		for (var child : children()) {
			if (child instanceof net.minecraft.client.gui.components.StringWidget sw) {
				titleWidget = sw;
				continue;
			}
			if (child instanceof AbstractWidget w && w.visible) {
				x0 = Math.min(x0, w.getX());
				y0 = Math.min(y0, w.getY());
				x1 = Math.max(x1, w.getRight());
				y1 = Math.max(y1, w.getBottom());
			}
		}
		if (x1 <= x0) {
			return;
		}
		int bw = Math.min(204, x1 - x0);
		addRenderableWidget(Button.builder(Component.literal("BuzClient"), b -> minecraft.gui.setScreen(new BuzMenuScreen(this)))
				.bounds((x0 + x1) / 2 - bw / 2, y1 + 4, bw, 20).build());
		// titolo subito sopra i pulsanti, e il logo sopra il titolo: niente spazio vuoto nella scheda
		int top = y0;
		if (titleWidget != null) {
			titleWidget.setY(y0 - 18);
			top = y0 - 18;
		}
		buzclient$x0 = x0 - 12;
		buzclient$y0 = top - 30;
		buzclient$x1 = x1 + 12;
		buzclient$y1 = y1 + 4 + 20 + 12;
	}

	//? if >=26.1 {
	@Inject(method = "extractRenderState", at = @At("HEAD"))
	//?} else
	/*@Inject(method = "render", at = @At("HEAD"))*/
	private void buzclient$card(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
		buzclient$pushed = dev.buzclient.gui.PauseAnim.push((PauseScreen) (Object) this, g, width, height);
		if (buzclient$x1 == 0 || !VanillaStyle.enabled()) {
			return;
		}
		float x = buzclient$x0, y = buzclient$y0, w = buzclient$x1 - x, h = buzclient$y1 - y;
		// scheda quasi trasparente: si vede il gioco dietro
		Render2D.roundRect(g, x, y, w, h, 8, 0x59000000);
		Render2D.roundOutline(g, x, y, w, h, 8, 0.5f, Theme.EDGE);
		UiIcons.draw(g, UiIcons.LOGO, x + w / 2f, y + 14, 16, 0xFFFFFFFF);
	}

	/** Uscita animata: la scheda con i pulsanti rimpicciolisce e scende. */
	@Override
	public void extractClosing(GuiGraphicsExtractor g, float t) {
		// t arriva già accelerato (t²): qui si torna lineare, così si vede rimpicciolire da subito
		dev.buzclient.gui.PauseAnim.transform(g, width, height, 1 - (float) Math.sqrt(t));
		try {
			//? if >=26.1 {
			extractRenderState(g, -1, -1, 0);
			//?} else
			/*render(g, -1, -1, 0);*/
		} finally {
			dev.buzclient.gui.PauseAnim.pop(g);
		}
	}

	//? if >=26.1 {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	//?} else
	/*@Inject(method = "render", at = @At("TAIL"))*/
	private void buzclient$cardEnd(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
		if (buzclient$pushed) {
			buzclient$pushed = false;
			dev.buzclient.gui.PauseAnim.pop(g);
		}
	}
}
