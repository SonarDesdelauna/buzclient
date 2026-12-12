package dev.buzclient.gui;

import dev.buzclient.core.module.Category;
import dev.buzclient.core.module.Module;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.ColorSetting;
import dev.buzclient.core.setting.KeySetting;
import dev.buzclient.core.setting.ModeSetting;
import dev.buzclient.core.setting.NumberSetting;
import dev.buzclient.core.setting.Setting;
import dev.buzclient.gui.widget.ColorPickerWidget;
import dev.buzclient.gui.widget.KeybindWidget;
import dev.buzclient.gui.widget.ModeWidget;
import dev.buzclient.gui.widget.PillToggle;
import dev.buzclient.gui.widget.SliderWidget;
import dev.buzclient.gui.widget.Widget;
import dev.buzclient.render.Anim;
import dev.buzclient.render.Render2D;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * Elenco scorrevole delle impostazioni di un modulo. Gli interruttori vanno su due colonne,
 * slider / modalità / colori occupano tutta la larghezza, come nei pannelli di configurazione dei client PvP.
 */
public final class SettingsPanel {
	private static final int GAP = 6;

	private final List<Widget> toggles = new ArrayList<>();
	private final List<Widget> rows = new ArrayList<>();
	private final Anim scroll = new Anim(0, 18);
	private Widget captured;
	private float scrollTarget;
	private int x;
	private int y;
	private int w;
	private int h;
	private int contentHeight;

	public SettingsPanel(Module module) {
		for (Setting<?> s : module.settings()) {
			switch (s) {
				case BoolSetting b -> toggles.add(new PillToggle(b.nameKey(), b::get, b::set));
				case NumberSetting n -> rows.add(new SliderWidget(n));
				case ModeSetting m -> rows.add(new ModeWidget(m));
				case KeySetting k -> rows.add(new KeybindWidget(k));
				case ColorSetting c -> rows.add(new ColorPickerWidget(c));
				default -> {
				}
			}
		}
		if (module.category() != Category.CLIENT) {
			rows.add(0, new KeybindWidget(module));
		}
	}

	public void setBounds(int x, int y, int w, int h) {
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
	}

	/** Posiziona i widget in base allo scroll corrente e restituisce l'altezza totale del contenuto. */
	private int layout(int offset) {
		int cy = y + 2 - offset;
		int colW = (w - 8 - GAP) / 2;
		for (int i = 0; i < toggles.size(); i++) {
			Widget t = toggles.get(i);
			t.x = x + (i % 2 == 0 ? 0 : colW + GAP);
			t.y = cy + (i / 2) * (t.height() + 4);
			t.w = colW;
		}
		if (!toggles.isEmpty()) {
			cy += ((toggles.size() + 1) / 2) * 18 + 4;
			cy += 6; // spazio per il separatore
		}
		for (Widget r : rows) {
			r.x = x;
			r.y = cy;
			r.w = w - 8;
			cy += r.height() + 6;
		}
		return cy - (y - offset);
	}

	public void render(GuiGraphicsExtractor g, int mx, int my) {
		contentHeight = layout(0);
		float maxScroll = Math.max(0, contentHeight - h);
		scrollTarget = Math.clamp(scrollTarget, 0, maxScroll);
		scroll.target(scrollTarget);
		int offset = Math.round(Theme.animations() ? scroll.get() : scrollTarget);
		layout(offset);

		g.enableScissor(x, y, x + w, y + h);
		boolean inside = Render2D.inside(mx, my, x, y, w, h);
		int hx = inside ? mx : -1000;
		int hy = inside ? my : -1000;
		for (Widget t : toggles) {
			t.render(g, hx, hy);
		}
		if (!toggles.isEmpty() && !rows.isEmpty()) {
			Widget first = rows.getFirst();
			g.fill(x, first.y - 7, x + w - 8, first.y - 6, Theme.EDGE);
		}
		for (Widget r : rows) {
			r.render(g, hx, hy);
		}
		if (toggles.isEmpty() && rows.isEmpty()) {
			g.text(Theme.font(),
					Component.translatable("buzclient.menu.no_settings").getString(), x, y + 4, Theme.MUTED, false);
		}
		g.disableScissor();

		// barra di scorrimento
		if (maxScroll > 0) {
			float barH = Math.max(16, h * (h / (float) contentHeight));
			float barY = y + (h - barH) * (offset / maxScroll);
			Render2D.roundRect(g, x + w - 3, y, 2, h, 1, Theme.SURFACE);
			Render2D.roundRect(g, x + w - 3, barY, 2, barH, 1, Theme.SURFACE_ACTIVE);
		}
	}

	private List<Widget> all() {
		List<Widget> list = new ArrayList<>(toggles);
		list.addAll(rows);
		return list;
	}

	public boolean mouseClicked(double mx, double my, int button) {
		if (!Render2D.inside(mx, my, x, y, w, h)) {
			// click fuori: toglie il focus ai campi di testo / ai tasti in ascolto
			for (Widget wd : all()) {
				wd.mouseClicked(-1000, -1000, button);
			}
			return false;
		}
		boolean handled = false;
		for (Widget wd : all()) {
			if (!handled && wd.mouseClicked(mx, my, button)) {
				captured = wd;
				handled = true;
			} else if (wd != captured) {
				wd.mouseClicked(-1000, -1000, button);
			}
		}
		return handled;
	}

	public void mouseDragged(double mx, double my, int button) {
		if (captured != null) {
			captured.mouseDragged(mx, my, button);
		}
	}

	public void mouseReleased(double mx, double my, int button) {
		if (captured != null) {
			captured.mouseReleased(mx, my, button);
			captured = null;
		}
	}

	public boolean mouseScrolled(double mx, double my, double amount) {
		if (!Render2D.inside(mx, my, x, y, w, h)) {
			return false;
		}
		scrollTarget -= (float) amount * 20;
		return true;
	}

	public boolean capturesKeyboard() {
		return all().stream().anyMatch(Widget::capturesKeyboard);
	}

	public boolean keyPressed(KeyEvent e) {
		for (Widget wd : all()) {
			if (wd.capturesKeyboard() && wd.keyPressed(e)) {
				return true;
			}
		}
		return false;
	}

	public boolean charTyped(CharacterEvent e) {
		for (Widget wd : all()) {
			if (wd.capturesKeyboard() && wd.charTyped(e)) {
				return true;
			}
		}
		return false;
	}
}
