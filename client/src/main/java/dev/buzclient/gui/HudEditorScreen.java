package dev.buzclient.gui;

import dev.buzclient.render.MouseButtons;
import dev.buzclient.BuzClient;
import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudModule;
import dev.buzclient.core.hud.Snapping;
import dev.buzclient.core.setting.NumberSetting;
import dev.buzclient.render.Colors;
import dev.buzclient.render.Render2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Editor dell'HUD: trascina gli elementi, rotella = scala, tasto destro = impostazioni,
 * aggancio a bordi/centro/altri elementi con linee guida, Ctrl+Z / Ctrl+Y, frecce = sposta di 1 px, G = griglia.
 */
public final class HudEditorScreen extends Screen implements ScreenTransitions.Closing {
	/** Nasconde Screen.font: le schermate di BuzClient usano il font dell'interfaccia (Inter). */
	private final net.minecraft.client.gui.Font font = dev.buzclient.gui.Theme.font();

	private static final int SNAP = 4;
	private static final int GRID = 10;
	private static final int KEY_ESCAPE = com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
	private static final int KEY_Z = com.mojang.blaze3d.platform.InputConstants.KEY_Z;
	private static final int KEY_Y = com.mojang.blaze3d.platform.InputConstants.KEY_Y;
	private static final int KEY_G = com.mojang.blaze3d.platform.InputConstants.KEY_G;
	private static final int KEY_R = com.mojang.blaze3d.platform.InputConstants.KEY_R;
	private static final int KEY_RIGHT = com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT;
	private static final int KEY_LEFT = com.mojang.blaze3d.platform.InputConstants.KEY_LEFT;
	private static final int KEY_DOWN = com.mojang.blaze3d.platform.InputConstants.KEY_DOWN;
	private static final int KEY_UP = com.mojang.blaze3d.platform.InputConstants.KEY_UP;

	private record Snapshot(HudAnchor anchor, float x, float y, double scale) {
	}

	private final Screen parent;
	private final Deque<Map<String, Snapshot>> undo = new ArrayDeque<>();
	private final Deque<Map<String, Snapshot>> redo = new ArrayDeque<>();
	private HudModule selected;
	private boolean dragging;
	private int grabDx;
	private int grabDy;
	private int guideX = -1;
	private int guideY = -1;
	private boolean showGrid;

	public HudEditorScreen(Screen parent) {
		super(Component.translatable("buzclient.hud_editor.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		HudModule.setEditing(true);
	}

	@Override
	public void removed() {
		HudModule.setEditing(false);
		ScreenTransitions.start(this);
	}

	private List<HudModule> huds() {
		return BuzClient.get().modules().ofType(HudModule.class).stream().filter(HudModule::isEnabled).toList();
	}

	private int[] bounds(HudModule m) {
		int w = m.scaledWidth(minecraft);
		int h = m.scaledHeight(minecraft);
		return new int[] {m.position().resolveX(width, w), m.position().resolveY(height, h), w, h};
	}

	private HudModule at(double mx, double my) {
		List<HudModule> list = huds();
		for (int i = list.size() - 1; i >= 0; i--) {
			int[] b = bounds(list.get(i));
			if (Render2D.inside(mx, my, b[0], b[1], b[2], b[3])) {
				return list.get(i);
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ annulla / ripristina

	private Map<String, Snapshot> snapshot() {
		Map<String, Snapshot> map = new HashMap<>();
		for (HudModule m : BuzClient.get().modules().ofType(HudModule.class)) {
			map.put(m.id(), new Snapshot(m.position().anchor(), m.position().offsetX(), m.position().offsetY(), scaleOf(m).get()));
		}
		return map;
	}

	private static NumberSetting scaleOf(HudModule m) {
		return (NumberSetting) m.setting("scale");
	}

	private void pushUndo() {
		undo.push(snapshot());
		if (undo.size() > 100) {
			undo.removeLast();
		}
		redo.clear();
	}

	private void restore(Map<String, Snapshot> snap) {
		for (HudModule m : BuzClient.get().modules().ofType(HudModule.class)) {
			Snapshot s = snap.get(m.id());
			if (s != null) {
				m.position().set(s.anchor(), s.x(), s.y());
				scaleOf(m).set(s.scale());
				m.markChanged();
			}
		}
	}

	// ------------------------------------------------------------------ rendering

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (minecraft.level == null) {
			TitleTheme.drawBackground(g, width, height, mouseX, mouseY);
			extractBlurredBackground(g);
		}
		g.fill(0, 0, width, height, 0x50000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		if (showGrid) {
			for (int x = 0; x < width; x += GRID) {
				g.fill(x, 0, x + 1, height, 0x14FFFFFF);
			}
			for (int y = 0; y < height; y += GRID) {
				g.fill(0, y, width, y + 1, 0x14FFFFFF);
			}
		}
		// assi centrali tenui
		g.fill(width / 2, 0, width / 2 + 1, height, 0x10FFFFFF);
		g.fill(0, height / 2, width, height / 2 + 1, 0x10FFFFFF);

		HudModule hovered = dragging ? selected : at(mx, my);
		for (HudModule m : huds()) {
			int[] b = bounds(m);
			try {
				m.render(g, minecraft, true);
			} catch (RuntimeException ignored) {
				// in anteprima un modulo che fallisce viene solo saltato
			}
			boolean sel = m == selected;
			int color = sel ? Theme.accent() : m == hovered ? Colors.withAlpha(Theme.accent(), 150) : 0x60FFFFFF;
			Render2D.roundOutline(g, b[0] - 1, b[1] - 1, b[2] + 2, b[3] + 2, 2, sel ? 1f : 0.5f, color);
			if (m == hovered || sel) {
				String name = Component.translatable(m.nameKey()).getString();
				// a destra del box se c'è spazio (non copre gli elementi impilati), altrimenti sopra/sotto
				int lw = font.width(name) + 6;
				int lx;
				int ly;
				if (b[0] + b[2] + 4 + lw <= width) {
					lx = b[0] + b[2] + 4;
					ly = b[1];
				} else {
					lx = b[0] - 1;
					ly = b[1] - 11 < 0 ? b[1] + b[3] + 2 : b[1] - 11;
				}
				Render2D.roundRect(g, lx, ly, lw, 10, 2, Theme.TOOLTIP);
				g.text(font, name, lx + 3, ly + 1, Theme.TEXT, false);
			}
		}

		if (dragging) {
			if (guideX >= 0) {
				g.fill(guideX, 0, guideX + 1, height, Theme.accent());
			}
			if (guideY >= 0) {
				g.fill(0, guideY, width, guideY + 1, Theme.accent());
			}
		}

		float t = Theme.animations() ? dev.buzclient.render.Anim.easeOutCubic(open.target(1).get()) : 1f;
		drawBars(g, mx, my, 1 - t);
	}

	private final dev.buzclient.render.Anim open = new dev.buzclient.render.Anim(0, 12);

	/** Gli elementi dell'HUD restano dove sono: escono solo il pulsante (in alto) e l'aiuto (in basso). */
	@Override
	public void extractClosing(GuiGraphicsExtractor g, float t) {
		drawBars(g, -1000, -1000, t);
	}

	private void drawBars(GuiGraphicsExtractor g, int mx, int my, float out) {
		g.pose().pushMatrix();
		g.pose().translate(0, out * 30);
		String help = Component.translatable("buzclient.hud_editor.help").getString();
		int hw = font.width(help) + 14;
		Render2D.roundRect(g, (width - hw) / 2f, height - 22, hw, 15, 4, Theme.TOOLTIP);
		Render2D.label(g, font, help, width / 2f, height - 14.5f, 1f, 0f, Theme.TEXT);

		g.pose().popMatrix();

		// pulsante "Fine"
		g.pose().pushMatrix();
		g.pose().translate(0, -out * 30);
		String done = Component.translatable("buzclient.hud_editor.done").getString();
		int dw = 50;
		int dx = (width - dw) / 2;
		boolean hot = Render2D.inside(mx, my, dx, 8, dw, 16);
		doneFx.update(hot).button(g, dx, 8, dw, 16, true);
		Render2D.label(g, font, done, dx + dw / 2f, 16, 1f, 0f, Colors.readableTextOn(Theme.accent()));
		g.pose().popMatrix();
	}

	private final ButtonFx doneFx = new ButtonFx();

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		double mx = e.x();
		double my = e.y();
		if (Render2D.inside(mx, my, (width - 50) / 2f, 8, 50, 16)) {
			onClose();
			return true;
		}
		HudModule m = at(mx, my);
		if (m == null) {
			selected = null;
			return super.mouseClicked(e, doubleClick);
		}
		selected = m;
		if (MouseButtons.fromInput(e.button()) == 1) {
			minecraft.gui.setScreen(new BuzMenuScreen(this, m));
			return true;
		}
		if (MouseButtons.fromInput(e.button()) == 0) {
			pushUndo();
			int[] b = bounds(m);
			grabDx = (int) mx - b[0];
			grabDy = (int) my - b[1];
			dragging = true;
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (!dragging || selected == null) {
			return super.mouseDragged(e, dx, dy);
		}
		int[] b = bounds(selected);
		int nx = (int) e.x() - grabDx;
		int ny = (int) e.y() - grabDy;
		guideX = -1;
		guideY = -1;
		if (!e.hasAltDown()) { // Alt tenuto = niente aggancio
			List<Integer> gx = new ArrayList<>(List.of(0, width / 2, width));
			List<Integer> gy = new ArrayList<>(List.of(0, height / 2, height));
			for (HudModule o : huds()) {
				if (o == selected) {
					continue;
				}
				int[] ob = bounds(o);
				gx.addAll(List.of(ob[0], ob[0] + ob[2] / 2, ob[0] + ob[2]));
				gy.addAll(List.of(ob[1], ob[1] + ob[3] / 2, ob[1] + ob[3]));
			}
			Snapping.Result sx = Snapping.snap(nx, b[2], gx, SNAP);
			Snapping.Result sy = Snapping.snap(ny, b[3], gy, SNAP);
			nx = sx.position();
			ny = sy.position();
			guideX = sx.guide();
			guideY = sy.guide();
			if (showGrid && guideX < 0) {
				nx = Math.round(nx / (float) GRID) * GRID;
			}
			if (showGrid && guideY < 0) {
				ny = Math.round(ny / (float) GRID) * GRID;
			}
		}
		nx = Math.clamp(nx, 0, Math.max(0, width - b[2]));
		ny = Math.clamp(ny, 0, Math.max(0, height - b[3]));
		selected.position().setFromAbsolute(nx, ny, b[2], b[3], width, height);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (dragging && selected != null) {
			selected.markChanged();
		}
		dragging = false;
		guideX = -1;
		guideY = -1;
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
		HudModule m = at(mx, my);
		if (m == null) {
			return false;
		}
		pushUndo();
		NumberSetting scale = scaleOf(m);
		scale.set(scale.get() + (vertical > 0 ? 0.05 : -0.05));
		selected = m;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		int key = e.key();
		if (key == KEY_ESCAPE) {
			onClose();
			return true;
		}
		if (e.hasControlDown() && key == KEY_Z && !undo.isEmpty()) {
			redo.push(snapshot());
			restore(undo.pop());
			return true;
		}
		if (e.hasControlDown() && key == KEY_Y && !redo.isEmpty()) {
			undo.push(snapshot());
			restore(redo.pop());
			return true;
		}
		if (key == KEY_G) {
			showGrid = !showGrid;
			return true;
		}
		if (selected != null && key == KEY_R) {
			pushUndo();
			scaleOf(selected).reset();
			return true;
		}
		if (selected != null && (key == KEY_LEFT || key == KEY_RIGHT || key == KEY_UP || key == KEY_DOWN)) {
			pushUndo();
			int[] b = bounds(selected);
			int step = e.hasShiftDown() ? 10 : 1;
			int nx = b[0] + (key == KEY_LEFT ? -step : key == KEY_RIGHT ? step : 0);
			int ny = b[1] + (key == KEY_UP ? -step : key == KEY_DOWN ? step : 0);
			selected.position().setFromAbsolute(nx, ny, b[2], b[3], width, height);
			selected.markChanged();
			return true;
		}
		return super.keyPressed(e);
	}

	@Override
	public void onClose() {
		BuzClient.get().config().saveNow();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
