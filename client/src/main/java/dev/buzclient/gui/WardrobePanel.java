package dev.buzclient.gui;

import dev.buzclient.BuzClient;
import dev.buzclient.cosmetic.Collectible;
import dev.buzclient.cosmetic.Cosmetic;
import dev.buzclient.cosmetic.Cosmetics;
import dev.buzclient.cosmetic.Emote;
import dev.buzclient.cosmetic.Emotes;
import dev.buzclient.cosmetic.Look;
import dev.buzclient.cosmetic.Rarity;
import dev.buzclient.cosmetic.Stage;
import dev.buzclient.cosmetic.Wardrobe;
import dev.buzclient.render.Anim;
import dev.buzclient.render.Colors;
import dev.buzclient.render.Render2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Scheda "Cosmetici" del menu: anteprima 3D del giocatore a sinistra, collezione a destra. */
final class WardrobePanel {
	private static final int CELL = 42;
	private static final int GAP = 5;
	private static final int CHIP_H = 14;
	/** Le schede: un tipo di cosmetico ciascuna, e per ultima quella dei balletti. */
	private static final int TABS = Cosmetic.Slot.values().length + 1;

	private final Font font = Theme.font();
	private final ButtonFx.Group fx = new ButtonFx.Group();
	private final Anim scroll = new Anim(0, 18);
	private float scrollTarget;
	private int tab;
	private List<Collectible> items = load(0);
	private Collectible selected;
	private long selectedAt = System.currentTimeMillis();
	private long shownAt = System.currentTimeMillis();
	private float yaw;
	private boolean turning;
	private double turnFrom;

	private int x;
	private int y;
	private int w;
	private int h;
	private int previewW;
	private int gridX;
	private int gridY;
	private int gridW;
	private int cols;
	private float cellW;

	private static Wardrobe wardrobe() {
		return BuzClient.get().wardrobe();
	}

	private static String tr(String key, Object... args) {
		return Component.translatable(key, args).getString();
	}

	private static List<Collectible> load(int tab) {
		List<Collectible> list = new ArrayList<>();
		if (tab == TABS - 1) {
			list.addAll(Emotes.all());
		} else {
			Cosmetics.all().stream().filter(c -> c.slot() == Cosmetic.Slot.values()[tab]).forEach(list::add);
		}
		// prima quello che si può usare, poi dal più comune al più raro
		list.sort(Comparator.comparing((Collectible c) -> !wardrobe().isUnlocked(c)).thenComparing(Collectible::displayName));
		return list;
	}

	private static String tabLabel(int tab) {
		return tr(tab == TABS - 1 ? "buzclient.wardrobe.emotes" : Cosmetic.Slot.values()[tab].key());
	}

	private void layout(int x, int y, int w, int h) {
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		previewW = Math.clamp(Math.round(w * 0.34f), 84, 150);
		gridX = x + previewW + 8;
		gridW = w - previewW - 8;
		int cx = gridX;
		int rows = 1;
		for (int i = 0; i < TABS; i++) {
			int cw = font.width(tabLabel(i)) + 12;
			if (cx + cw > gridX + gridW && cx > gridX) {
				cx = gridX;
				rows++;
			}
			cx += cw + 3;
		}
		gridY = y + rows * (CHIP_H + 3) + 3;
		cols = Math.max(2, (gridW + GAP) / (CELL + GAP));
		cellW = (gridW - (cols - 1) * GAP) / (float) cols;
	}

	private interface ChipVisitor {
		boolean visit(int tab, int x, int y, int w, String label);
	}

	private boolean chips(ChipVisitor v) {
		int cx = gridX;
		int cy = y;
		for (int i = 0; i < TABS; i++) {
			String label = tabLabel(i);
			int cw = font.width(label) + 12;
			if (cx + cw > gridX + gridW && cx > gridX) {
				cx = gridX;
				cy += CHIP_H + 3;
			}
			if (v.visit(i, cx, cy, cw, label)) {
				return true;
			}
			cx += cw + 3;
		}
		return false;
	}

	// ------------------------------------------------------------------ disegno

	void render(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int h) {
		layout(x, y, w, h);
		drawPreview(g, mx, my);
		chips((i, cx, cy, cw, label) -> {
			ButtonFx f = fx.get("tab" + i, Render2D.inside(mx, my, cx, cy, cw, CHIP_H), tab == i);
			f.box(g, cx, cy, cw, CHIP_H, 7, Colors.lerp(Colors.withAlpha(0xFFFFFF, Math.round(46 * f.hover)), Colors.withAlpha(Theme.accent(), 70), f.active), 0);
			Render2D.label(g, font, label, cx + cw / 2f, cy + 7, 1f, 0f, Colors.lerp(Colors.lerp(Theme.MUTED, Theme.TEXT, f.hover), Theme.accent(), f.active));
			return false;
		});

		int gh = y + h - gridY;
		int rows = (items.size() + cols - 1) / cols;
		scrollTarget = Math.clamp(scrollTarget, 0, Math.max(0, rows * (CELL + GAP) - GAP - gh));
		float offset = Theme.animations() ? Render2D.snap(scroll.target(scrollTarget).get()) : scrollTarget;
		long since = Theme.animations() ? System.currentTimeMillis() - shownAt : 10_000;
		boolean inGrid = Render2D.inside(mx, my, gridX, gridY, gridW, gh);
		Collectible hovered = null;
		g.enableScissor(gridX - 1, gridY, gridX + gridW + 1, y + h);
		for (int i = 0; i < items.size(); i++) {
			float ix = gridX + (i % cols) * (cellW + GAP);
			float iy = gridY + (i / cols) * (CELL + GAP) - offset;
			if (iy + CELL < gridY || iy > y + h) {
				continue;
			}
			iy += (1 - Anim.easeOutCubic((since - i * 12) / 240f)) * 12;
			boolean hot = inGrid && Render2D.inside(mx, my, ix, iy, cellW, CELL);
			drawCell(g, items.get(i), ix, iy, hot);
			if (hot) {
				hovered = items.get(i);
			}
		}
		g.disableScissor();
		if (hovered != null) {
			g.setTooltipForNextFrame(font, Component.literal(hovered.displayName()), mx, my);
		}
	}

	private static boolean inUse(Collectible item) {
		return item instanceof Cosmetic c ? wardrobe().isWorn(c) : wardrobe().inWheel((Emote) item);
	}

	private void drawCell(GuiGraphicsExtractor g, Collectible item, float ix, float iy, boolean hot) {
		boolean unlocked = wardrobe().isUnlocked(item);
		boolean used = inUse(item);
		ButtonFx f = fx.get(item, hot, used);
		// tutti gratis: niente colori di rarità, solo grigi
		int rarity = 0xFF9A9AA0;
		f.boxInside(g, ix, iy, cellW, CELL, 5, Colors.withAlpha(rarity, Math.round((unlocked ? 34 : 16) + 34 * f.hover + 26 * f.active)),
				Colors.lerp(Colors.withAlpha(rarity, unlocked ? 90 : 40), Theme.accent(), Math.max(f.active, selected == item ? 0.8f : 0)));
		CollectibleIcons.draw(g, item, ix + cellW / 2, iy + CELL / 2f - 1, 34 + 4 * f.hover - 4 * f.press, unlocked ? 0xFFFFFFFF : 0xB08890A8);
		Render2D.roundRect(g, ix + 6, iy + CELL - 4, cellW - 12, 1.5f, 0.75f, Colors.withAlpha(rarity, unlocked ? 255 : 110));
		if (!unlocked) {
			drawLock(g, ix + cellW - 8, iy + 8, Theme.MUTED);
		} else if (f.active > 0.02f) {
			Render2D.circle(g, ix + cellW - 7, iy + 7, 3.2f * f.active, Theme.accent());
			Render2D.circle(g, ix + cellW - 7, iy + 7, 1.3f * f.active, Colors.readableTextOn(Theme.accent()));
		}
	}

	static void drawLock(GuiGraphicsExtractor g, float cx, float cy, int color) {
		Render2D.roundOutline(g, cx - 2, cy - 4, 4, 5, 2, 0.75f, color);
		Render2D.roundRect(g, cx - 3, cy - 1, 6, 4.5f, 1, color);
	}

	/** Etichetta colorata con il grado. */
	static void drawRarity(GuiGraphicsExtractor g, Rarity rarity, float cx, float cy, float alpha) {
		Font font = Theme.font();
		String label = rarity.label();
		float lw = font.width(label) + 12;
		int color = Colors.fade(rarity.color, alpha);
		Render2D.roundRect(g, cx - lw / 2, cy - 6, lw, 12, 6, color);
		Render2D.label(g, font, label, cx, cy, 1f, 0f, Colors.fade(Colors.readableTextOn(rarity.color), alpha));
	}

	private void drawPreview(GuiGraphicsExtractor g, int mx, int my) {
		int glow = Theme.accent();
		Render2D.roundRect(g, x, y, previewW, h, 6, 0x40000000);
		Render2D.roundOutline(g, x, y, previewW, h, 6, 0.5f, Theme.EDGE);
		int stageH = h - 52;
		TitleTheme.drawGlow(g, x + previewW / 2f, y + stageH * 0.55f, previewW * 0.98f, stageH * 0.9f, Colors.withAlpha(glow, 70));

		Cosmetic tried = selected instanceof Cosmetic c ? c : null;
		List<Cosmetic> worn = tried == null ? wardrobe().worn() : wardrobe().wornWith(tried);
		Emote emote = selected instanceof Emote e ? e : null;
		float t = (System.currentTimeMillis() - selectedAt) / 1000f;
		Look look = new Look(worn, emote, t, Math.min(1, t * 4 + 0.01f));
		float base = tried != null && tried.slot() == Cosmetic.Slot.BACK ? 180 : emote != null ? emote.previewYaw() : 0;
		float sway = Theme.animations() && emote == null ? 24 * (float) Math.sin(t * 0.8f) : 0;
		g.enableScissor(x + 1, y + 1, x + previewW - 1, y + stageH);
		Stage.player(g, OwnSkin.get(), look, base + sway + yaw, 8, x + 1, y + 14, x + previewW - 1, y + stageH, Math.min((stageH - 14) / 2.75f, previewW / (base == 180 && tried != null || tried != null && tried.slot() == Cosmetic.Slot.SHOULDER ? 2.7f : 1.9f)));
		g.disableScissor();

		float cx = x + previewW / 2f;
		if (selected == null) {
			Render2D.label(g, font, Render2D.ellipsize(font, tr("buzclient.wardrobe.hint"), previewW - 8), cx, y + h - 26, 1f, 0f, Theme.MUTED);
			return;
		}
		Render2D.label(g, font, Render2D.ellipsize(font, selected.displayName(), previewW - 8), cx, y + h - 36, 1f, 0f, Theme.TEXT);
		boolean enabled = wardrobe().isUnlocked(selected);
		ButtonFx f = fx.get("action", enabled && Render2D.inside(mx, my, x + 5, y + h - 20, previewW - 10, 15));
		boolean full = selected instanceof Emote && !inUse(selected) && wardrobe().wheelFull();
		f.button(g, x + 5, y + h - 20, previewW - 10, 15, enabled && !full && !inUse(selected));
		int color = !enabled || full ? Theme.MUTED : inUse(selected) ? Theme.TEXT : Colors.readableTextOn(Theme.accent());
		Render2D.label(g, font, Render2D.ellipsize(font, actionLabel(), previewW - 16), cx, y + h - 12.5f, 1f, 0f, color);
	}

	private String actionLabel() {
		if (selected instanceof Emote) {
			return tr(inUse(selected) ? "buzclient.wardrobe.wheel_remove" : wardrobe().wheelFull() ? "buzclient.wardrobe.wheel_full" : "buzclient.wardrobe.wheel_add");
		}
		return tr(inUse(selected) ? "buzclient.wardrobe.unequip" : "buzclient.wardrobe.equip");
	}

	// ------------------------------------------------------------------ input

	private void use(Collectible item) {
		if (item instanceof Cosmetic c) {
			wardrobe().toggle(c);
		} else {
			wardrobe().toggle((Emote) item);
		}
	}

	boolean mouseClicked(double mx, double my) {
		if (chips((i, cx, cy, cw, label) -> {
			if (!Render2D.inside(mx, my, cx, cy, cw, CHIP_H)) {
				return false;
			}
			tab = i;
			items = load(i);
			scrollTarget = 0;
			shownAt = System.currentTimeMillis();
			return true;
		})) {
			return true;
		}
		if (selected != null && Render2D.inside(mx, my, x + 5, y + h - 20, previewW - 10, 15)) {
			use(selected);
			return true;
		}
		if (Render2D.inside(mx, my, x, y, previewW, h - 52)) {
			turning = true;
			turnFrom = mx;
			return true;
		}
		if (Render2D.inside(mx, my, gridX, gridY, gridW, y + h - gridY)) {
			for (int i = 0; i < items.size(); i++) {
				float ix = gridX + (i % cols) * (cellW + GAP);
				float iy = gridY + (i / cols) * (CELL + GAP) - scroll.target();
				if (Render2D.inside(mx, my, ix, iy, cellW, CELL)) {
					Collectible item = items.get(i);
					// i cosmetici si indossano con un clic; i balletti si guardano e si aggiungono col pulsante
					if (item instanceof Cosmetic c && (!wardrobe().isWorn(c) || selected == c)) {
						wardrobe().toggle(c);
					}
					if (selected != item) {
						yaw = 0;
					}
					selected = item instanceof Cosmetic c && wardrobe().isUnlocked(c) && !wardrobe().isWorn(c) ? null : item;
					selectedAt = System.currentTimeMillis();
					return true;
				}
			}
		}
		return false;
	}

	void mouseDragged(double mx) {
		if (turning) {
			yaw += (float) (mx - turnFrom) * 1.6f;
			turnFrom = mx;
		}
	}

	void mouseReleased() {
		turning = false;
	}

	void mouseScrolled(double amount) {
		scrollTarget -= (float) amount * 28;
	}

	/** Solo per le prove visive. */
	void debugShow(int tab, Collectible item) {
		this.tab = tab;
		items = load(tab);
		selected = item;
		selectedAt = System.currentTimeMillis();
	}
}
