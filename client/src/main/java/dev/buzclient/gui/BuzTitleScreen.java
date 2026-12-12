package dev.buzclient.gui;

import dev.buzclient.render.MouseButtons;
import dev.buzclient.BuzClient;
import dev.buzclient.auth.AccountManager;
import dev.buzclient.render.Anim;
import dev.buzclient.render.Colors;
import dev.buzclient.render.Render2D;
import java.util.Locale;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Schermata principale di BuzClient: panorama sfocato, logo al centro, due pulsanti grandi,
 * scheda dell'account in alto a sinistra, lingua ed esci in alto a destra, barra di icone in basso.
 */
public final class BuzTitleScreen extends Screen {
	/** Nasconde Screen.font: le schermate di BuzClient usano il font dell'interfaccia (Inter). */
	private final net.minecraft.client.gui.Font font = dev.buzclient.gui.Theme.font();

	private static final Identifier LOGO = BuzClient.id("icon.png");
	private static final int BUTTON_W = 200;
	private static final int BUTTON_H = 22;

	private final Anim intro = new Anim(0, 5);
	private final ButtonFx.Group fx = new ButtonFx.Group();
	private final SnowCap[] snow = {new SnowCap(), new SnowCap()};

	public BuzTitleScreen() {
		super(Component.translatable("buzclient.title.title"));
	}

	private record Icon(Identifier texture, String tooltipKey, Runnable action) {
	}

	private Icon[] icons() {
		return new Icon[] {
				new Icon(null, "buzclient.title.mods", () -> minecraft.gui.setScreen(new BuzMenuScreen(this))),
				new Icon(UiIcons.EDIT, "buzclient.title.hud", () -> minecraft.gui.setScreen(new HudEditorScreen(this))),
				new Icon(UiIcons.SETTINGS, "buzclient.title.options", () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options))),
				new Icon(UiIcons.LANGUAGE, "buzclient.title.language",
						() -> minecraft.gui.setScreen(new LanguageSelectScreen(this, minecraft.options, minecraft.getLanguageManager()))),
		};
	}

	private int buttonsY() {
		return height / 2 + 6;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		TitleTheme.drawBackground(g, width, height, mouseX, mouseY);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		float t = Theme.animations() ? Anim.easeOutCubic(intro.target(1).get()) : 1f;
		int alpha = Math.round(255 * t);

		// logo con leggera pulsazione dell'alone
		TitleTheme theme = TitleTheme.current();
		int logo = theme.hasHat() ? 52 : 64;
		int lx = (width - logo) / 2;
		int ly = buttonsY() - 56 - logo + Math.round((1 - t) * 10);
		float pulse = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 900.0));
		// ombra morbida: il logo è trasparente e deve staccarsi da qualunque sfondo
		TitleTheme.drawGlow(g, width / 2f, ly + logo / 2f, logo * 2.4f, logo * 2.4f, Colors.withAlpha(0x05070D, Math.round(200 * t)));
		TitleTheme.drawGlow(g, width / 2f, ly + logo / 2f, logo * 1.9f, logo * 1.9f, Colors.withAlpha(0xFFA020, Math.round((24 + 34 * pulse) * t)));
		TitleTheme.drawGlow(g, width / 2f, ly + logo + 22, 250, 80, Colors.withAlpha(0x05070D, Math.round(210 * t)));
		g.blit(RenderPipelines.GUI_TEXTURED, LOGO, lx, ly, 0f, 0f, logo, logo, 256, 256, 256, 256);
		theme.drawHat(g, width / 2f, ly, logo, t);
		String name = "BUZCLIENT";
		Render2D.label(g, Theme.font(2f), name, width / 2f, ly + logo + 14, 2f, 1f, Colors.withAlpha(0xFFFFFF, alpha));
		String tag = Component.translatable("buzclient.title.tagline").getString();
		Render2D.label(g, font, tag, width / 2f, ly + logo + 31, 1f, 0f, Colors.withAlpha(Theme.TEXT, alpha));

		// pulsanti principali
		String[] labels = {tr("menu.singleplayer"), tr("menu.multiplayer")};
		for (int i = 0; i < labels.length; i++) {
			int bx = (width - BUTTON_W) / 2;
			int by = buttonsY() + i * (BUTTON_H + 6);
			boolean hot = Render2D.inside(mx, my, bx, by, BUTTON_W, BUTTON_H);
			ButtonFx f = fx.get(i, hot);
			float h = f.hover;
			f.box(g, bx, by, BUTTON_W, BUTTON_H, 5, Colors.lerp(0xC0101011, 0xE01E1E20, h), Colors.lerp(0x40FFFFFF, Theme.accent(), h));
			String label = labels[i].toUpperCase(Locale.ROOT);
			Render2D.label(g, font, label, width / 2f, by + BUTTON_H / 2f, 1f, 1f, Colors.lerp(Theme.TEXT, 0xFFFFFFFF, h));
			if (theme.snowy()) {
				snow[i].draw(g, bx, by, BUTTON_W, hot, mx);
			}
		}
		if (theme.snowy()) {
			for (SnowCap s : snow) {
				s.drawFalling(g);
			}
		}

		drawAccountChip(g, mx, my);
		drawTopRight(g, mx, my);
		drawIconBar(g, mx, my);

		// piè di pagina
		String version = "BuzClient " + BuzClient.version() + " · Minecraft " + SharedConstants.getCurrentVersion().name();
		Render2D.text(g, font, version, 6, height - 10, 1f, 0xFFDDE1EA, false);
		String copy = tr("title.credits");
		Render2D.text(g, font, copy, width - font.width(copy) - 6, height - 10, 1f, 0xFFDDE1EA, false);
	}

	private void drawAccountChip(GuiGraphicsExtractor g, int mx, int my) {
		String name = minecraft.getUser().getName();
		AccountManager accounts = BuzClient.get().accounts();
		String sub = accounts.statusLine();
		int w = Math.max(font.width(name), font.width(sub)) + 34;
		boolean hot = Render2D.inside(mx, my, 6, 6, w, 28);
		ButtonFx f = fx.get("account", hot);
		f.box(g, 6, 6, w, 28, 5, Colors.lerp(0xC0101011, 0xE01E1E20, f.hover), Colors.lerp(0x40FFFFFF, Theme.accent(), f.hover));
		try {
			PlayerFaceExtractor.extractRenderState(g, OwnSkin.get(), 10, 12, 16);
		} catch (RuntimeException e) {
			Render2D.roundRect(g, 10, 12, 16, 16, 3, Theme.SURFACE_ACTIVE);
		}
		g.text(font, name, 31, 11, Theme.TEXT, false);
		Render2D.text(g, font, sub, 31, 21, 1f, accounts.isWarning() ? 0xFFFBBF24 : Theme.MUTED, false);
	}

	private void drawTopRight(GuiGraphicsExtractor g, int mx, int my) {
		int bx = width - 30;
		boolean hot = Render2D.inside(mx, my, bx, 6, 24, 24);
		ButtonFx f = fx.get("quit", hot);
		f.box(g, bx, 6, 24, 24, 5, Colors.lerp(0xC0101011, 0xE0EF4444, f.hover), 0x40FFFFFF);
		UiIcons.draw(g, UiIcons.CLOSE, bx + 12, 18, 12, Theme.TEXT, f.iconScale(), f.hover * (float) (Math.PI / 2));
		if (hot) {
			g.setTooltipForNextFrame(font, Component.translatable("menu.quit"), mx, my);
		}
	}

	private void drawIconBar(GuiGraphicsExtractor g, int mx, int my) {
		Icon[] icons = icons();
		int size = 22;
		int gap = 6;
		int total = icons.length * size + (icons.length - 1) * gap;
		int x = (width - total) / 2;
		int y = height - 40;
		for (Icon icon : icons) {
			boolean hot = Render2D.inside(mx, my, x, y, size, size);
			ButtonFx f = fx.get(icon.tooltipKey(), hot);
			float lift = y - 2 * f.hover;
			f.box(g, x, lift, size, size, 5, Colors.lerp(0xC0101011, 0xE01E1E20, f.hover), Colors.lerp(0x40FFFFFF, Theme.accent(), f.hover));
			float icx = x + size / 2f;
			float icy = lift + size / 2f;
			if (icon.texture() == null) {
				UiIcons.draw(g, UiIcons.LOGO, icx, icy, 14, 0xFFFFFFFF, f.iconScale(), 0f);
			} else {
				// l'ingranaggio gira, la matita si inclina
				float angle = icon.texture() == UiIcons.SETTINGS ? f.hover * 1.57f : icon.texture() == UiIcons.EDIT ? f.hover * -0.25f : 0f;
				UiIcons.draw(g, icon.texture(), icx, icy, 14, Colors.lerp(Theme.TEXT, Theme.accent(), f.hover), f.iconScale(), angle);
			}
			if (hot) {
				g.setTooltipForNextFrame(font, Component.translatable(icon.tooltipKey()), mx, my);
			}
			x += size + gap;
		}
	}

	private static String tr(String key) {
		return Component.translatable(key).getString();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		double mx = e.x();
		double my = e.y();
		if (MouseButtons.fromInput(e.button()) != 0) {
			return super.mouseClicked(e, doubleClick);
		}
		for (int i = 0; i < 2; i++) {
			int bx = (width - BUTTON_W) / 2;
			int by = buttonsY() + i * (BUTTON_H + 6);
			if (Render2D.inside(mx, my, bx, by, BUTTON_W, BUTTON_H)) {
				minecraft.gui.setScreen(i == 0 ? new SelectWorldScreen(this) : new JoinMultiplayerScreen(this));
				return true;
			}
		}
		int chipW = Math.max(font.width(minecraft.getUser().getName()), font.width(BuzClient.get().accounts().statusLine())) + 34;
		if (Render2D.inside(mx, my, 6, 6, chipW, 28)) {
			minecraft.gui.setScreen(new AccountScreen(this));
			return true;
		}
		if (Render2D.inside(mx, my, width - 30, 6, 24, 24)) {
			minecraft.stop();
			return true;
		}
		Icon[] icons = icons();
		int size = 22;
		int gap = 6;
		int x = (width - (icons.length * size + (icons.length - 1) * gap)) / 2;
		for (Icon icon : icons) {
			if (Render2D.inside(mx, my, x, height - 40, size, size)) {
				icon.action().run();
				return true;
			}
			x += size + gap;
		}
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		return super.keyPressed(e);
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
