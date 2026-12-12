package dev.buzclient.module.music;

import dev.buzclient.render.MouseButtons;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Schermata trasparente aperta tenendo premuto Alt sinistro in gioco: libera il cursore per usare i pulsanti
 * del widget musica senza mettere in pausa. Si chiude da sola quando si rilascia Alt.
 */
public final class MusicInteractScreen extends Screen {
	private final NowPlayingModule widget;

	public MusicInteractScreen(NowPlayingModule widget) {
		super(Component.translatable("buzclient.music.interact"));
		this.widget = widget;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		// nessuno sfondo: il gioco resta visibile
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		widget.setHover(mouseX, mouseY);
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	@Override
	public void tick() {
		if (!InputConstants.isKeyDown(MusicHooks.interactKey())) {
			onClose();
		}
	}

	@Override
	public void removed() {
		widget.clearHover();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		MusicHooks hooks = dev.buzclient.BuzClient.get().musicHooks();
		return hooks != null && hooks.onOffsetKey(event) || super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		return widget.mouseClicked(minecraft, event.x(), event.y(), MouseButtons.fromInput(event.button())) || super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		return widget.mouseDragged(minecraft, event.x(), event.y()) || super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		return widget.mouseReleased(minecraft, event.x(), event.y()) || super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		return widget.mouseScrolled(minecraft, x, y, scrollY) || super.mouseScrolled(x, y, scrollX, scrollY);
	}
}
