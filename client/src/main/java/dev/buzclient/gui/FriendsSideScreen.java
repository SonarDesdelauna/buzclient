package dev.buzclient.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.buzclient.render.Anim;
import dev.buzclient.render.Colors;
import dev.buzclient.render.MouseButtons;
import dev.buzclient.render.Render2D;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Amici in un pannello che entra da sinistra: si apre e si chiude con Shift sinistro + Tab. */
public final class FriendsSideScreen extends Screen {
	private static final int PAD = 12;
	private static final int HEAD = 30;

	private final FriendsPanel friends = new FriendsPanel();
	private final Anim slide = new Anim(0, 14);
	private boolean leaving;

	public FriendsSideScreen() {
		super(Component.translatable("buzclient.menu.tab.friends"));
		friends.opened();
		slide.target(1);
		if (!Theme.animations()) {
			slide.snap(1);
		}
	}

	/** Solo per le prove visive. */
	public static FriendsSideScreen debug() {
		FriendsSideScreen s = new FriendsSideScreen();
		s.slide.snap(1);
		return s;
	}

	private int panelWidth() {
		return Math.clamp(Math.round(width * 0.5f), 300, 440);
	}

	/** Bordo destro del pannello, che scivola. */
	private float right() {
		return panelWidth() * Anim.easeOutCubic(slide.get());
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, width, height, Colors.withAlpha(0x000000, Math.round(70 * slide.get())));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		super.extractRenderState(g, mx, my, delta);
		if (leaving && slide.get() <= 0.02f) {
			minecraft.gui.setScreen(null);
			return;
		}
		int w = panelWidth();
		float x = right() - w;
		g.pose().pushMatrix();
		g.pose().translate(x, 0);
		g.fill(0, 0, w, height, Theme.panel());
		g.fill(w - 1, 0, w, height, Theme.EDGE);
		var font = Theme.font();
		UiIcons.draw(g, UiIcons.LOGO, PAD + 7, 15, 14, 0xFFFFFFFF);
		Render2D.text(g, font, getTitle().getString(), PAD + 19, 11, 1f, Theme.TEXT, false);
		String hint = Component.translatable("buzclient.friends.side_hint").getString();
		Render2D.text(g, font, hint, w - PAD - font.width(hint) * 0.75f, 12, 0.75f, Theme.FAINT, false);
		friends.render(g, Math.round(mx - x), my, PAD, HEAD, w - PAD * 2, height - HEAD - PAD);
		g.pose().popMatrix();
	}

	private void close() {
		if (!leaving) {
			leaving = true;
			friends.close();
			slide.target(0);
			if (!Theme.animations()) {
				minecraft.gui.setScreen(null);
			}
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (e.x() > right()) {
			close();
			return true;
		}
		float x = right() - panelWidth();
		return friends.mouseClicked(e.x() - x, e.y(), MouseButtons.fromInput(e.button())) || super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
		return mx <= right() && friends.mouseScrolled(mx - (right() - panelWidth()), my, vertical);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (e.key() == InputConstants.KEY_TAB && e.hasShiftDown() || e.key() == InputConstants.KEY_ESCAPE && !friends.capturesKeyboard()) {
			close();
			return true;
		}
		if (friends.capturesKeyboard()) {
			if (e.key() == InputConstants.KEY_ESCAPE) {
				friends.close();
				return true;
			}
			return friends.keyPressed(e);
		}
		return super.keyPressed(e);
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		return friends.charTyped(e) || super.charTyped(e);
	}

	@Override
	public void tick() {
		super.tick();
		if (friends.capturesKeyboard()) {
			//? if >=26.1
			minecraft.textInputManager().startTextInput(this);
		}
	}

	@Override
	public void removed() {
		friends.close();
		//? if >=26.1
		minecraft.textInputManager().stopTextInput();
		super.removed();
	}

	@Override
	public void onClose() {
		close();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
