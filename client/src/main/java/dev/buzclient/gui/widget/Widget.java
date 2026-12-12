package dev.buzclient.gui.widget;

import dev.buzclient.render.Render2D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

/**
 * Base dei widget di BuzClient. Il layout è fatto dal contenitore, che imposta x/y/w prima di disegnare;
 * l'altezza la decide il widget stesso con {@link #height()} (es. il color picker cresce quando si apre).
 */
public abstract class Widget {
	public int x;
	public int y;
	public int w;

	protected static Font font() {
		return dev.buzclient.gui.Theme.font();
	}

	public abstract int height();

	public abstract void render(GuiGraphicsExtractor g, int mouseX, int mouseY);

	public boolean mouseClicked(double mx, double my, int button) {
		return false;
	}

	public void mouseDragged(double mx, double my, int button) {
	}

	public void mouseReleased(double mx, double my, int button) {
	}

	public boolean keyPressed(KeyEvent event) {
		return false;
	}

	public boolean charTyped(CharacterEvent event) {
		return false;
	}

	/** {@code true} se il widget vuole tutti i tasti (es. sta aspettando un tasto da assegnare). */
	public boolean capturesKeyboard() {
		return false;
	}

	public boolean hovered(double mx, double my) {
		return Render2D.inside(mx, my, x, y, w, height());
	}
}
