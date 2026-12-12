package dev.buzclient.gui;

import dev.buzclient.BuzClient;
import dev.buzclient.gui.widget.TextField;
import dev.buzclient.render.Anim;
import dev.buzclient.render.Colors;
import dev.buzclient.render.Render2D;
import dev.buzclient.sync.FriendToasts;
import dev.buzclient.sync.Friends;
import dev.buzclient.sync.SyncClient;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * Scheda Amici del menu BuzClient.
 * <pre>
 * ┌ [nome amico…     ][+] ┐┌ Bob ● online · 1.21.11 · play.example.net ┐
 * │ RICHIESTE             ││ [Entra] [Invita] [Rimuovi]                  │
 * │  Eve          ✓ ✗     ││  ciao!                                      │
 * │ AMICI                 ││                          ehi, entro anch'io │
 * │ ● Bob   in un server  ││                                             │
 * │ ○ Dana  offline       ││ [scrivi un messaggio…                      ]│
 * └───────────────────────┘└─────────────────────────────────────────────┘
 * </pre>
 */
final class FriendsPanel {
	private static final int ROW_H = 22;
	private static final int ONLINE = 0xFF3DDC84;
	private static final int AWAY = 0xFF8A92A6;

	private final ButtonFx.Group fx = new ButtonFx.Group();
	private final TextField add = new TextField("buzclient.friends.add_hint", 16).filter(c -> Character.isLetterOrDigit(c) || c == '_');
	private final TextField chat = new TextField("buzclient.friends.chat_hint", Friends.MAX_DM);
	private final Anim scroll = new Anim(0, 18);
	private final Anim chatScroll = new Anim(0, 18);
	private float scrollTarget;
	private float chatScrollTarget;
	private String selected;
	private String status;
	private boolean statusError;
	private long statusUntil;
	private long since = System.currentTimeMillis();
	/** Righe della lista come disegnate nell'ultimo frame, per i clic. */
	private final List<Row> rows = new ArrayList<>();
	private final List<Hit> hits = new ArrayList<>();

	private record Row(Friends.Friend friend, float y) {
	}

	private record Hit(float x, float y, float w, float h, Runnable action) {
	}

	FriendsPanel() {
		// solo per le prove visive
		selected = System.getenv("BUZ_DEBUG_FRIEND_SEL");
		add.onSubmit(v -> submitAdd());
		chat.onSubmit(v -> {
			if (selected != null && !v.isBlank()) {
				sync().message(selected, v);
				chat.setValue("");
				chatScrollTarget = 0;
			}
			// resta attivo per scrivere il messaggio dopo
			chat.setFocused(true);
		});
	}

	private static SyncClient sync() {
		return BuzClient.get().sync();
	}

	private static Font font() {
		return Theme.font();
	}

	private static String tr(String key, Object... args) {
		return Component.translatable(key, args).getString();
	}

	void opened() {
		since = System.currentTimeMillis();
	}

	boolean capturesKeyboard() {
		return add.focused() || chat.focused();
	}

	private void say(String key, boolean error, Object... args) {
		status = tr(key, args);
		statusError = error;
		statusUntil = System.currentTimeMillis() + 3500;
	}

	private void submitAdd() {
		String name = add.value().trim();
		if (name.isEmpty()) {
			return;
		}
		say("buzclient.friends.adding", false, name);
		sync().addFriend(name).thenAccept(error -> Minecraft.getInstance().execute(() -> {
			if (error == null) {
				add.setValue("");
				say("buzclient.friends.sent", false, name);
			} else {
				say(error, true, name);
			}
		}));
	}

	// ------------------------------------------------------------------ disegno

	void render(GuiGraphicsExtractor g, int mx, int my, int cx, int cy, int cw, int ch) {
		hits.clear();
		rows.clear();
		Friends friends = sync().friends();
		int lw = Math.min(180, Math.round(cw * 0.42f));
		drawList(g, mx, my, friends, cx, cy, lw, ch);
		g.fill(cx + lw + 6, cy, cx + lw + 7, cy + ch, Theme.EDGE);
		int rx = cx + lw + 14;
		drawDetail(g, mx, my, friends, rx, cy, cx + cw - rx, ch);
	}

	private void drawList(GuiGraphicsExtractor g, int mx, int my, Friends friends, int x, int y, int w, int h) {
		add.x = x;
		add.y = y;
		add.w = w - 18;
		add.render(g, mx, my);
		button(g, mx, my, "add", x + w - 14, y, 14, 14, "+", true, this::submitAdd);
		int top = y + 18;
		if (status != null && System.currentTimeMillis() < statusUntil) {
			Render2D.text(g, font(), Render2D.ellipsize(font(), status, w), x + 1, top, 1f, statusError ? Theme.OFF : Theme.MUTED, false);
			top += 11;
		}
		if (!sync().connected()) {
			Render2D.text(g, font(), tr(SyncClient.available() ? "buzclient.friends.connecting" : "buzclient.friends.disabled"), x + 1, top + 4, 1f, Theme.FAINT, false);
			return;
		}
		List<Friends.Friend> list = friends.list();
		if (list.isEmpty()) {
			for (String line : wrap(tr("buzclient.friends.empty"), w - 4)) {
				Render2D.text(g, font(), line, x + 1, top + 4, 1f, Theme.FAINT, false);
				top += 10;
			}
			return;
		}
		int contentH = 0;
		Friends.Status last = null;
		for (Friends.Friend f : list) {
			if (f.status() != last) {
				contentH += 12;
				last = f.status();
			}
			contentH += ROW_H + 2;
		}
		scrollTarget = Math.clamp(scrollTarget, 0, Math.max(0, contentH - (y + h - top)));
		float off = scroll.target(scrollTarget).get();
		g.enableScissor(x - 2, top, x + w + 2, y + h);
		float ry = top - off;
		last = null;
		int i = 0;
		for (Friends.Friend f : list) {
			if (f.status() != last) {
				last = f.status();
				String head = tr("buzclient.friends.section." + last.name().toLowerCase(java.util.Locale.ROOT));
				Render2D.text(g, font(), head.toUpperCase(java.util.Locale.ROOT), x + 1, ry + 2, 0.75f, Theme.FAINT, false);
				ry += 12;
			}
			// entrata a cascata
			float e = Theme.animations() ? Anim.easeOutCubic(Math.clamp((System.currentTimeMillis() - since - i * 30) / 260f, 0, 1)) : 1;
			g.pose().pushMatrix();
			g.pose().translate((1 - e) * -14, 0);
			drawRow(g, mx, my, friends, f, x, ry, w, e);
			g.pose().popMatrix();
			rows.add(new Row(f, ry));
			ry += ROW_H + 2;
			i++;
		}
		g.disableScissor();
	}

	private void drawRow(GuiGraphicsExtractor g, int mx, int my, Friends friends, Friends.Friend f, float x, float y, int w, float alpha) {
		boolean sel = f.uuid().equals(selected);
		boolean hot = Render2D.inside(mx, my, x, y, w, ROW_H);
		ButtonFx b = fx.get("row:" + f.uuid(), hot, sel);
		int bg = Colors.lerp(Colors.lerp(0x00FFFFFF, Theme.SURFACE_HOVER, b.hover), Colors.withAlpha(Theme.accent(), 50), b.active);
		Render2D.roundRect(g, x, y, w, ROW_H, 4, Colors.withAlpha(bg, Math.round(((bg >>> 24) & 0xFF) * alpha)));
		if (b.active > 0.01f) {
			Render2D.roundRect(g, x, y + ROW_H / 2f - 6 * b.active, 2, 12 * b.active, 1, Theme.accent());
		}
		// pallino: verde se online
		float dot = 3f;
		int dotColor = f.online() ? ONLINE : AWAY;
		// faccia della skin, con il pallino dello stato in basso a destra
		int face = 16;
		int fx0 = Math.round(x + 4);
		int fy0 = Math.round(y + ROW_H / 2f - face / 2f);
		if (!FriendFaces.draw(g, f.uuid(), fx0, fy0, face)) {
			Render2D.roundRect(g, fx0, fy0, face, face, 3, Theme.SURFACE_ACTIVE);
		}
		float dx = fx0 + face, dy = fy0 + face;
		Render2D.circle(g, dx, dy, dot + 1.5f, Theme.panel() | 0xFF000000);
		Render2D.circle(g, dx, dy, dot, f.status() == Friends.Status.FRIEND ? dotColor : Theme.accent());
		int textW = w - 28 - (f.status() == Friends.Status.FRIEND ? 0 : 34);
		Render2D.text(g, font(), Render2D.ellipsize(font(), sync().displayName(f), textW), x + 25 + 2 * b.hover, y + 3, 1f, Theme.TEXT, false);
		Render2D.text(g, font(), Render2D.ellipsize(font(), statusLine(f), textW), x + 25 + 2 * b.hover, y + 13, 0.75f, f.online() ? Theme.MUTED : Theme.FAINT, false);
		int badge = friends.unread(f.uuid()) + (friends.invite(f.uuid()) != null ? 1 : 0);
		if (badge > 0) {
			String n = String.valueOf(badge);
			float bw = Math.max(10, font().width(n) * 0.75f + 6);
			Render2D.roundRect(g, x + w - bw - 4, y + 6, bw, 10, 5, Theme.accent());
			Render2D.label(g, font(), n, x + w - bw / 2 - 4, y + 11, 0.75f, 0, Colors.readableTextOn(Theme.accent()));
		}
		if (f.status() == Friends.Status.INCOMING) {
			icon(g, mx, my, "accept:" + f.uuid(), x + w - 32, y + 4, "✓", Theme.ON, () -> sync().acceptFriend(f.uuid()));
		}
		if (f.status() != Friends.Status.FRIEND) {
			icon(g, mx, my, "refuse:" + f.uuid(), x + w - 16, y + 4, "✕", Theme.OFF, () -> sync().removeFriend(f.uuid()));
		}
	}

	private static String statusLine(Friends.Friend f) {
		return switch (f.status()) {
			case INCOMING -> tr("buzclient.friends.wants_you");
			case OUTGOING -> tr("buzclient.friends.pending");
			case FRIEND -> !f.online() ? tr("buzclient.friends.offline")
					: switch (String.valueOf(f.where())) {
						case "launcher" -> tr("buzclient.friends.in_launcher");
						case "single" -> tr("buzclient.friends.in_single", f.mc() == null ? "" : f.mc());
						case "server" -> f.server() != null ? f.server() : tr("buzclient.friends.in_server_hidden");
						default -> tr("buzclient.friends.in_menu", f.mc() == null ? "" : f.mc());
					};
		};
	}

	private void drawDetail(GuiGraphicsExtractor g, int mx, int my, Friends friends, int x, int y, int w, int h) {
		Friends.Friend f = selected == null ? null : friends.get(selected);
		if (f == null || f.status() != Friends.Status.FRIEND) {
			chat.setFocused(false);
			int ly = y + h / 2 - 16;
			UiIcons.draw(g, UiIcons.LOGO, x + w / 2f, ly, 18, Colors.withAlpha(Theme.FAINT, 160));
			ly += 16;
			String hint = tr(f == null ? "buzclient.friends.pick" : "buzclient.friends.not_yet", f == null ? "" : sync().displayName(f));
			for (String line : wrap(hint, w - 20)) {
				Render2D.label(g, font(), line, x + w / 2f, ly, 1f, 0, Theme.FAINT);
				ly += 11;
			}
			return;
		}
		friends.read(f.uuid());
		int head = 22;
		if (!FriendFaces.draw(g, f.uuid(), Math.round(x), Math.round(y), head)) {
			Render2D.roundRect(g, x, y, head, head, 4, Theme.SURFACE_ACTIVE);
		}
		Render2D.text(g, font(), Render2D.ellipsize(font(), f.name(), w - 4 - head - 6), x + head + 6, y + 1, 1.25f, Theme.TEXT, false);
		Render2D.text(g, font(), Render2D.ellipsize(font(), statusLine(f) + (f.online() && f.mc() != null && "server".equals(f.where()) ? " · " + f.mc() : ""), w - head - 6), x + head + 6, y + 14, 0.75f, f.online() ? ONLINE : Theme.FAINT, false);

		// pulsanti
		float bx = x;
		int by = y + 26;
		Friends.Invite invite = friends.invite(f.uuid());
		String joinTo = invite != null ? invite.server() : f.canJoin() ? f.server() : null;
		Minecraft mc = Minecraft.getInstance();
		boolean inServer = mc.level != null && !mc.isLocalServer() && mc.getCurrentServer() != null;
		boolean sameServer = inServer && joinTo != null && joinTo.equalsIgnoreCase(mc.getCurrentServer().ip);
		if (joinTo != null && !sameServer) {
			bx += button(g, mx, my, "join", bx, by, 0, 15, tr("buzclient.friends.join"), true, () -> {
				friends.dropInvite(f.uuid());
				FriendToasts.join(joinTo);
			}) + 4;
		}
		if (inServer && f.online()) {
			bx += button(g, mx, my, "invite", bx, by, 0, 15, tr("buzclient.friends.invite"), false, () -> {
				sync().invite(f.uuid());
				say("buzclient.friends.invite_sending", false, f.name());
			}) + 4;
		}
		button(g, mx, my, "remove", bx, by, 0, 15, tr("buzclient.friends.remove"), false, () -> {
			sync().removeFriend(f.uuid());
			selected = null;
		});
		int top = by + 20;
		if (invite != null) {
			Render2D.roundRect(g, x, top, w, 14, 3, Colors.withAlpha(Theme.accent(), 45));
			Render2D.text(g, font(), Render2D.ellipsize(font(), tr("buzclient.friends.invited_you", invite.server()), w - 8), x + 4, top + 3, 1f, Theme.TEXT, false);
			top += 18;
		}

		// messaggi, dal basso
		int inputY = y + h - 15;
		chat.x = x;
		chat.y = inputY;
		chat.w = w;
		chat.height(15);
		int areaTop = top;
		int areaBottom = inputY - 4;
		List<Friends.Message> msgs = friends.chat(f.uuid());
		int maxW = Math.round(w * 0.75f);
		List<List<String>> wrapped = new ArrayList<>();
		int total = 0;
		for (Friends.Message m : msgs) {
			List<String> lines = wrap(m.text(), maxW - 10);
			wrapped.add(lines);
			total += lines.size() * 10 + 8;
		}
		chatScrollTarget = Math.clamp(chatScrollTarget, 0, Math.max(0, total - (areaBottom - areaTop)));
		float off = chatScroll.target(chatScrollTarget).get();
		g.enableScissor(x - 2, areaTop, x + w + 2, areaBottom);
		if (msgs.isEmpty()) {
			Render2D.label(g, font(), tr("buzclient.friends.no_messages", f.name()), x + w / 2f, (areaTop + areaBottom) / 2f, 1f, 0, Theme.FAINT);
		}
		float my2 = areaBottom + off;
		long now = System.currentTimeMillis();
		for (int i = msgs.size() - 1; i >= 0; i--) {
			Friends.Message m = msgs.get(i);
			List<String> lines = wrapped.get(i);
			int bw = 0;
			for (String l : lines) {
				bw = Math.max(bw, font().width(l));
			}
			bw += 10;
			int bh = lines.size() * 10 + 4;
			my2 -= bh + 4;
			// i messaggi nuovi salgono dal basso
			float e = Theme.animations() ? Anim.easeOutCubic(Math.clamp((now - m.at()) / 220f, 0, 1)) : 1;
			float yy = my2 + (1 - e) * 10;
			float bxx = m.mine() ? x + w - bw : x;
			int color = m.mine() ? Colors.withAlpha(Theme.accent(), m.delivered() ? 200 : 90) : Theme.SURFACE_HOVER;
			Render2D.roundRect(g, bxx, yy, bw, bh, 5, color);
			int textColor = m.mine() ? Colors.readableTextOn(Theme.accent()) : Theme.TEXT;
			for (int k = 0; k < lines.size(); k++) {
				Render2D.text(g, font(), lines.get(k), bxx + 5, yy + 3 + k * 10, 1f, textColor, false);
			}
			if (m.mine() && !m.delivered() && i == msgs.size() - 1) {
				Render2D.text(g, font(), tr("buzclient.friends.not_delivered"), x + w - font().width(tr("buzclient.friends.not_delivered")) * 0.75f, yy + bh + 1, 0.75f, Theme.OFF, false);
			}
			if (my2 < areaTop - 40) {
				break;
			}
		}
		g.disableScissor();
		// anche agli amici offline: il messaggio aspetta sul server finché non si collegano
		chat.setPlaceholder(f.online() ? tr("buzclient.friends.chat_hint") : tr("buzclient.friends.chat_offline", f.name()));
		chat.render(g, mx, my);
	}

	/** Pulsante con testo; con {@code w} 0 si allarga al testo. Restituisce la larghezza usata. */
	private float button(GuiGraphicsExtractor g, int mx, int my, String key, float x, float y, float w, float h, String label, boolean primary, Runnable action) {
		if (w <= 0) {
			w = font().width(label) + 14;
		}
		boolean hot = Render2D.inside(mx, my, x, y, w, h);
		fx.get(key, hot).button(g, x, y, w, h, primary);
		Render2D.label(g, font(), label, x + w / 2f, y + h / 2f, 1f, 0, primary ? Colors.readableTextOn(Theme.accent()) : Theme.TEXT);
		hits.add(new Hit(x, y, w, h, action));
		return w;
	}

	private void icon(GuiGraphicsExtractor g, int mx, int my, String key, float x, float y, String glyph, int color, Runnable action) {
		boolean hot = Render2D.inside(mx, my, x, y, 14, 14);
		ButtonFx b = fx.get(key, hot);
		b.box(g, x, y, 14, 14, 7, Colors.lerp(Theme.SURFACE, Colors.withAlpha(color, 120), b.hover), 0);
		Render2D.label(g, font(), glyph, x + 7, y + 7, 1f, 0, Colors.lerp(color, 0xFFFFFFFF, b.hover));
		hits.add(new Hit(x, y, 14, 14, action));
	}

	/** Divide un testo in righe larghe al massimo {@code max} pixel, spezzando le parole troppo lunghe. */
	static List<String> wrap(String text, int max) {
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			String tryLine = line.isEmpty() ? word : line + " " + word;
			if (font().width(tryLine) <= max) {
				line.setLength(0);
				line.append(tryLine);
				continue;
			}
			if (!line.isEmpty()) {
				out.add(line.toString());
				line.setLength(0);
			}
			String w = word;
			while (font().width(w) > max && w.length() > 1) {
				int n = w.length();
				while (n > 1 && font().width(w.substring(0, n)) > max) {
					n--;
				}
				out.add(w.substring(0, n));
				w = w.substring(n);
			}
			line.append(w);
		}
		if (!line.isEmpty() || out.isEmpty()) {
			out.add(line.toString());
		}
		return out;
	}

	// ------------------------------------------------------------------ input

	boolean mouseClicked(double mx, double my, int button) {
		boolean a = add.mouseClicked(mx, my, button);
		boolean c = chat.mouseClicked(mx, my, button);
		if (a || c) {
			return true;
		}
		// dall'ultimo aggiunto: i pulsanti piccoli sopra le righe vincono
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (Render2D.inside(mx, my, h.x, h.y, h.w, h.h)) {
				h.action.run();
				return true;
			}
		}
		for (Row r : rows) {
			if (my >= r.y && my < r.y + ROW_H && Render2D.inside(mx, my, add.x, r.y, add.w + 18, ROW_H)) {
				selected = r.friend.uuid();
				chatScrollTarget = 0;
				return true;
			}
		}
		return false;
	}

	boolean mouseScrolled(double mx, double my, double v) {
		if (mx < add.x + add.w + 18) {
			scrollTarget -= (float) v * 24;
		} else {
			chatScrollTarget += (float) v * 20;
		}
		return true;
	}

	boolean keyPressed(KeyEvent e) {
		return add.keyPressed(e) || chat.keyPressed(e);
	}

	boolean charTyped(CharacterEvent e) {
		return add.charTyped(e) || chat.charTyped(e);
	}

	void close() {
		add.setFocused(false);
		chat.setFocused(false);
	}
}
