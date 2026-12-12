package dev.buzclient.gui;

import dev.buzclient.render.MouseButtons;
import dev.buzclient.BuzClient;
import dev.buzclient.core.config.ConfigManager;
import dev.buzclient.core.module.Category;
import dev.buzclient.core.module.Module;
import dev.buzclient.gui.widget.PillToggle;
import dev.buzclient.gui.widget.TextField;
import dev.buzclient.render.Anim;
import dev.buzclient.render.Colors;
import dev.buzclient.render.Render2D;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Menu principale di BuzClient (Shift destro).
 * <pre>
 * ┌ logo BUZCLIENT ─────── [ MOD ] [ IMPOSTAZIONI ] ─────────── [×] ┐
 * │ PROFILI      │  Tutti  HUD  PvP  Visivi …         [ cerca…   ]  │
 * │ ▌default     │  ┌card┐ ┌card┐ ┌card┐                            │
 * │  pvp         │  │ ON │ │OFF │ │ ON │   (click = impostazioni)   │
 * │ + nuovo      │  └────┘ └────┘ └────┘                            │
 * │ [MODIFICA HUD]                                                   │
 * └──────────────────────────────────────────────────────────────────┘
 * </pre>
 */
public final class BuzMenuScreen extends Screen implements ScreenTransitions.Closing {
	/** Nasconde Screen.font: le schermate di BuzClient usano il font dell'interfaccia (Inter). */
	private final net.minecraft.client.gui.Font font = dev.buzclient.gui.Theme.font();

	private static final int HEADER_H = 26;
	private static final int SIDEBAR_W = 104;
	private static final int CARD_H = 34;
	private static final int CARD_GAP = 6;
	private static final int KEY_ESCAPE = com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
	private static final int KEY_F = com.mojang.blaze3d.platform.InputConstants.KEY_F;

	private static final float NAV_MS = 280;
	private static final int TITLE_ICON = 16;

	private enum Tab { MODS, COSMETICS, SETTINGS }

	private record View(Tab tab, Module editing, SettingsPanel panel) {
	}

	private final Screen parent;
	private final Anim open = new Anim(0, 14);
	private final Anim gridScroll = new Anim(0, 18);
	private final dev.buzclient.render.Anim tabX = new dev.buzclient.render.Anim(0, 14);
	private final dev.buzclient.render.Anim tabW = new dev.buzclient.render.Anim(0, 14);
	private final ButtonFx.Group fx = new ButtonFx.Group();
	private final Map<Module, Anim> pillAnim = new HashMap<>();
	/** Inizio dell'entrata a cascata delle card (apertura del menu o cambio di filtro). */
	private long gridSince = System.currentTimeMillis();
	private Object gridView;
	private final TextField search = new TextField("buzclient.menu.search", 32);
	private Tab tab = Tab.MODS;
	private final WardrobePanel wardrobe = new WardrobePanel();
	private Category filter;
	private Module editing;
	private SettingsPanel panel;
	/** Vista che sta uscendo durante il passaggio griglia / impostazioni; null se non c'è nessuna transizione. */
	private View leaving;
	private int navDir;
	private long navSince;
	/** Mod la cui icona vola tra la card e il titolo delle impostazioni. */
	private Module flying;
	private boolean flyCardSeen;
	private float flyCardX;
	private float flyCardY;
	private float gridScrollTarget;
	private int gridContentH;
	private String toast;
	private long toastUntil;

	// geometria calcolata a ogni frame
	private int px;
	private int py;
	private int pw;
	private int ph;

	public BuzMenuScreen(Screen parent) {
		this(parent, null);
	}

	/** Apre il menu direttamente sulle impostazioni di un modulo (es. dal clic destro nell'editor HUD). */
	public BuzMenuScreen(Screen parent, Module edit) {
		super(Component.translatable("buzclient.menu.title"));
		this.parent = parent;
		if (edit != null) {
			openSettings(edit);
		}
	}

	/** Solo per le prove visive: apre la scheda dei cosmetici su un oggetto. */
	public BuzMenuScreen debugWardrobe(int wardrobeTab, dev.buzclient.cosmetic.Collectible item) {
		tab = Tab.COSMETICS;
		wardrobe.debugShow(wardrobeTab, item);
		return this;
	}

	private static BuzClient client() {
		return BuzClient.get();
	}

	private void openSettings(Module m) {
		editing = m;
		panel = new SettingsPanel(m);
	}

	/** Da chiamare prima di cambiare vista: {@code dir} 1 = avanti (entra da destra), -1 = indietro. */
	private void navigate(int dir, Module icon) {
		leaving = Theme.animations() ? new View(tab, editing, panel) : null;
		navDir = dir;
		navSince = System.currentTimeMillis();
		flying = leaving == null ? null : icon;
	}

	private void closeSettings() {
		navigate(-1, editing);
		editing = null;
		panel = tab == Tab.SETTINGS ? new SettingsPanel(client().clientSettings()) : null;
	}

	private void switchTab(Tab t) {
		if (t == tab && editing == null) {
			return;
		}
		navigate(t.ordinal() > tab.ordinal() ? 1 : -1, t == Tab.MODS ? editing : null);
		tab = t;
		editing = null;
		panel = t == Tab.SETTINGS ? new SettingsPanel(client().clientSettings()) : null;
	}

	private String[] tabLabels() {
		return new String[] {tr("buzclient.menu.tab.mods"), tr("buzclient.menu.tab.cosmetics"), tr("buzclient.menu.tab.settings")};
	}

	private void showToast(String key) {
		toast = Component.translatable(key).getString();
		toastUntil = System.currentTimeMillis() + 2200;
	}

	private List<Module> visibleModules() {
		return client().modules().search(search.value(), k -> Component.translatable(k).getString()).stream()
				.filter(m -> m.category() != Category.CLIENT)
				.filter(m -> filter == null || m.category() == filter)
				.toList();
	}

	// ------------------------------------------------------------------ rendering

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (minecraft.level == null) {
			TitleTheme.drawBackground(g, width, height, mouseX, mouseY);
		}
		if (Theme.blur()) {
			extractBlurredBackground(g);
		}
		g.fill(0, 0, width, height, 0x66000000);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		pw = Math.clamp(width - 30, 340, 580);
		ph = Math.clamp(height - 30, 210, 330);
		px = (width - pw) / 2;
		py = (height - ph) / 2;

		float t = Theme.animations() ? Anim.easeOutCubic(open.target(1).get()) : 1f;
		g.pose().pushMatrix();
		float scale = 0.96f + 0.04f * t;
		g.pose().translate(width / 2f, height / 2f + (1 - t) * 40);
		g.pose().scale(scale, scale);
		g.pose().translate(-width / 2f, -height / 2f);

		Render2D.shadow(g, px, py, pw, ph, 8, 6, 120);
		Render2D.roundRect(g, px, py, pw, ph, 8, Theme.panel());
		Render2D.roundOutline(g, px, py, pw, ph, 8, 0.5f, Theme.EDGE);

		drawHeader(g, mx, my);
		drawSidebar(g, mx, my);
		int cx = px + SIDEBAR_W + 10;
		int cy = py + HEADER_H + 8;
		int cw = pw - SIDEBAR_W - 18;
		int ch = ph - HEADER_H - 14;
		float nav = leaving == null ? 1 : (System.currentTimeMillis() - navSince) / NAV_MS;
		if (nav >= 1) {
			leaving = null;
			flying = null;
			drawView(g, mx, my, cx, cy, cw, ch);
		} else {
			drawTransition(g, Anim.easeOutCubic(nav), cx, cy, cw, ch);
		}
		g.pose().popMatrix();

		if (toast != null && System.currentTimeMillis() < toastUntil) {
			int tw = font.width(toast) + 16;
			Render2D.roundRect(g, (width - tw) / 2f, py + ph + 6, tw, 16, 4, Theme.TOOLTIP);
			Render2D.label(g, font, toast, width / 2f, py + ph + 14, 1f, 0f, Theme.TEXT);
		}
	}

	private void drawView(GuiGraphicsExtractor g, int mx, int my, int cx, int cy, int cw, int ch) {
		if (editing != null) {
			drawModuleSettings(g, mx, my, cx, cy, cw, ch);
		} else if (tab == Tab.SETTINGS) {
			drawClientSettings(g, mx, my, cx, cy, cw, ch);
		} else if (tab == Tab.COSMETICS) {
			wardrobe.render(g, mx, my, cx, cy, cw, ch);

		} else {
			drawGrid(g, mx, my, cx, cy, cw, ch);
		}
	}

	/** La vista nuova spinge fuori la vecchia; l'icona della mod vola dalla card al titolo (e viceversa). */
	private void drawTransition(GuiGraphicsExtractor g, float e, int cx, int cy, int cw, int ch) {
		int left = px + SIDEBAR_W + 1;
		int dist = px + pw - left;
		View next = new View(tab, editing, panel);
		flyCardSeen = false;
		g.enableScissor(left, py + HEADER_H + 1, px + pw, py + ph - 1);
		// la griglia per prima: è lei a dire dove si trova la card
		boolean leavingFirst = leaving.editing == null;
		for (int i = 0; i < 2; i++) {
			boolean old = leavingFirst == (i == 0);
			show(old ? leaving : next);
			g.pose().pushMatrix();
			g.pose().translate(Render2D.snap(old ? -navDir * e * dist : navDir * (1 - e) * dist), 0);
			drawView(g, -1000, -1000, cx, cy, cw, ch);
			g.pose().popMatrix();
		}
		show(next);
		if (flying != null && flyCardSeen) {
			float k = navDir > 0 ? e : 1 - e;
			float x = flyCardX + (cx + 20 + TITLE_ICON / 2f - flyCardX) * k;
			float y = flyCardY + (cy + 7 - flyCardY) * k;
			drawModIcon(g, flying, x, y, 22 + (TITLE_ICON - 22) * k);
		}
		g.disableScissor();
	}

	private void show(View v) {
		tab = v.tab;
		editing = v.editing;
		panel = v.panel;
	}

	/** Icona della mod nel suo riquadro, accesa se la mod è attiva. */
	private void drawModIcon(GuiGraphicsExtractor g, Module m, float x, float y, float size) {
		int color = Colors.lerp(Theme.FAINT, Theme.accent(), pill(m));
		Render2D.roundRect(g, x - size / 2, y - size / 2, size, size, 5 * size / 22, Colors.withAlpha(color, 45));
		Identifier icon = ModIcons.icon(m.id());
		if (icon != null) {
			UiIcons.draw(g, icon, x, y, 14, color, size / 22, 0f);
		}
	}

	private void drawHeader(GuiGraphicsExtractor g, int mx, int my) {
		g.fill(px + 8, py + HEADER_H, px + pw - 8, py + HEADER_H + 1, Theme.EDGE);

		UiIcons.draw(g, UiIcons.LOGO, px + 15, py + 13, 14, 0xFFFFFFFF);
		g.text(font, "BuzClient", px + 27, py + 9, Theme.TEXT, false);

		// schede
		String[] labels = tabLabels();
		Tab[] tabs = Tab.values();
		float total = 0;
		float[] widths = new float[labels.length];
		for (int i = 0; i < labels.length; i++) {
			widths[i] = font.width(labels[i]) + 16;
			total += widths[i] + 6;
		}
		float tx = Math.max(px + 31 + font.width("BuzClient"), Math.round(px + (pw - total + 6) / 2f));
		// controllo a segmenti: una pista scura e la pillola chiara che scivola sotto la scheda scelta
		Render2D.roundRect(g, tx - 2, py + 4, total - 6 + 4, 18, 9, Theme.SURFACE);
		float ax = tx;
		float[] starts = new float[labels.length];
		for (int i = 0; i < labels.length; i++) {
			starts[i] = ax;
			ax += widths[i] + 6;
		}
		int sel = tab.ordinal();
		if (tabW.target() == 0) {
			tabX.snap(starts[sel]);
			tabW.snap(widths[sel]);
		}
		tabX.target(starts[sel]);
		tabW.target(widths[sel]);
		float pillX = Theme.animations() ? tabX.get() : tabX.target();
		float pillW = Theme.animations() ? tabW.get() : tabW.target();
		Render2D.roundRect(g, pillX, py + 6, pillW, 14, 7, Theme.accent());
		for (int i = 0; i < labels.length; i++) {
			boolean active = tab == tabs[i];
			boolean hot = Render2D.inside(mx, my, tx, py + 6, widths[i], 14);
			ButtonFx f = fx.get(tabs[i], hot, active);
			if (!active && f.hover > 0.01f) {
				Render2D.roundRect(g, tx, py + 6, widths[i], 14, 7, Colors.withAlpha(0xFFFFFF, Math.round(22 * f.hover)));
			}
			// il testo è scuro dove c'è la pillola
			float cover = Math.clamp((Math.min(pillX + pillW, tx + widths[i]) - Math.max(pillX, tx)) / Math.max(1f, widths[i]), 0f, 1f);
			int idle = Colors.lerp(Theme.MUTED, Theme.TEXT, f.hover);
			Render2D.label(g, font, labels[i], tx + widths[i] / 2f, py + 13, 1f, 0f, Colors.lerp(idle, Colors.readableTextOn(Theme.accent()), cover));
			tx += widths[i] + 6;
		}

		// chiudi
		int bx = px + pw - 20;
		boolean hot = Render2D.inside(mx, my, bx, py + 6, 14, 14);
		ButtonFx f = fx.get("close", hot);
		f.box(g, bx, py + 6, 14, 14, 7, Colors.lerp(Theme.SURFACE, Theme.OFF, f.hover), 0);
		UiIcons.draw(g, UiIcons.CLOSE, bx + 7, py + 13, 8, Theme.TEXT, f.iconScale(), f.hover * (float) (Math.PI / 2));
	}

	private void drawSidebar(GuiGraphicsExtractor g, int mx, int my) {
		int sx = px + 6;
		int sy = py + HEADER_H + 8;
		int sw = SIDEBAR_W - 10;
		g.fill(px + SIDEBAR_W, py + HEADER_H + 1, px + SIDEBAR_W + 1, py + ph - 6, Theme.EDGE);
		g.text(font, tr("buzclient.menu.profiles"), sx + 2, sy, Theme.MUTED, false);
		sy += 12;

		ConfigManager cfg = client().config();
		for (String p : cfg.listProfiles()) {
			boolean active = p.equals(cfg.activeProfile());
			boolean hot = Render2D.inside(mx, my, sx, sy, sw, 14);
			ButtonFx f = fx.get("profile:" + p, hot, active);
			f.box(g, sx, sy, sw, 14, 3, Colors.lerp(Colors.lerp(Theme.SURFACE, Theme.SURFACE_HOVER, f.hover), Theme.SURFACE_ACTIVE, f.active), 0);
			if (f.active > 0.01f) {
				Render2D.roundRect(g, sx, sy + 7 - 5 * f.active, 2, 10 * f.active, 1, Theme.accent());
			}
			Render2D.text(g, font, Render2D.ellipsize(font, p, sw - 20), sx + 6 + 2 * f.hover, sy + 3, 1f,
					Colors.lerp(Theme.MUTED, Theme.TEXT, Math.max(f.active, f.hover)), false);
			if (hot && !ConfigManager.DEFAULT_PROFILE.equals(p)) {
				boolean xHot = Render2D.inside(mx, my, sx + sw - 12, sy, 12, 14);
				ButtonFx x = fx.get("delete:" + p, xHot);
				UiIcons.draw(g, UiIcons.CLOSE, sx + sw - 7, sy + 7, 7, Colors.lerp(Theme.MUTED, Theme.OFF, x.hover), x.iconScale(), x.hover * (float) (Math.PI / 2));
			}
			sy += 16;
			if (sy > py + ph - 60) {
				break;
			}
		}

		// pulsanti in basso
		int by = py + ph - 44;
		flatButton(g, mx, my, sx, by, sw, 14, tr("buzclient.menu.save_profile"), false);
		flatButton(g, mx, my, sx, by + 18, sw, 16, tr("buzclient.menu.edit_hud"), true);
	}

	private void flatButton(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int h, String label, boolean primary) {
		boolean hot = Render2D.inside(mx, my, x, y, w, h);
		fx.get(label, hot).button(g, x, y, w, h, primary);
		int color = primary ? Colors.readableTextOn(Theme.accent()) : Theme.TEXT;
		String text = Render2D.ellipsize(font, label, w - 6);
		Render2D.label(g, font, text, x + w / 2f, y + h / 2f, 1f, 0f, color);
	}

	private void drawGrid(GuiGraphicsExtractor g, int mx, int my, int cx, int cy, int cw, int ch) {
		// filtri per categoria + ricerca
		search.x = cx + cw - 96;
		search.y = cy;
		search.w = 96;
		search.render(g, mx, my);
		float chipX = cx;
		Category[] cats = Category.MOD_CATEGORIES;
		for (int i = -1; i < cats.length; i++) {
			Category c = i < 0 ? null : cats[i];
			String label = c == null ? tr("buzclient.category.all") : tr(c.translationKey());
			float lw = font.width(label) + 12;
			if (chipX + lw > search.x - 4) {
				break;
			}
			boolean active = filter == c;
			boolean hot = Render2D.inside(mx, my, chipX, cy, lw, 14);
			ButtonFx f = fx.get(c == null ? "all" : c, hot, active);
			f.box(g, chipX, cy, lw, 14, 7, Colors.lerp(Colors.withAlpha(0xFFFFFF, Math.round(46 * f.hover)), Colors.withAlpha(Theme.accent(), 70), f.active), 0);
			Render2D.label(g, font, label, chipX + lw / 2f, cy + 7, 1f, 0f,
					Colors.lerp(Colors.lerp(Theme.MUTED, Theme.TEXT, f.hover), Theme.accent(), f.active));
			chipX += lw + 3;
		}

		int gy = cy + 20;
		int gh = ch - 20;
		List<Module> mods = visibleModules();
		int cols = cw >= 420 ? 3 : 2;
		int cardW = (cw - (cols - 1) * CARD_GAP - 4) / cols;
		int rowsCount = (mods.size() + cols - 1) / cols;
		gridContentH = rowsCount * (CARD_H + CARD_GAP);
		gridScrollTarget = Math.clamp(gridScrollTarget, 0, Math.max(0, gridContentH - gh));
		int offset = Math.round(Theme.animations() ? gridScroll.target(gridScrollTarget).get() : gridScrollTarget);

		// l'entrata a cascata delle card solo all'apertura del menu, non quando si cambia categoria
		Object view = filter == null ? Category.class : filter;
		if (view != gridView) {
			if (gridView != null) {
				gridSince = 0;
			}
			gridView = view;
		}
		long since = Theme.animations() ? System.currentTimeMillis() - gridSince : 10_000;
		g.enableScissor(cx, gy, cx + cw, gy + gh);
		boolean inGrid = Render2D.inside(mx, my, cx, gy, cw, gh);
		for (int i = 0; i < mods.size(); i++) {
			Module m = mods.get(i);
			int x = cx + (i % cols) * (cardW + CARD_GAP);
			int y = gy + (i / cols) * (CARD_H + CARD_GAP) - offset;
			if (y + CARD_H < gy || y > gy + gh) {
				continue;
			}
			// entrata a cascata: ogni card parte 25 ms dopo la precedente
			y += Math.round((1 - Anim.easeOutCubic((since - i * 25) / 260f)) * 14);
			drawCard(g, m, x, y, cardW, inGrid ? mx : -1000, inGrid ? my : -1000);
		}
		if (mods.isEmpty()) {
			Render2D.label(g, font, tr("buzclient.menu.no_results"), cx + cw / 2, gy + 34, 1f, 0f, Theme.MUTED);
		}
		g.disableScissor();
	}

	private void drawCard(GuiGraphicsExtractor g, Module m, int x, int y, int w, int mx, int my) {
		boolean hot = Render2D.inside(mx, my, x, y, w, CARD_H);
		ButtonFx f = fx.get(m, hot, m.isEnabled());
		// le card toccano il bordo della griglia: se si allargassero verrebbero tagliate
		f.boxInside(g, x, y, w, CARD_H, 5, Colors.lerp(Theme.SURFACE, Theme.SURFACE_HOVER, f.hover),
				Colors.lerp(Theme.EDGE, Colors.withAlpha(Theme.accent(), 200), f.hover));

		// icona della mod in un riquadro arrotondato, a sinistra
		String name = tr(m.nameKey());
		int iconColor = Colors.lerp(Theme.FAINT, Theme.accent(), f.active);
		int icx = x + 16;
		int icy = y + CARD_H / 2;
		boolean away = m == flying;
		if (away) {
			flyCardSeen = true;
			flyCardX = icx;
			flyCardY = icy;
		} else {
			Render2D.roundRect(g, icx - 11, icy - 11, 22, 22, 5, Colors.withAlpha(iconColor, Math.round(20 + 25 * f.active + 25 * f.hover)));
		}
		Identifier icon = ModIcons.icon(m.id());
		if (away) {
			// la disegna drawTransition
		} else if (icon != null) {
			// al cambio di stato l'icona fa un piccolo salto
			float pop = (float) Math.sin(Math.PI * f.active) * 0.25f;
			UiIcons.draw(g, icon, icx, icy, 14, iconColor, f.iconScale() + pop, 0f);
		} else {
			Render2D.label(g, font, name.substring(0, 1).toUpperCase(Locale.ROOT), icx, icy - 4 + 4, 1f, 0f, iconColor);
		}

		int textX = x + 31;
		int textW = w - 31 - PillToggle.PILL_W - 12;
		g.text(font, Render2D.ellipsize(font, name, textW), textX, y + 7, Theme.TEXT, false);
		g.text(font, Render2D.ellipsize(font, tr(m.category().translationKey()), textW), textX, y + 19, Theme.FAINT, false);

		// interruttore a destra
		int pillX = x + w - PillToggle.PILL_W - 7;
		float pillY = y + (CARD_H - PillToggle.PILL_H) / 2f;
		PillToggle.drawPill(g, pillX, pillY, pill(m), Render2D.inside(mx, my, x + w - PillToggle.PILL_W - 12, y, PillToggle.PILL_W + 12, CARD_H));


	}

	/** Posizione animata del pallino dell'interruttore di una mod. */
	private float pill(Module m) {
		float on = m.isEnabled() ? 1 : 0;
		Anim a = pillAnim.computeIfAbsent(m, k -> new Anim(on, 16)).target(on);
		return Theme.animations() ? a.get() : on;
	}

	private void drawBackHeader(GuiGraphicsExtractor g, int mx, int my, int cx, int cy, int cw, String titleText, String desc, boolean back) {
		int tx = cx;
		if (back) {
			boolean hot = Render2D.inside(mx, my, cx, cy, 14, 14);
			ButtonFx f = fx.get("back", hot);
			f.box(g, cx, cy, 14, 14, 7, Colors.lerp(Theme.SURFACE, Theme.SURFACE_ACTIVE, f.hover), Colors.lerp(Theme.EDGE, Theme.accent(), f.hover));
			UiIcons.draw(g, UiIcons.BACK, cx + 7 - 1.5f * f.hover, cy + 7, 8, Theme.TEXT, 1f - 0.25f * f.press, 0f);
			tx += 20;
			if (editing != flying || !flyCardSeen) {
				drawModIcon(g, editing, tx + TITLE_ICON / 2f, cy + 7, TITLE_ICON);
			}
			tx += TITLE_ICON + 5;
		}
		g.text(font, titleText, tx, cy + 3, Theme.TEXT, false);
		g.text(font, Render2D.ellipsize(font, desc, cw - 80), cx, cy + 18, Theme.MUTED, false);
	}

	private void drawModuleSettings(GuiGraphicsExtractor g, int mx, int my, int cx, int cy, int cw, int ch) {
		drawBackHeader(g, mx, my, cx, cy, cw, tr(editing.nameKey()), tr(editing.descriptionKey()), true);
		// interruttore principale del modulo + ripristina
		PillToggle.drawPill(g, cx + cw - PillToggle.PILL_W - 2, cy + 1.5f, pill(editing),
				Render2D.inside(mx, my, cx + cw - PillToggle.PILL_W - 2, cy, PillToggle.PILL_W, 14));
		flatButton(g, mx, my, cx + cw - PillToggle.PILL_W - 72, cy, 64, 14, tr("buzclient.menu.reset"), false);
		g.fill(cx, cy + 30, cx + cw, cy + 31, Theme.EDGE);
		panel.setBounds(cx, cy + 36, cw, ch - 36);
		panel.render(g, mx, my);
	}

	private void drawClientSettings(GuiGraphicsExtractor g, int mx, int my, int cx, int cy, int cw, int ch) {
		drawBackHeader(g, mx, my, cx, cy, cw, tr("buzclient.menu.tab.settings"), tr("buzclient.menu.settings_desc"), false);
		flatButton(g, mx, my, cx + cw - 150, cy, 72, 14, tr("buzclient.menu.copy_profile"), false);
		flatButton(g, mx, my, cx + cw - 74, cy, 72, 14, tr("buzclient.menu.paste_profile"), false);
		g.fill(cx, cy + 30, cx + cw, cy + 31, Theme.EDGE);
		panel.setBounds(cx, cy + 36, cw, ch - 36);
		panel.render(g, mx, my);
	}

	private static String tr(String key) {
		return Component.translatable(key).getString();
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		double mx = e.x();
		double my = e.y();
		int button = MouseButtons.fromInput(e.button());
		ConfigManager cfg = client().config();

		// chiudi
		if (Render2D.inside(mx, my, px + pw - 20, py + 6, 14, 14)) {
			onClose();
			return true;
		}
		// schede
		String[] labels = tabLabels();
		float total = 0;
		float[] widths = new float[labels.length];
		for (int i = 0; i < labels.length; i++) {
			widths[i] = font.width(labels[i]) + 16;
			total += widths[i] + 6;
		}
		float tx = Math.max(px + 31 + font.width("BuzClient"), Math.round(px + (pw - total + 6) / 2f));
		for (int i = 0; i < labels.length; i++) {
			if (Render2D.inside(mx, my, tx, py + 6, widths[i], 14)) {
				switchTab(Tab.values()[i]);
				return true;
			}
			tx += widths[i] + 6;
		}

		// barra laterale: profili
		int sx = px + 6;
		int sy = py + HEADER_H + 18;
		int sw = SIDEBAR_W - 10;
		for (String p : cfg.listProfiles()) {
			if (Render2D.inside(mx, my, sx, sy, sw, 14)) {
				if (!ConfigManager.DEFAULT_PROFILE.equals(p) && mx >= sx + sw - 12) {
					cfg.deleteProfile(p);
					showToast("buzclient.toast.profile_deleted");
				} else if (!p.equals(cfg.activeProfile())) {
					cfg.switchProfile(p);
					refreshPanel();
					showToast("buzclient.toast.profile_loaded");
				}
				return true;
			}
			sy += 16;
			if (sy > py + ph - 60) {
				break;
			}
		}
		int by = py + ph - 44;
		if (Render2D.inside(mx, my, sx, by, sw, 14)) {
			cfg.saveAsNewProfile(cfg.nextProfileName("profilo"));
			showToast("buzclient.toast.profile_saved");
			return true;
		}
		if (Render2D.inside(mx, my, sx, by + 18, sw, 16)) {
			minecraft.gui.setScreen(new HudEditorScreen(this));
			return true;
		}

		int cx = px + SIDEBAR_W + 10;
		int cy = py + HEADER_H + 8;
		int cw = pw - SIDEBAR_W - 18;
		int ch = ph - HEADER_H - 14;

		if (editing != null) {
			if (Render2D.inside(mx, my, cx, cy, 14, 14)) {
				closeSettings();
				return true;
			}
			if (Render2D.inside(mx, my, cx + cw - PillToggle.PILL_W - 2, cy, PillToggle.PILL_W, 14)) {
				editing.toggle();
				return true;
			}
			if (Render2D.inside(mx, my, cx + cw - PillToggle.PILL_W - 72, cy, 64, 14)) {
				editing.settings().forEach(s -> s.reset());
				showToast("buzclient.toast.reset");
				return true;
			}
			return panel.mouseClicked(mx, my, button) || super.mouseClicked(e, doubleClick);
		}
		if (tab == Tab.SETTINGS) {
			if (Render2D.inside(mx, my, cx + cw - 150, cy, 72, 14)) {
				minecraft.keyboardHandler.setClipboard(cfg.exportProfile());
				showToast("buzclient.toast.copied");
				return true;
			}
			if (Render2D.inside(mx, my, cx + cw - 74, cy, 72, 14)) {
				try {
					cfg.importProfile(minecraft.keyboardHandler.getClipboard().trim());
					refreshPanel();
					showToast("buzclient.toast.imported");
				} catch (RuntimeException ex) {
					showToast("buzclient.toast.import_failed");
				}
				return true;
			}
			return panel.mouseClicked(mx, my, button) || super.mouseClicked(e, doubleClick);
		}

		if (tab == Tab.COSMETICS) {
			return wardrobe.mouseClicked(mx, my) || super.mouseClicked(e, doubleClick);
		}

		// griglia
		if (search.mouseClicked(mx, my, button)) {
			gridScrollTarget = 0;
			return true;
		}
		float chipX = cx;
		Category[] cats = Category.MOD_CATEGORIES;
		for (int i = -1; i < cats.length; i++) {
			Category c = i < 0 ? null : cats[i];
			String label = c == null ? tr("buzclient.category.all") : tr(c.translationKey());
			float lw = font.width(label) + 12;
			if (chipX + lw > search.x - 4) {
				break;
			}
			if (Render2D.inside(mx, my, chipX, cy, lw, 14)) {
				filter = c;
				gridScrollTarget = 0;
				return true;
			}
			chipX += lw + 3;
		}
		int gy = cy + 20;
		int gh = ch - 20;
		if (Render2D.inside(mx, my, cx, gy, cw, gh)) {
			List<Module> mods = visibleModules();
			int cols = cw >= 420 ? 3 : 2;
			int cardW = (cw - (cols - 1) * CARD_GAP - 4) / cols;
			int offset = Math.round(gridScroll.target());
			for (int i = 0; i < mods.size(); i++) {
				int x = cx + (i % cols) * (cardW + CARD_GAP);
				int y = gy + (i / cols) * (CARD_H + CARD_GAP) - offset;
				if (Render2D.inside(mx, my, x, y, cardW, CARD_H)) {
					Module m = mods.get(i);
					if (button == 1 || !Render2D.inside(mx, my, x + cardW - PillToggle.PILL_W - 12, y, PillToggle.PILL_W + 12, CARD_H)) {
						navigate(1, m);
						openSettings(m);
					} else {
						m.toggle();
					}
					return true;
				}
			}
		}
		return super.mouseClicked(e, doubleClick);
	}

	/** Dopo un cambio di profilo i widget vanno ricreati per leggere i nuovi valori. */
	private void refreshPanel() {
		if (editing != null) {
			panel = new SettingsPanel(editing);
		} else if (tab == Tab.SETTINGS) {
			panel = new SettingsPanel(client().clientSettings());
		}
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		wardrobe.mouseDragged(e.x());
		if (panel != null) {
			panel.mouseDragged(e.x(), e.y(), MouseButtons.fromInput(e.button()));
			return true;
		}
		return super.mouseDragged(e, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		wardrobe.mouseReleased();
		if (panel != null) {
			panel.mouseReleased(e.x(), e.y(), MouseButtons.fromInput(e.button()));
		}
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
		if (panel != null && panel.mouseScrolled(mx, my, vertical)) {
			return true;
		}
		if (tab == Tab.COSMETICS) {
			wardrobe.mouseScrolled(vertical);
			return true;
		}
		if (panel == null) {
			gridScrollTarget -= (float) vertical * 24;
			return true;
		}
		return false;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (panel != null && panel.capturesKeyboard()) {
			return panel.keyPressed(e);
		}
		if (search.focused()) {
			return search.keyPressed(e);
		}
		if (e.key() == KEY_ESCAPE) {
			if (editing != null) {
				closeSettings();
				return true;
			}
			onClose();
			return true;
		}
		if (e.hasControlDown() && e.key() == KEY_F && editing == null && tab == Tab.MODS) {
			search.setFocused(true);
			return true;
		}
		return super.keyPressed(e);
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (panel != null && panel.capturesKeyboard()) {
			return panel.charTyped(e);
		}
		if (editing == null && tab == Tab.MODS) {
			// iniziare a scrivere mette il focus sulla ricerca
			if (!search.focused() && e.isAllowedChatCharacter() && !Character.isWhitespace(e.codepoint())) {
				search.setFocused(true);
			}
			if (search.charTyped(e)) {
				gridScrollTarget = 0;
				return true;
			}
		}
		return super.charTyped(e);
	}

	@Override
	public void tick() {
		super.tick();
		// SDL invia i caratteri solo con l'input di testo attivo: tenerlo acceso nella scheda Mod
		// permette di iniziare a scrivere ovunque per cercare
		if (!search.focused() && (panel == null || !panel.capturesKeyboard()) && editing == null && tab == Tab.MODS) {
			//? if >=26.1
			minecraft.textInputManager().startTextInput(this);
		}
	}

	/** Il pannello scivola giù fino a uscire dallo schermo. */
	@Override
	public void extractClosing(GuiGraphicsExtractor g, float t) {
		g.pose().translate(0, t * (height - py + 12));
		extractRenderState(g, -1000, -1000, 0);
	}

	@Override
	public void removed() {
		ScreenTransitions.start(this);
		search.setFocused(false);
		//? if >=26.1
		minecraft.textInputManager().stopTextInput();
		super.removed();
	}

	@Override
	public void onClose() {
		client().config().saveNow();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
