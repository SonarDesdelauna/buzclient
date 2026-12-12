package dev.buzclient.module.music;

import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudModule;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.module.Category;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.ColorSetting;
import dev.buzclient.core.setting.NumberSetting;
import dev.buzclient.lyrics.Lyrics;
import dev.buzclient.lyrics.LyricsService;
import dev.buzclient.music.MediaService;
import dev.buzclient.music.MediaState;
import dev.buzclient.render.Colors;
import dev.buzclient.render.Render2D;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Testo in stile karaoke/sottotitolo, posizionabile a parte (di default sopra la hotbar): riga attiva grande che
 * si riempie di colore da sinistra a destra (parola per parola se il file LRC lo permette, altrimenti
 * interpolato sulla durata della riga), riga successiva più piccola, passaggio fra le righe con
 * scorrimento + dissolvenza di 200 ms.
 */
public final class LyricsKaraokeModule extends HudModule {
	private static final long TRANSITION_MS = 200;
	private static final float BIG = 1.4f;
	private static final float SMALL = 0.9f;
	private static final int LINE_GAP = 4;

	private final NowPlayingModule player;
	private final MediaService service;
	private final LyricsService lyrics;
	private final NumberSetting width;
	private final BoolSetting showNext;
	private final BoolSetting useAccent;
	private final ColorSetting fillColor;

	private int shownIndex = Integer.MIN_VALUE;
	private int previousIndex = Integer.MIN_VALUE;
	private long changedAt;
	private Lyrics shownLyrics;

	public LyricsKaraokeModule(NowPlayingModule player, MediaService service, LyricsService lyrics) {
		super("lyrics_karaoke", Category.MUSIC, true, new HudPosition(HudAnchor.BOTTOM_CENTER, 0f, -0.2f), false);
		this.player = player;
		this.service = service;
		this.lyrics = lyrics;
		this.width = add(new NumberSetting("width", "buzclient.setting.karaoke_width", 280, 150, 480, 10));
		this.showNext = add(new BoolSetting("show_next", "buzclient.setting.karaoke_next", true));
		this.useAccent = add(new BoolSetting("use_accent", "buzclient.setting.karaoke_accent", true));
		this.fillColor = add(new ColorSetting("fill_color", "buzclient.setting.karaoke_fill", 0xFFEDEDED));
	}

	@Override
	protected void onEnable() {
		service.acquire(id());
	}

	@Override
	protected void onDisable() {
		service.release(id());
	}

	@Override
	public int contentWidth(Minecraft mc) {
		return (int) Math.round(width.get());
	}

	@Override
	public int contentHeight(Minecraft mc) {
		int big = Math.round(font().lineHeight * BIG);
		return big + (showNext.get() ? LINE_GAP + Math.round(font().lineHeight * SMALL) : 0);
	}

	@Override
	public boolean shouldRender(Minecraft mc) {
		if (service.state().visibleTrack(System.currentTimeMillis()) == null) {
			return false;
		}
		Lyrics l = lyrics.state().lyrics();
		return lyrics.state().status() == LyricsService.Status.READY
				&& (l.synced() || l.kind() == Lyrics.Kind.INSTRUMENTAL);
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
		long now = System.currentTimeMillis();
		Font font = font();
		int w = contentWidth(mc);
		boolean real = shouldRender(mc);
		float alpha = real ? player.pausedAlpha() : 1f;
		int base = Colors.fade(Colors.withAlpha(textColor.argb(), 150), alpha);
		int fill = Colors.fade(useAccent.get() ? player.accent() : fillColor.argb(), alpha);
		int small = Colors.fade(Colors.withAlpha(textColor.argb(), 120), alpha);

		if (!real) {
			// editor HUD: riga di esempio riempita a metà
			drawLine(g, font, Component.translatable("buzclient.lyrics.sample_current").getString(), w, 0, BIG, base, fill, 0.5f, 1f);
			if (showNext.get()) {
				drawLine(g, font, Component.translatable("buzclient.lyrics.sample_next").getString(), w, nextY(font), SMALL, small, small, 0f, 1f);
			}
			return;
		}
		Lyrics l = lyrics.state().lyrics();
		if (l.kind() == Lyrics.Kind.INSTRUMENTAL) {
			drawLine(g, font, "♪ " + Component.translatable("buzclient.lyrics.instrumental").getString(), w, 0, BIG, base, base, 0f, 1f);
			return;
		}
		long pos = player.lyricsPositionMs(now);
		// la riga nuova entra con l'animazione prima del suo tempo, così è già ferma e leggibile quando parte il canto
		int idx = l.indexAt(pos + TRANSITION_MS);
		if (l != shownLyrics) {
			shownLyrics = l;
			shownIndex = idx;
			previousIndex = Integer.MIN_VALUE;
		} else if (idx != shownIndex) {
			previousIndex = shownIndex;
			shownIndex = idx;
			changedAt = now;
		}
		float t = Math.min(1f, (now - changedAt) / (float) TRANSITION_MS);
		float ease = 1 - (1 - t) * (1 - t);
		List<Lyrics.LyricLine> lines = l.lines();
		int bigH = Math.round(font.lineHeight * BIG);

		// riga precedente che esce verso l'alto
		if (t < 1f && previousIndex >= 0 && previousIndex < lines.size()) {
			float y = -bigH * 0.6f * ease;
			drawLine(g, font, text(lines.get(previousIndex)), w, y, BIG, Colors.fade(fill, 1 - ease), fill, 1f, 1 - ease);
		}
		// riga attiva che entra dal basso
		float yIn = (1 - ease) * (bigH * 0.6f);
		if (idx >= 0) {
			Lyrics.LyricLine line = lines.get(idx);
			drawLine(g, font, text(line), w, yIn, BIG, base, fill, progress(font, line, pos), ease);
		} else if (!lines.isEmpty()) {
			// prima che inizi il testo: un piccolo conto alla rovescia di note
			drawLine(g, font, "♪", w, yIn, BIG, base, base, 0f, ease);
		}
		if (showNext.get() && idx + 1 < lines.size()) {
			drawLine(g, font, text(lines.get(idx + 1)), w, nextY(font) + yIn * 0.5f, SMALL, small, small, 0f, ease);
		}
	}

	private int nextY(Font font) {
		return Math.round(font.lineHeight * BIG) + LINE_GAP;
	}

	private static String text(Lyrics.LyricLine line) {
		return line.pause() ? "♪ ♪ ♪" : line.text();
	}

	/**
	 * Quanto della riga è "cantato" (0..1), in larghezza di testo. Con i tempi per parola segue le parole;
	 * altrimenti interpola su una durata stimata (non oltre l'inizio della riga successiva), così le righe
	 * seguite da una lunga pausa strumentale non si riempiono troppo piano.
	 */
	static float progress(Font font, Lyrics.LyricLine line, long pos) {
		if (line.pause()) {
			return 0f;
		}
		List<Lyrics.Word> words = line.words();
		if (!words.isEmpty() && font != null) {
			int total = font.width(line.text());
			if (total <= 0) {
				return 0f;
			}
			float done = 0;
			for (int i = 0; i < words.size(); i++) {
				Lyrics.Word wd = words.get(i);
				long start = wd.startMs();
				long end = i + 1 < words.size() ? words.get(i + 1).startMs() : Math.max(start + 300, line.endMs());
				int ww = font.width(wd.text());
				if (pos >= end) {
					done += ww;
				} else if (pos > start) {
					done += ww * (pos - start) / (float) Math.max(1, end - start);
					break;
				} else {
					break;
				}
			}
			return Math.clamp(done / total, 0f, 1f);
		}
		// senza tempi per parola: si segue la durata vera della riga (fino alla successiva), divisa per sillabe e
		// non per lettere, così le parole lunghe ma veloci non rallentano il riempimento
		String[] parts = line.text().trim().split("\\s+");
		int[] syl = new int[parts.length];
		int total = 0;
		for (int i = 0; i < parts.length; i++) {
			syl[i] = syllables(parts[i]);
			total += syl[i];
		}
		long dur = line.endMs() - line.startMs();
		// il canto più lento credibile (~0,8 s a sillaba, per le parole tirate lunghe): oltre, il resto della riga è una pausa strumentale
		long slowest = Math.max(2000, total * 800L);
		long sung = dur <= slowest ? Math.round(dur * 0.92) : slowest;
		float sylDone = Math.clamp((pos - line.startMs()) / (float) Math.max(1, sung), 0f, 1f) * total;
		float wTotal = 0;
		float[] w = new float[parts.length];
		for (int i = 0; i < parts.length; i++) {
			w[i] = (font != null ? font.width(parts[i]) : parts[i].length()) + (i + 1 < parts.length ? (font != null ? font.width(" ") : 1) : 0);
			wTotal += w[i];
		}
		float done = 0;
		for (int i = 0; i < parts.length && sylDone > 0; i++) {
			float part = Math.min(1f, sylDone / syl[i]);
			done += w[i] * part;
			sylDone -= syl[i];
		}
		return wTotal <= 0 ? 0f : Math.clamp(done / wTotal, 0f, 1f);
	}

	/** Sillabe approssimate: gruppi di vocali (vale per italiano, inglese e spagnolo), almeno 1. */
	static int syllables(String word) {
		int n = 0;
		boolean vowel = false;
		String s = word.toLowerCase(java.util.Locale.ROOT);
		for (int i = 0; i < s.length(); i++) {
			boolean v = "aeiouyàèéìíòóùú".indexOf(s.charAt(i)) >= 0;
			if (v && !vowel) {
				n++;
			}
			vowel = v;
		}
		// "e" muta finale inglese (time, love)
		if (n > 1 && s.endsWith("e") && !s.endsWith("le") && s.length() > 3 && "aeiouy".indexOf(s.charAt(s.length() - 2)) < 0) {
			n--;
		}
		return Math.max(1, n);
	}

	/** Disegna una riga centrata, riempita di {@code fill} fino a {@code fraction}. */
	private void drawLine(GuiGraphicsExtractor g, Font font, String s, int w, float y, float scale, int base, int fill,
			float fraction, float alpha) {
		if (s.isEmpty() || alpha <= 0.02f) {
			return;
		}
		float sc = scale;
		int tw = font.width(s);
		if (tw * sc > w) {
			sc = Math.max(scale * 0.65f, w / (float) tw);
		}
		if (tw * sc > w) {
			s = Render2D.ellipsize(font, s, (int) (w / sc));
			tw = font.width(s);
		}
		float x = (w - tw * sc) / 2f;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(sc, sc);
		g.text(font, s, 0, 0, Colors.fade(base, alpha), shadow.get());
		int filled = Math.round(tw * fraction);
		if (filled > 0) {
			g.enableScissor(0, -1, filled, font.lineHeight + 1);
			g.text(font, s, 0, 0, Colors.fade(fill, alpha), shadow.get());
			g.disableScissor();
		}
		g.pose().popMatrix();
	}
}
