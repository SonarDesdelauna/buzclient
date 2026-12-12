package dev.buzclient.core.hud;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/**
 * Modulo HUD fatto di righe di testo. Le righe vengono ricalcolate al massimo ogni
 * {@link #refreshMs()} millisecondi, così larghezza, altezza e disegno dello stesso fotogramma
 * usano gli stessi valori e non si creano stringhe nuove a ogni frame.
 */
public abstract class TextHudModule extends HudModule {
	private static final int LINE_GAP = 1;

	private final List<String> lines = new ArrayList<>();
	private final List<String> scratch = new ArrayList<>();
	private long lastRefresh;
	/** Vero finché le righe non sono mai state calcolate o dopo {@link #invalidate()}. */
	private boolean stale = true;
	private boolean lastEditing;
	private int cachedWidth;

	protected TextHudModule(String id, boolean enabledByDefault, HudPosition defaultPosition) {
		super(id, enabledByDefault, defaultPosition);
	}

	/** Riempie {@code out} con le righe da mostrare. Se {@code editing} e non ci sono dati, usa valori di esempio. */
	protected abstract void collect(Minecraft mc, boolean editing, List<String> out);

	/** Ogni quanto ricalcolare le righe. */
	protected long refreshMs() {
		return 100;
	}

	/** Colore della riga {@code index}: di default il colore testo del modulo. */
	protected int lineColor(int index, String line) {
		return textColor.argb();
	}

	/** Testo tradotto con argomenti. */
	protected static String tr(String key, Object... args) {
		return Component.translatable(key, args).getString();
	}

	/** Forza il ricalcolo al prossimo accesso (es. dopo il cambio di un'impostazione). */
	protected final void invalidate() {
		stale = true;
	}

	protected final List<String> lines(Minecraft mc) {
		long now = Util.getMillis();
		boolean ed = editing();
		if (stale || ed != lastEditing || now - lastRefresh >= refreshMs()) {
			stale = false;
			lastRefresh = now;
			lastEditing = ed;
			scratch.clear();
			collect(mc, ed, scratch);
			lines.clear();
			lines.addAll(scratch);
			int w = 0;
			for (String s : lines) {
				w = Math.max(w, font().width(s));
			}
			cachedWidth = w;
		}
		return lines;
	}

	@Override
	public boolean shouldRender(Minecraft mc) {
		return !lines(mc).isEmpty();
	}

	@Override
	public int contentWidth(Minecraft mc) {
		lines(mc);
		return cachedWidth;
	}

	@Override
	public int contentHeight(Minecraft mc) {
		int n = Math.max(1, lines(mc).size());
		return n * (font().lineHeight + LINE_GAP) - LINE_GAP - 1;
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
		List<String> list = lines(mc);
		for (int i = 0; i < list.size(); i++) {
			g.text(font(), list.get(i), 0, i * (font().lineHeight + LINE_GAP), lineColor(i, list.get(i)), shadow.get());
		}
	}
}
