package dev.buzclient.gui;

import dev.buzclient.render.Anim;
import dev.buzclient.render.Colors;
import dev.buzclient.render.Render2D;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Notifiche di BuzClient: schede in alto a destra con lo stile del client, al posto di quelle di Minecraft. */
public final class Notifications {
	private static final int WIDTH = 176;
	private static final int MARGIN = 6;
	private static final int GAP = 4;
	private static final int MAX = 5;
	private static final long SHOW_MS = 5000;
	private static final long FADE_MS = 220;

	private static final class Note {
		final Object key;
		String title;
		String text;
		ItemStack item;
		Identifier icon;
		/** Immagine (per esempio la copertina) da disegnare al posto dell'icona; null finché non è pronta. */
		java.util.function.Supplier<Identifier> image;
		long start;
		final Anim y = new Anim(-1, 16);

		Note(Object key) {
			this.key = key;
		}
	}

	private static final List<Note> NOTES = new ArrayList<>();

	private Notifications() {
	}

	/** Mostra o aggiorna (stessa {@code key}) una notifica con un'icona di BuzClient. */
	public static void show(Object key, String title, String text, Identifier icon) {
		put(key, title, text, null, icon == null ? UiIcons.LOGO : icon);
	}

	/** Come {@link #show}, con un'immagine quadrata (es. copertina) che riempie il riquadro; finché è null, {@code icon}. */
	public static void show(Object key, String title, String text, Identifier icon, java.util.function.Supplier<Identifier> image) {
		put(key, title, text, null, icon == null ? UiIcons.LOGO : icon);
		synchronized (Notifications.class) {
			NOTES.stream().filter(x -> key.equals(x.key)).findFirst().ifPresent(n -> n.image = image);
		}
	}

	/** Come {@link #show}, con un oggetto come icona. */
	public static void show(Object key, String title, String text, ItemStack item) {
		put(key, title, text, item == null || item.isEmpty() ? null : item, item == null || item.isEmpty() ? UiIcons.LOGO : null);
	}

	private static synchronized void put(Object key, String title, String text, ItemStack item, Identifier icon) {
		long now = System.currentTimeMillis();
		Note n = key == null ? null : NOTES.stream().filter(x -> key.equals(x.key)).findFirst().orElse(null);
		if (n == null) {
			n = new Note(key);
			NOTES.add(0, n);
			n.start = now;
		} else if (now - n.start > FADE_MS) {
			// già entrata: resta al suo posto e riparte il tempo
			n.start = now - FADE_MS;
		}
		n.title = title == null ? "" : title;
		n.text = text == null || text.isBlank() ? null : text;
		n.item = item;
		n.icon = icon;
		n.image = null;
		while (NOTES.size() > MAX) {
			NOTES.remove(NOTES.size() - 1);
		}
	}

	public static synchronized void clear() {
		NOTES.clear();
	}

	public static synchronized void render(GuiGraphicsExtractor g, int screenW) {
		if (NOTES.isEmpty()) {
			return;
		}
		long now = System.currentTimeMillis();
		NOTES.removeIf(n -> now - n.start > SHOW_MS + FADE_MS);
		Font font = Theme.font();
		float y = MARGIN;
		for (Note n : NOTES) {
			List<String> lines = n.text == null ? List.of() : FriendsPanel.wrap(n.text, WIDTH - 40);
			if (lines.size() > 2) {
				lines = List.of(lines.get(0), Render2D.ellipsize(font, lines.get(1) + "…", WIDTH - 40));
			}
			int h = 14 + 10 + lines.size() * 10 + (lines.isEmpty() ? -4 : 0);
			if (n.y.get() < 0) {
				n.y.snap(y);
			}
			float ny = Theme.animations() ? n.y.target(y).get() : y;
			long age = now - n.start;
			float in = Theme.animations() ? Anim.easeOutCubic(Math.clamp(age / (float) FADE_MS, 0, 1)) : 1;
			float out = Math.clamp((SHOW_MS + FADE_MS - age) / (float) FADE_MS, 0, 1);
			float k = Math.min(in, out);
			float x = screenW - MARGIN - WIDTH + (1 - k) * (WIDTH + MARGIN);
			draw(g, font, n, x, ny, h, lines, k, Math.clamp(age / (float) SHOW_MS, 0, 1));
			y += h + GAP;
		}
	}

	private static void draw(GuiGraphicsExtractor g, Font font, Note n, float x, float y, int h, List<String> lines, float alpha, float progress) {
		Render2D.shadow(g, x, y, WIDTH, h, 6, 5, Math.round(90 * alpha));
		Render2D.roundRect(g, x, y, WIDTH, h, 6, Colors.fade(Theme.panel() | 0xF0000000, alpha));
		Render2D.roundOutline(g, x, y, WIDTH, h, 6, 0.5f, Colors.fade(Theme.EDGE, alpha));
		// icona in un riquadro tondo a sinistra
		float ix = x + 8;
		float iy = y + h / 2f - 10;
		Identifier img = null;
		if (n.image != null) {
			try {
				img = n.image.get();
			} catch (RuntimeException e) {
				n.image = null;
			}
		}
		if (img != null) {
			g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, img, Math.round(ix), Math.round(iy), 0f, 0f, 20, 20, 256, 256, 256, 256, Colors.fade(0xFFFFFFFF, alpha));
		} else {
			Render2D.roundRect(g, ix, iy, 20, 20, 5, Colors.fade(Theme.SURFACE, alpha));
		}
		if (img != null) {
			// copertina già disegnata
		} else if (n.item != null) {
			g.pose().pushMatrix();
			g.pose().translate(ix + 2, iy + 2);
			g.item(n.item, 0, 0);
			g.pose().popMatrix();
		} else {
			UiIcons.draw(g, n.icon, ix + 10, iy + 10, 12, Colors.fade(0xFFFFFFFF, alpha));
		}
		float tx = x + 34;
		int tw = WIDTH - 40;
		Render2D.text(g, font, Render2D.ellipsize(font, n.title, tw), tx, y + 8, 1f, Colors.fade(Theme.TEXT, alpha), false);
		float ly = y + 19;
		for (String line : lines) {
			Render2D.text(g, font, line, tx, ly, 1f, Colors.fade(Theme.MUTED, alpha), false);
			ly += 10;
		}
		// tempo che resta, come un filo in basso
		Render2D.roundRect(g, x + 6, y + h - 2.5f, (WIDTH - 12) * (1 - progress), 1, 0.5f, Colors.fade(Colors.withAlpha(Theme.accent(), 120), alpha));
	}
}
