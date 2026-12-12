package dev.buzclient.gui;

import dev.buzclient.render.MouseButtons;
import com.mojang.blaze3d.Blaze3D;
import dev.buzclient.BuzClient;
import dev.buzclient.auth.Account;
import dev.buzclient.auth.AccountManager;
import dev.buzclient.auth.MicrosoftAuth;
import dev.buzclient.auth.SecureStore;
import dev.buzclient.render.Colors;
import dev.buzclient.render.Render2D;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Gestione account: accesso con Microsoft nel browser, elenco degli account
 * salvati con i giorni rimanenti prima del nuovo login obbligatorio, ritorno all'account del launcher.
 */
public final class AccountScreen extends Screen implements ScreenTransitions.Closing {
	/** Nasconde Screen.font: le schermate di BuzClient usano il font dell'interfaccia (Inter). */
	private final net.minecraft.client.gui.Font font = dev.buzclient.gui.Theme.font();

	private static final int KEY_ESCAPE = com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
	private static final int ROW_H = 26;

	private final Screen parent;
	/** Pagina di accesso, da riaprire se il browser è stato chiuso. */
	private volatile URI page;
	private volatile String loginStatus;
	private volatile boolean loginRunning;
	/** Diventa vero per annullare l'accesso in corso; ogni accesso ha il suo. */
	private java.util.concurrent.atomic.AtomicBoolean cancelled = new java.util.concurrent.atomic.AtomicBoolean();
	private String errorKey;
	private int px;
	private int py;
	private int pw;
	private int ph;

	public AccountScreen(Screen parent) {
		super(Component.translatable("buzclient.account.title"));
		this.parent = parent;
	}

	private static AccountManager accounts() {
		return BuzClient.get().accounts();
	}

	private static String tr(String key, Object... args) {
		return Component.translatable(key, args).getString();
	}

	// ------------------------------------------------------------------ login

	private void startLogin() {
		AccountManager am = accounts();
		errorKey = null;
		if (!am.hasClientId()) {
			errorKey = "buzclient.auth.error.no_client_id";
			return;
		}
		var cancel = new java.util.concurrent.atomic.AtomicBoolean();
		cancelled = cancel;
		loginRunning = true;
		loginStatus = tr("buzclient.auth.waiting");
		Thread t = new Thread(() -> {
			MicrosoftAuth auth = am.newAuth();
			try {
				MicrosoftAuth.MsTokens tokens = auth.login(uri -> minecraft.execute(() -> {
					page = uri;
					openBrowser();
				}), cancel::get);
				if (tokens == null) {
					return;
				}
				loginStatus = tr("buzclient.auth.finishing");
				MicrosoftAuth.McSession session = auth.toMinecraft(tokens);
				minecraft.execute(() -> {
					if (!cancel.get()) {
						am.addFromLogin(session, err -> errorKey = err);
						endLogin();
					}
				});
			} catch (MicrosoftAuth.AuthException e) {
				BuzClient.LOG.warn("[BuzClient] Login Microsoft fallito: {}", e.getMessage());
				minecraft.execute(() -> {
					if (!cancel.get()) {
						errorKey = e.translationKey();
						endLogin();
					}
				});
			}
		}, "BuzClient-Login");
		t.setDaemon(true);
		t.start();
	}

	private void endLogin() {
		page = null;
		loginRunning = false;
	}

	private void openBrowser() {
		if (page != null) {
			try {
				Blaze3D.openUri(page);
			} catch (RuntimeException e) {
				BuzClient.LOG.warn("[BuzClient] Impossibile aprire il browser", e);
			}
		}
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

	private final ButtonFx.Group fx = new ButtonFx.Group();

	private void button(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int h, String label, boolean primary) {
		boolean hot = Render2D.inside(mx, my, x, y, w, h);
		fx.get(label + "@" + y, hot).button(g, x, y, w, h, primary);
		Render2D.label(g, font, Render2D.ellipsize(font, label, w - 6), x + w / 2f, y + h / 2f, 1f, 0f,
				primary ? Colors.readableTextOn(Theme.accent()) : Theme.TEXT);
	}

	private final dev.buzclient.render.Anim open = new dev.buzclient.render.Anim(0, 14);

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		float t = Theme.animations() ? dev.buzclient.render.Anim.easeOutCubic(open.target(1).get()) : 1f;
		g.pose().pushMatrix();
		g.pose().translate(0, (1 - t) * 40);
		drawPanel(g, mx, my);
		g.pose().popMatrix();
	}

	private void drawPanel(GuiGraphicsExtractor g, int mx, int my) {
		pw = Math.min(width - 30, 320);
		ph = Math.min(height - 30, 260);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		Render2D.shadow(g, px, py, pw, ph, 8, 6, 120);
		Render2D.roundRect(g, px, py, pw, ph, 8, Theme.panel());
		Render2D.roundOutline(g, px, py, pw, ph, 8, 0.5f, Theme.EDGE);

		// intestazione
		boolean backHot = Render2D.inside(mx, my, px + 10, py + 10, 14, 14);
		ButtonFx back = fx.get("back", backHot);
		back.box(g, px + 10, py + 10, 14, 14, 7, Colors.lerp(Theme.SURFACE, Theme.SURFACE_ACTIVE, back.hover), Colors.lerp(Theme.EDGE, Theme.accent(), back.hover));
		UiIcons.draw(g, UiIcons.BACK, px + 17 - 1.5f * back.hover, py + 17, 8, Theme.TEXT, 1f - 0.25f * back.press, 0f);
		g.text(font, tr("buzclient.account.title"), px + 30, py + 13, Theme.TEXT, false);
		g.fill(px + 10, py + 30, px + pw - 10, py + 31, Theme.EDGE);

		int x = px + 12;
		int w = pw - 24;
		int y = py + 38;

		if (loginRunning) {
			drawLogin(g, mx, my, x, y, w);
			return;
		}

		AccountManager am = accounts();
		UUID active = am.activeId();
		// account del launcher
		drawRow(g, mx, my, x, y, w, am.launcherName(), tr("buzclient.account.launcher"), active == null, null);
		y += ROW_H + 4;
		List<Account> list = am.accounts();
		Instant now = Instant.now();
		for (Account a : list) {
			if (y > py + ph - 70) {
				break;
			}
			drawRow(g, mx, my, x, y, w, a.name(), tr("buzclient.account.days_left", a.daysLeft(now)), a.uuid().equals(active), a);
			y += ROW_H + 4;
		}

		int by = py + ph - 52;
		button(g, mx, my, x, by, w, 18, tr("buzclient.account.add"), true);
		if (errorKey != null) {
			g.textWithWordWrap(font, Component.translatable(errorKey), x, by + 22, w, Theme.OFF, false);
		} else if (am.busy()) {
			Render2D.label(g, font, am.statusLine(), px + pw / 2, by + 28, 1f, 0f, Theme.MUTED);
		} else {
			String note = tr(SecureStore.isStrong() ? "buzclient.account.note" : "buzclient.account.note_weak");
			g.textWithWordWrap(font, Component.literal(note), x, by + 22, w, Theme.MUTED, false);
		}
	}

	private void drawRow(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, String name, String sub, boolean active, Account account) {
		Render2D.roundRect(g, x, y, w, ROW_H, 4, active ? Theme.SURFACE_ACTIVE : Theme.SURFACE);
		if (active) {
			Render2D.roundRect(g, x, y + 5, 2, ROW_H - 10, 1, Theme.accent());
		}
		Render2D.circle(g, x + 15, y + ROW_H / 2f, 8, Colors.withAlpha(Theme.accent(), 60));
		Render2D.label(g, font, name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT), x + 15, y + ROW_H / 2f - 4 + 4, 1f, 0f, Theme.accent());
		g.text(font, Render2D.ellipsize(font, name, w - 120), x + 28, y + 3, Theme.TEXT, false);
		g.text(font, Render2D.ellipsize(font, sub, w - 102), x + 28, y + 15, Theme.MUTED, false);
		if (active) {
			Render2D.label(g, font, tr("buzclient.account.in_use"), x + w - 47, y + ROW_H / 2f, 1f, 0f, Theme.ON);
		} else {
			button(g, mx, my, x + w - 70, y + 6, 46, 14, tr("buzclient.account.use"), false);
		}
		if (account != null) {
			boolean xHot = Render2D.inside(mx, my, x + w - 20, y + 6, 14, 14);
			ButtonFx del = fx.get(account.uuid(), xHot);
			del.box(g, x + w - 20, y + 6, 14, 14, 3, Colors.lerp(Theme.SURFACE, Theme.OFF, del.hover), 0);
			UiIcons.draw(g, UiIcons.CLOSE, x + w - 13, y + 13, 8, Theme.TEXT, del.iconScale(), del.hover * (float) (Math.PI / 2));
		}
	}

	private void drawLogin(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w) {
		int cx = px + pw / 2;
		g.textWithWordWrap(font, Component.translatable("buzclient.auth.instructions"), x, y, w, Theme.TEXT, false);
		if (page != null) {
			button(g, mx, my, cx - 70, y + 62, 140, 18, tr("buzclient.auth.open_browser"), true);
		}
		String status = loginStatus == null ? "" : loginStatus;
		long dots = (System.currentTimeMillis() / 400) % 4;
		Render2D.label(g, font, status + ".".repeat((int) dots), cx, y + 100, 1f, 0f, Theme.MUTED);
		button(g, mx, my, cx - 40, py + ph - 26, 80, 16, tr("gui.cancel"), false);
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		double mx = e.x();
		double my = e.y();
		if (MouseButtons.fromInput(e.button()) != 0) {
			return super.mouseClicked(e, doubleClick);
		}
		if (Render2D.inside(mx, my, px + 10, py + 10, 14, 14)) {
			onClose();
			return true;
		}
		int x = px + 12;
		int w = pw - 24;
		int y = py + 38;
		if (loginRunning) {
			int cx = px + pw / 2;
			if (page != null && Render2D.inside(mx, my, cx - 70, y + 62, 140, 18)) {
				openBrowser();
			} else if (Render2D.inside(mx, my, cx - 40, py + ph - 26, 80, 16)) {
				cancelled.set(true);
				endLogin();
			}
			return true;
		}
		AccountManager am = accounts();
		// riga del launcher
		if (am.activeId() != null && Render2D.inside(mx, my, x + w - 70, y + 6, 46, 14)) {
			try {
				am.useLauncherAccount();
				errorKey = null;
			} catch (RuntimeException ex) {
				errorKey = "buzclient.auth.error.in_world";
			}
			return true;
		}
		y += ROW_H + 4;
		for (Account a : am.accounts()) {
			if (y > py + ph - 70) {
				break;
			}
			if (Render2D.inside(mx, my, x + w - 20, y + 6, 14, 14)) {
				am.remove(a);
				return true;
			}
			if (!a.uuid().equals(am.activeId()) && Render2D.inside(mx, my, x + w - 70, y + 6, 46, 14)) {
				errorKey = null;
				am.activate(a, err -> errorKey = err);
				return true;
			}
			y += ROW_H + 4;
		}
		if (Render2D.inside(mx, my, x, py + ph - 52, w, 18)) {
			am.dismissExpiredNotice();
			startLogin();
			return true;
		}
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (e.key() == KEY_ESCAPE) {
			cancelled.set(true);
			onClose();
			return true;
		}
		return super.keyPressed(e);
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
		super.removed();
	}

	@Override
	public void onClose() {
		cancelled.set(true);
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
