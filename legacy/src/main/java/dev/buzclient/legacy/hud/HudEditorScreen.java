package dev.buzclient.legacy.hud;

import dev.buzclient.legacy.BuzLegacy;
import dev.buzclient.legacy.Config;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.Window;

/** Editor della HUD: trascina gli elementi, clic destro per accenderli o spegnerli, Esc per salvare. */
public final class HudEditorScreen extends Screen {
	private Hud.Element dragging;
	private int grabX;
	private int grabY;

	@Override
	public void init() {
		buttons.clear();
		buttons.add(new net.minecraft.client.gui.widget.ButtonWidget(0, width / 2 - 60, height / 2 + 12, 120, 20, dev.buzclient.legacy.Lang.get("buzclient.pvp.title")));
	}

	@Override
	protected void buttonClicked(net.minecraft.client.gui.widget.ButtonWidget b) {
		client.setScreen(new dev.buzclient.legacy.PvpSettingsScreen(this));
	}

	@Override
	public void render(int mouseX, int mouseY, float tickDelta) {
		DrawableHelper.fill(0, 0, width, height, 0x50000000);
		Hud.render(client, true);
		Window w = new Window(client);
		for (Hud.Element e : Hud.ELEMENTS) {
			int ew = e.width(client, true);
			if (ew <= 0) {
				continue;
			}
			int[] p = e.position(client, w, true);
			boolean on = BuzLegacy.config().enabled(e.id);
			boolean hover = inside(mouseX, mouseY, e, p);
			if (!on) {
				DrawableHelper.fill(p[0], p[1], p[0] + ew, p[1] + e.height(client, true), 0xA0300000);
			}
			outline(p[0], p[1], ew, e.height(client, true), hover || e == dragging ? Hud.ACCENT : on ? 0x80FFFFFF : 0x80FF5555);
		}
		String hint = "Trascina per spostare · Clic destro: accendi/spegni · Esc per salvare";
		drawCenteredString(textRenderer, hint, width / 2, height / 2 - 4, 0xFFFFFFFF);
		super.render(mouseX, mouseY, tickDelta);
	}

	private static void outline(int x, int y, int w, int h, int c) {
		DrawableHelper.fill(x - 1, y - 1, x + w + 1, y, c);
		DrawableHelper.fill(x - 1, y + h, x + w + 1, y + h + 1, c);
		DrawableHelper.fill(x - 1, y, x, y + h, c);
		DrawableHelper.fill(x + w, y, x + w + 1, y + h, c);
	}

	private boolean inside(int mx, int my, Hud.Element e, int[] p) {
		return mx >= p[0] && my >= p[1] && mx < p[0] + e.width(client, true) && my < p[1] + e.height(client, true);
	}

	private Hud.Element at(int mx, int my, int[][] pos) {
		Window w = new Window(client);
		for (int i = Hud.ELEMENTS.size() - 1; i >= 0; i--) {
			Hud.Element e = Hud.ELEMENTS.get(i);
			if (e.width(client, true) <= 0) {
				continue;
			}
			int[] p = e.position(client, w, true);
			if (inside(mx, my, e, p)) {
				pos[0] = p;
				return e;
			}
		}
		return null;
	}

	@Override
	protected void mouseClicked(int mouseX, int mouseY, int button) {
		super.mouseClicked(mouseX, mouseY, button);
		int[][] pos = new int[1][];
		Hud.Element e = at(mouseX, mouseY, pos);
		if (e == null) {
			return;
		}
		if (button == 0) {
			dragging = e;
			grabX = mouseX - pos[0][0];
			grabY = mouseY - pos[0][1];
		} else if (button == 1) {
			Config.Element c = BuzLegacy.config().element(e.id);
			c.enabled = !c.enabled;
		}
	}

	@Override
	protected void mouseDragged(int mouseX, int mouseY, int button, long time) {
		if (dragging != null) {
			Config.Element c = BuzLegacy.config().element(dragging.id);
			c.x = (mouseX - grabX) / (float) width;
			c.y = (mouseY - grabY) / (float) height;
		}
	}

	@Override
	protected void mouseReleased(int mouseX, int mouseY, int button) {
		dragging = null;
	}

	@Override
	public void removed() {
		BuzLegacy.config().save();
	}

	@Override
	public boolean shouldPauseGame() {
		return false;
	}
}
