package dev.buzclient.module.music;

import com.mojang.blaze3d.platform.NativeImage;
import dev.buzclient.BuzClient;
import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudModule;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.module.Category;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.ColorSetting;
import dev.buzclient.core.setting.ModeSetting;
import dev.buzclient.core.setting.NumberSetting;
import dev.buzclient.music.MediaService;
import dev.buzclient.music.MediaState;
import dev.buzclient.music.PositionTracker;
import dev.buzclient.lyrics.Lyrics;
import dev.buzclient.lyrics.LyricsService;
import dev.buzclient.gui.Theme;
import dev.buzclient.gui.UiIcons;
import dev.buzclient.render.Anim;
import dev.buzclient.render.Colors;
import dev.buzclient.render.Render2D;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Widget "In riproduzione": legge quello che suona in Windows (SMTC) tramite il bridge, senza collegare account.
 * Due layout (compatto e scheda), copertina, barra di avanzamento, pulsanti, colore d'accento preso dalla
 * copertina. I pulsanti si usano dal menu di pausa, dalla chat o tenendo premuto Alt sinistro.
 */
public final class NowPlayingModule extends HudModule {
	private static final List<String> LAYOUTS = List.of("card", "compact");
	private static final List<String> IDLE = List.of("hide", "message");

	private static final int CARD_ART = 44;
	private static final int COMPACT_ART = 20;
	private static final int BTN_SPACING = 24;
	private static final int MARQUEE_GAP = 24;
	private static final int PROGRESS_ROW = 17;
	private static final int CONTROLS_ROW = 21;
	private static final long PRESS_MS = 420;
	private static final long TRACK_MS = 380;
	/** Vecchio sfondo predefinito, troppo trasparente per leggere il testo: diventa quasi opaco. */
	private static final int OLD_DEFAULT_BACKGROUND = 0x8C14161E;
	/** Solo sviluppo: misura il tempo di disegno del widget e lo scrive nel log. */
	private static final boolean PROFILE = System.getenv("BUZ_DEBUG_SCREEN") != null;
	private long profileNanos;
	private int profileFrames;

	private enum Button { SHUFFLE, PREVIOUS, PLAY_PAUSE, NEXT, REPEAT }

	private static final Button[] BUTTONS = Button.values();

	private final MediaService service;
	private final ModeSetting layout;
	private final NumberSetting width;
	private final BoolSetting showArtwork;
	private final BoolSetting showProgress;
	private final BoolSetting showControls;
	private final BoolSetting dynamicAccent;
	private final ColorSetting accentColor;
	private final ModeSetting idleMode;
	private final NumberSetting pausedOpacity;
	private final BoolSetting trackToast;
	private final BoolSetting showOnPause;
	private final BoolSetting showOnTitle;
	private final BoolSetting altInteract;
	private final BoolSetting hotkeys;
	private final BoolSetting lyricsOnline;
	private final NumberSetting lyricsOffset;
	private final LyricsService lyrics;
	/**
	 * Piccolo anticipo perché la riga nuova finisca di entrare (200 ms di animazione) mentre inizia a essere cantata.
	 * Il ritardo con cui arriva la posizione è già compensato dall'orario che la accompagna ({@link PositionTracker}):
	 * un anticipo più grande faceva arrivare il testo prima della voce.
	 */
	/** Anticipo fisso del testo: compensa il ritardo con cui i player (Spotify in testa) segnalano la posizione. */
	private static final long LYRICS_LEAD_MS = 350;
	/** Fino a quando mostrare l'offset appena cambiato con [ e ]. */
	private long offsetShownUntil;

	private final PositionTracker tracker = new PositionTracker();
	private MediaState.Playback lastPlayback;
	private String lastTrackKey;
	private boolean seenFirstTrack;

	private Identifier artTexture;
	private String artHash;
	private int accent = 0xFFFFB020;
	private long lastFrameMs;

	// animazioni dei pulsanti, della barra e del cambio brano
	private final Anim[] hoverAnim = new Anim[Button.values().length];
	private final Anim[] activeAnim = new Anim[Button.values().length];
	private final long[] pressedAt = new long[Button.values().length];
	private final Anim playAnim = new Anim(0, 18);
	private final Anim barAnim = new Anim(0, 18);
	private String drawnTrack;
	private long trackSince;
	/** Pixel fisici per unità del widget nel frame corrente. */
	private float px = 1f;

	/** Mouse in coordinate GUI quando un'interazione è possibile, altrimenti negativo. */
	private double hoverX = -1;
	private double hoverY = -1;
	private boolean dragging;
	private float dragFraction;
	/** Sulla schermata del titolo: mini lettore compatto in basso a sinistra, lontano dai pulsanti. */
	private boolean titleMode;
	private static final int TITLE_WIDTH = 138;


	public NowPlayingModule(MediaService service, LyricsService lyrics) {
		super("now_playing", Category.MUSIC, true, new HudPosition(HudAnchor.TOP_RIGHT, -0.005f, 0.3f), true);
		this.service = service;
		for (int i = 0; i < hoverAnim.length; i++) {
			hoverAnim[i] = new Anim(0, 18);
			activeAnim[i] = new Anim(0, 12);
		}
		this.lyrics = lyrics;
		this.layout = add(new ModeSetting("layout", "buzclient.setting.music_layout", "card", LAYOUTS));
		this.width = add(new NumberSetting("width", "buzclient.setting.music_width", 180, 130, 320, 5));
		this.showArtwork = add(new BoolSetting("show_artwork", "buzclient.setting.show_artwork", true));
		this.showProgress = add(new BoolSetting("show_progress", "buzclient.setting.show_progress", true));
		this.showControls = add(new BoolSetting("show_controls", "buzclient.setting.show_controls", true));
		this.dynamicAccent = add(new BoolSetting("dynamic_accent", "buzclient.setting.dynamic_accent", true));
		this.accentColor = add(new ColorSetting("accent_color", "buzclient.setting.music_accent", 0xFFEDEDED));
		this.idleMode = add(new ModeSetting("idle", "buzclient.setting.music_idle", "hide", IDLE));
		this.pausedOpacity = add(new NumberSetting("paused_opacity", "buzclient.setting.paused_opacity", 0.6, 0.2, 1.0, 0.05));
		this.trackToast = add(new BoolSetting("track_toast", "buzclient.setting.track_toast", true));
		this.showOnPause = add(new BoolSetting("show_on_pause", "buzclient.setting.show_on_pause", true));
		this.showOnTitle = add(new BoolSetting("show_on_title", "buzclient.setting.show_on_title", true));
		this.altInteract = add(new BoolSetting("alt_interact", "buzclient.setting.alt_interact", true));
		this.hotkeys = add(new BoolSetting("hotkeys", "buzclient.setting.music_hotkeys", true));
		this.lyricsOnline = add(new BoolSetting("lyrics_online", "buzclient.setting.lyrics_online", true));
		this.lyricsOffset = add(new NumberSetting("lyrics_offset", "buzclient.setting.lyrics_offset", 0, -2000, 2000, 50));
		service.onFailure(f -> Minecraft.getInstance().execute(() -> showFailure(f)));
	}

	public boolean showOnPause() {
		return showOnPause.get();
	}

	public boolean showOnTitle() {
		return showOnTitle.get();
	}

	public boolean altInteract() {
		return altInteract.get();
	}

	public boolean hotkeys() {
		return hotkeys.get();
	}

	public boolean lyricsOnline() {
		return lyricsOnline.get();
	}

	/** Colore d'accento attuale (dinamico dalla copertina), condiviso con il karaoke. */
	public int accent() {
		return accent;
	}

	public LyricsService lyrics() {
		return lyrics;
	}

	/** Allinea la stima della posizione all'ultimo dato del bridge. */
	private void syncTracker(long now) {
		MediaState s = service.state();
		MediaState.Track t = s.visibleTrack(now);
		MediaState.Playback p = s.playback();
		if (p != null && p != lastPlayback && t != null) {
			tracker.update(key(t), p.positionMs(), p.updatedAtEpochMs(), p.playing(), t.durationMs(), now);
			lastPlayback = p;
		} else if (t != null) {
			tracker.duration(t.durationMs());
		} else {
			tracker.reset();
			lastPlayback = null;
		}
	}

	public long positionMs(long now) {
		syncTracker(now);
		return tracker.position(now);
	}

	/** Posizione da usare per il testo: con l'offset globale e quello del brano (positivo = testo prima). */
	public long lyricsPositionMs(long now) {
		syncTracker(now);
		return tracker.unclamped(now) + LYRICS_LEAD_MS + Math.round(lyricsOffset.get()) + lyrics.state().trackOffsetMs();
	}

	public boolean playing() {
		MediaState.Playback p = service.state().playback();
		return p != null && p.playing();
	}

	public float pausedAlpha() {
		return playing() ? 1f : pausedOpacity.getFloat();
	}

	/** Testo da cercare: brano attuale se qualcuno mostra i testi, altrimenti niente. */
	public void updateLyricsRequest(boolean karaokeOn) {
		MediaState.Track t = service.state().track();
		boolean wanted = karaokeOn;
		if (!wanted || t == null) {
			if (t == null && service.state().visibleTrack(System.currentTimeMillis()) != null) {
				return; // brano sparito per un attimo (grazia): tieni il testo
			}
			lyrics.request(null);
			return;
		}
		lyrics.request(new LyricsService.Query(t.title(), t.artist(), t.album(), t.durationMs()));
	}

	/** Tasti [ e ]: sposta il testo del brano attuale. */
	public void nudgeLyrics(long deltaMs) {
		lyrics.nudgeOffset(deltaMs);
		offsetShownUntil = System.currentTimeMillis() + 1500;
	}

	public void cycleLayout() {
		layout.cycle();
	}

	private boolean card() {
		return !titleMode && "card".equals(layout.get());
	}

	public void setTitleMode(boolean value) {
		titleMode = value;
	}

	private float effectiveScale() {
		return titleMode ? 1f : scale.getFloat();
	}

	private int fullWidth(Minecraft mc) {
		return Math.round((contentWidth(mc) + PADDING * 2) * effectiveScale());
	}

	private int fullHeight(Minecraft mc) {
		return Math.round((contentHeight(mc) + PADDING * 2) * effectiveScale());
	}

	@Override
	protected boolean customBackground() {
		return true;
	}

	// ---------------------------------------------------------------- stato

	private MediaState.Track track(long now) {
		return service.state().visibleTrack(now);
	}

	private static String key(MediaState.Track t) {
		return t == null ? null : t.session() + '\u0000' + t.rawTitle() + '\u0000' + t.rawArtist();
	}

	@Override
	public boolean shouldRender(Minecraft mc) {
		MediaState s = service.state();
		if (s.status() == MediaState.Status.UNAVAILABLE) {
			return false;
		}
		return track(System.currentTimeMillis()) != null || "message".equals(idleMode.get());
	}

	/** Chiamato a ogni tick: avviso di cambio brano anche quando il widget non è visibile. */
	public void tick(Minecraft mc) {
		MediaState.Track t = service.state().track();
		String k = key(t);
		if (k != null && !k.equals(lastTrackKey)) {
			if (seenFirstTrack && trackToast.get() && isEnabled()) {
				String app = service.state().appName(t);
				String sub = t.artist().isEmpty() ? (app == null ? "" : app) : t.artist() + (app == null ? "" : " · " + app);
				String shownKey = key(t);
				dev.buzclient.gui.Notifications.show("music-track", t.title(), sub, dev.buzclient.gui.UiIcons.NOTE, () -> {
					// solo la copertina di questo brano (arriva un attimo dopo i dati)
					MediaState st = service.state();
					MediaState.Track now = st.track();
					MediaState.Artwork a = st.artwork();
					if (now == null || a == null || !shownKey.equals(key(now)) || !a.hash().equals(now.artworkHash())) {
						return null;
					}
					return texture(Minecraft.getInstance(), a);
				});
			}
			seenFirstTrack = true;
		}
		if (k != null) {
			lastTrackKey = k;
		}
	}

	private void showFailure(MediaService.Failure f) {
		Minecraft mc = Minecraft.getInstance();
		Component action = Component.translatable("buzclient.music.action." + f.action());
		MediaState s = service.state();
		String app = s.appName(s.track());
		Component msg = switch (f.error() == null ? "" : f.error()) {
			case "unsupported" -> Component.translatable("buzclient.music.unsupported",
					app == null ? Component.translatable("buzclient.music.this_app") : Component.literal(app), action);
			case "no_session" -> Component.translatable("buzclient.music.no_session");
			case "not_connected" -> Component.translatable("buzclient.music.not_connected");
			default -> Component.translatable("buzclient.music.command_failed", action);
		};
		dev.buzclient.gui.Notifications.show("music-error", Component.translatable("buzclient.module.now_playing").getString(), msg.getString(), dev.buzclient.gui.UiIcons.NOTE);
	}

	// ---------------------------------------------------------------- comandi

	/** Fa partire l'animazione di clic, anche quando il comando arriva dalla tastiera. */
	private void pressed(Button b) {
		pressedAt[b.ordinal()] = System.currentTimeMillis();
	}

	public void togglePlay() {
		pressed(Button.PLAY_PAUSE);
		service.command(null, "toggle", null);
	}

	public void next() {
		pressed(Button.NEXT);
		service.command(null, "next", null);
	}

	public void previous() {
		pressed(Button.PREVIOUS);
		service.command(null, "previous", null);
	}

	/** Sposta la posizione di {@code deltaMs} rispetto alla stima attuale. */
	public void seekBy(long deltaMs) {
		long now = System.currentTimeMillis();
		MediaState.Track t = service.state().track();
		if (t == null) {
			return;
		}
		long target = Math.max(0, tracker.position(now) + deltaMs);
		if (t.durationMs() > 0) {
			target = Math.min(target, t.durationMs() - 1000);
		}
		seekTo(t, target);
	}

	private void seekTo(MediaState.Track t, long target) {
		long now = System.currentTimeMillis();
		MediaState.Playback p = service.state().playback();
		service.command(null, "seek", target);
		// aggiornamento ottimistico: la barra non torna indietro mentre il player esegue
		tracker.update(key(t), target, now, p != null && p.playing(), t.durationMs(), now);
	}

	/** Passa alla sessione successiva (+1) o precedente (−1) fra quelle aperte. */
	public void cycleSession(int dir) {
		MediaState s = service.state();
		List<MediaState.SessionInfo> list = s.sessions();
		if (list.size() < 2) {
			return;
		}
		String cur = s.track() != null ? s.track().session() : s.currentSession();
		int i = 0;
		for (int j = 0; j < list.size(); j++) {
			if (list.get(j).id().equals(cur)) {
				i = j;
			}
		}
		int n = Math.floorMod(i + dir, list.size());
		service.select(list.get(n).id());
	}

	// ---------------------------------------------------------------- dimensioni

	@Override
	public int contentWidth(Minecraft mc) {
		return titleMode ? TITLE_WIDTH : (int) Math.round(width.get());
	}

	@Override
	public int contentHeight(Minecraft mc) {
		if (!editing() && !titleMode && service.state().visibleTrack(System.currentTimeMillis()) == null) {
			return COMPACT_ART; // solo il messaggio "Niente in riproduzione"
		}
		if (!card()) {
			return COMPACT_ART + (showProgress.get() ? 2 : 0);
		}
		int h = CARD_ART;
		if (showProgress.get()) {
			h += PROGRESS_ROW;
		}
		if (showControls.get()) {
			h += CONTROLS_ROW;
		}
		return h;
	}

	/** Centro verticale della barra di avanzamento. */
	private float progressY() {
		return card() ? CARD_ART + 11 : COMPACT_ART + 1.5f;
	}

	/** Spazio per i tempi ai lati della barra (solo scheda). */
	private int timeW() {
		return card() ? 30 : 0;
	}

	private float barFraction(Minecraft mc, double lx) {
		return (float) Math.clamp((lx - timeW()) / (contentWidth(mc) - 2.0 * timeW()), 0, 1);
	}

	/** Centro verticale dei pulsanti. */
	private float controlsY() {
		return CARD_ART + (showProgress.get() ? PROGRESS_ROW : 0) + 12;
	}

	private float buttonX(Minecraft mc, Button b) {
		return contentWidth(mc) / 2f + (b.ordinal() - 2) * BTN_SPACING;
	}

	/**
	 * Scala da dare al testo perché ogni pixel del carattere cada su un pixel dello schermo. Con scale del widget
	 * "strane" (es. 0,65) si usa la dimensione nitida più vicina invece di rimpicciolire i caratteri già disegnati.
	 */
	private float unit(float textScale) {
		return Theme.interEnabled() ? Theme.density(px * textScale) / px : textScale;
	}

	private Font font(float textScale) {
		return Theme.interEnabled() ? Theme.fontAtDensity(Theme.density(px * textScale)) : Minecraft.getInstance().font;
	}

	private float textWidth(String s, float textScale) {
		return font(textScale).width(s) * unit(textScale);
	}

	private String fit(String s, float maxW, float textScale) {
		return Render2D.ellipsize(font(textScale), s, (int) (maxW / unit(textScale)));
	}

	/** Testo nitido: {@code cy} è il centro verticale delle maiuscole. L'origine è allineata ai pixel fisici. */
	private void crisp(GuiGraphicsExtractor g, String s, float x, float cy, float textScale, int color) {
		if (Colors.alpha(color) < 8 || s.isEmpty()) {
			return;
		}
		float u = unit(textScale);
		float y = cy - (Theme.interEnabled() ? 4f : 3.5f) * u;
		var m = g.pose();
		float ox = m.m20() * guiScale();
		float oy = m.m21() * guiScale();
		g.pose().pushMatrix();
		g.pose().translate((Math.round(ox + x * px) - ox) / px, (Math.round(oy + y * px) - oy) / px);
		g.pose().scale(u, u);
		g.text(font(textScale), s, 0, 0, color, false);
		g.pose().popMatrix();
	}

	private static int guiScale() {
		return Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
	}

	/** Disegna sopra una schermata (pausa, titolo) con lo stato hover del mouse. */
	public void renderOverlay(GuiGraphicsExtractor g, Minecraft mc, int mouseX, int mouseY) {
		setHover(mouseX, mouseY);
		if (!titleMode) {
			render(g, mc, false);
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(screenX(mc), screenY(mc));
		g.pose().translate(PADDING, PADDING);
		renderContent(g, mc, false);
		g.pose().popMatrix();
	}

	public void setHover(double x, double y) {
		hoverX = x;
		hoverY = y;
	}

	public void clearHover() {
		hoverX = -1;
		hoverY = -1;
		dragging = false;
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
		if (!PROFILE) {
			draw(g, mc, preview);
			return;
		}
		long t0 = System.nanoTime();
		draw(g, mc, preview);
		profileNanos += System.nanoTime() - t0;
		if (++profileFrames == 300) {
			BuzClient.LOG.info("[profilo] widget musica: {} us per frame", profileNanos / 300 / 1000.0);
			profileNanos = 0;
			profileFrames = 0;
		}
	}

	private void draw(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
		px = g.pose().m00() * guiScale();
		long now = System.currentTimeMillis();
		float dt = lastFrameMs == 0 ? 1000 : now - lastFrameMs;
		lastFrameMs = now;
		MediaState s = service.state();
		MediaState.Track t = track(now);
		boolean sample = t == null && preview;
		if (sample) {
			t = new MediaState.Track("preview", "", "", "", tr("buzclient.music.sample_title"), "BuzClient", "", 200_000, null);
		}
		MediaState.Playback p = sample ? null : s.playback();
		syncTracker(now);
		boolean playing = sample || p != null && p.playing();
		// in pausa si attenua solo la copertina: pannello e testo restano leggibili
		float artAlpha = playing || t == null ? 1f : Math.max(titleMode ? 0.9f : 0f, pausedOpacity.getFloat());

		int w = contentWidth(mc);
		int h = contentHeight(mc);
		int panel = backgroundColor.argb();
		if (panel == OLD_DEFAULT_BACKGROUND) {
			panel = Colors.withAlpha(panel, 0xE6);
		}
		if (background.get()) {
			Render2D.roundRect(g, -PADDING, -PADDING, w + PADDING * 2, h + PADDING * 2, 5, panel);
		}

		// accento: colore della copertina reso leggibile sul pannello, con transizione morbida
		int panelOpaque = 0xFF000000 | (panel & 0xFFFFFF);
		int target = accentColor.argb();
		if (dynamicAccent.get() && s.artwork() != null && t != null && !sample) {
			target = s.artwork().color();
		}
		target = Colors.ensureContrast(target, panelOpaque, 4.5);
		accent = Colors.lerp(accent, target, Math.min(1f, dt / 250f));

		if (t == null) {
			String msg = s.status() == MediaState.Status.CONNECTING ? tr("buzclient.music.connecting") : tr("buzclient.music.idle");
			UiIcons.draw(g, UiIcons.NOTE, 8, h / 2f, 12, accent);
			crisp(g, fit(msg, w - 20, 1f), 20, h / 2f, 1f, textColor.argb());
			return;
		}

		int art = card() ? CARD_ART : COMPACT_ART;
		int textX = 0;
		if (showArtwork.get()) {
			drawArtwork(g, mc, s, sample, art, artAlpha);
			textX = art + (card() ? 6 : 4);
		}
		int textW = w - textX;
		// cambio brano: il testo entra da destra in dissolvenza
		String k = key(t);
		if (!k.equals(drawnTrack)) {
			trackSince = drawnTrack == null ? 0 : now;
			drawnTrack = k;
		}
		float in = Theme.animations() ? Anim.easeOutCubic((now - trackSince) / (float) TRACK_MS) : 1f;
		float slide = textX + (1 - in) * 12;
		int text = textColor.argb();
		int muted = Colors.lerp(text, panelOpaque, 0.18f);
		int faint = Colors.lerp(text, panelOpaque, 0.35f);
		String app = sample ? "BuzClient" : s.appName(t);
		String artist = t.artist().isEmpty() ? (app == null ? "" : app) : t.artist();

		if (card()) {
			marquee(g, t.title(), slide, 8, textW - (1 - in) * 12, 1.25f, Colors.fade(text, in), now);
			crisp(g, fit(artist, textW, 1.15f), slide, 23, 1.15f, Colors.fade(muted, in));
			String sub = !t.album().isEmpty() && !t.album().equals(t.title()) ? t.album() : app == null || app.equals(artist) ? "" : app;
			crisp(g, fit(sub, textW, 1f), slide, 36, 1f, Colors.fade(faint, in));
		} else {
			marquee(g, t.title(), slide, 5, textW - (1 - in) * 12, 1f, Colors.fade(text, in), now);
			crisp(g, fit(artist, textW, 1f), slide, 15.5f, 1f, Colors.fade(muted, in));
		}

		long dur = t.durationMs();
		long pos = sample ? 74_000 : tracker.position(now);
		if (dragging && dur > 0) {
			pos = (long) (dragFraction * dur);
		}
		if (showProgress.get()) {
			drawProgress(g, mc, pos, dur, muted, p);
		}
		if (card() && showControls.get()) {
			drawControls(g, mc, p, playing, text, faint, now);
		}
	}

	private void drawArtwork(GuiGraphicsExtractor g, Minecraft mc, MediaState s, boolean sample, int size, float alpha) {
		MediaState.Artwork a = sample ? null : s.artwork();
		Identifier tex = a == null ? null : texture(mc, a);
		if (tex != null) {
			g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0f, 0f, size, size, 256, 256, 256, 256, Colors.fade(0xFFFFFFFF, alpha));
		} else {
			// segnaposto: quadrato con l'accento e una nota
			Render2D.roundRect(g, 0, 0, size, size, size * 4f / CARD_ART, Colors.fade(Colors.withAlpha(accent, 90), alpha));
			UiIcons.draw(g, UiIcons.NOTE, size / 2f, size / 2f, size / 2, Colors.fade(accent, alpha));
		}
	}

	/** Carica la copertina come texture; la precedente viene liberata. */
	private Identifier texture(Minecraft mc, MediaState.Artwork a) {
		if (a.hash().equals(artHash)) {
			return artTexture;
		}
		releaseArtwork(mc);
		artHash = a.hash();
		try {
			NativeImage img = NativeImage.read(a.png());
			roundCorners(img);
			Identifier id = BuzClient.id("music/art_" + a.hash().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""));
			mc.getTextureManager().register(id, new DynamicTexture(() -> "BuzClient artwork", img));
			artTexture = id;
		} catch (IOException | RuntimeException e) {
			BuzClient.LOG.debug("[BuzClient] Copertina non leggibile: {}", e.getMessage());
			artTexture = null;
		}
		return artTexture;
	}

	/** Angoli arrotondati come quelli della scheda (4 px su 44), con il bordo sfumato. */
	private static void roundCorners(NativeImage img) {
		int w = img.getWidth();
		int h = img.getHeight();
		float r = Math.min(w, h) * 4f / CARD_ART;
		int ri = (int) Math.ceil(r);
		for (int y = 0; y < ri; y++) {
			for (int x = 0; x < ri; x++) {
				float dx = r - x - 0.5f;
				float dy = r - y - 0.5f;
				float cover = Math.clamp(r - (float) Math.sqrt(dx * dx + dy * dy) + 0.5f, 0f, 1f);
				if (cover >= 1f) {
					continue;
				}
				int[][] corners = {{x, y}, {w - 1 - x, y}, {x, h - 1 - y}, {w - 1 - x, h - 1 - y}};
				for (int[] c : corners) {
					int px = img.getPixel(c[0], c[1]);
					int alpha = Math.round((px >>> 24) * cover);
					img.setPixel(c[0], c[1], (px & 0x00FFFFFF) | (alpha << 24));
				}
			}
		}
	}

	private void releaseArtwork(Minecraft mc) {
		if (artTexture != null) {
			mc.getTextureManager().release(artTexture);
			artTexture = null;
		}
		artHash = null;
	}

	@Override
	protected void onEnable() {
		service.acquire(id());
	}

	@Override
	protected void onDisable() {
		service.release(id());
		Minecraft mc = Minecraft.getInstance();
		if (mc != null) {
			mc.execute(() -> releaseArtwork(mc));
		}
	}

	private void marquee(GuiGraphicsExtractor g, String s, float x, float cy, float maxW, float textScale, int color, long now) {
		float tw = textWidth(s, textScale);
		if (tw <= maxW) {
			crisp(g, s, x, cy, textScale, color);
			return;
		}
		// pausa di 2 s all'inizio di ogni giro, poi scorre a 25 unità/s
		float cycle = tw + MARQUEE_GAP;
		long period = 2000 + (long) (cycle * 40);
		long phase = now % period;
		float off = phase < 2000 ? 0 : (phase - 2000) / 40f;
		g.enableScissor((int) x, (int) cy - 8, (int) Math.ceil(x + maxW), (int) cy + 9);
		if (off < tw) {
			crisp(g, s, x - off, cy, textScale, color);
		}
		if (cycle - off < maxW) {
			crisp(g, s, x - off + cycle, cy, textScale, color);
		}
		g.disableScissor();
	}

	private void drawProgress(GuiGraphicsExtractor g, Minecraft mc, long pos, long dur, int muted, MediaState.Playback p) {
		float y = progressY();
		int x = timeW();
		int w = contentWidth(mc) - 2 * x;
		float frac = dur > 0 ? Math.clamp((float) pos / dur, 0f, 1f) : 0f;
		boolean hot = dragging || interactive() && dur > 0 && p != null && p.controls().seek()
				&& overBar(mc, hoverLocalX(mc), hoverLocalY(mc));
		float grow = barAnim.target(hot ? 1 : 0).get();
		if (!Theme.animations()) {
			grow = hot ? 1 : 0;
		}
		float barH = (card() ? 3 : 1) + 1.5f * grow;
		Render2D.roundRect(g, x, y - barH / 2f, w, barH, barH / 2f, 0x48FFFFFF);
		if (frac > 0) {
			Render2D.roundRect(g, x, y - barH / 2f, w * frac, barH, barH / 2f, accent);
		}
		if (grow > 0.01f) {
			UiIcons.draw(g, UiIcons.DISC, x + w * frac, y, 8, 0xFFFFFFFF, grow, 0f);
		}
		if (card()) {
			String right = dur > 0 ? shownTime(dur) : "--:--";
			crisp(g, shownTime(pos), 0, y, 1f, muted);
			crisp(g, right, contentWidth(mc) - textWidth(right, 1f), y, 1f, muted);
		}
	}

	private void drawControls(GuiGraphicsExtractor g, Minecraft mc, MediaState.Playback p, boolean playing, int text, int faint, long now) {
		MediaState.Controls c = p == null ? MediaState.Controls.NONE : p.controls();
		float y = controlsY();
		double lx = hoverLocalX(mc);
		double ly = hoverLocalY(mc);
		boolean animate = Theme.animations();
		for (Button b : BUTTONS) {
			int i = b.ordinal();
			boolean enabled = switch (b) {
				case SHUFFLE -> c.shuffle();
				case PREVIOUS -> c.previous();
				case PLAY_PAUSE -> playing ? c.pause() : c.play();
				case NEXT -> c.next();
				case REPEAT -> c.repeat();
			};
			boolean active = switch (b) {
				case SHUFFLE -> p != null && p.shuffle();
				case REPEAT -> p != null && !"none".equals(p.repeat());
				default -> false;
			};
			float cx = buttonX(mc, b);
			boolean hot = enabled && interactive() && overButton(mc, b, lx, ly);
			float hover = hoverAnim[i].target(hot ? 1 : 0).get();
			float on = activeAnim[i].target(active ? 1 : 0).get();
			// clic: 1 subito dopo la pressione, 0 a fine animazione
			float click = Math.clamp(1 - (now - pressedAt[i]) / (float) PRESS_MS, 0f, 1f);
			if (!animate) {
				hover = hot ? 1 : 0;
				on = active ? 1 : 0;
				click = 0;
			}
			float done = 1 - click;
			// molla: si schiaccia, supera la dimensione normale e si assesta
			float spring = click == 0 ? 0 : (float) (-0.35 * click * Math.cos(done * 3 * Math.PI));
			float scale = 1 + 0.15f * hover + spring;
			if (click > 0) {
				UiIcons.draw(g, UiIcons.RING, cx, y, 20, Colors.withAlpha(accent, Math.round(200 * click * click)), 0.7f + 0.9f * Anim.easeOutCubic(done), 0f);
			}
			if (b == Button.PLAY_PAUSE) {
				int disc = enabled ? Colors.lerp(accent, 0xFFFFFFFF, 0.25f * hover) : Colors.withAlpha(faint, 90);
				UiIcons.draw(g, UiIcons.DISC, cx, y, 18, disc, scale, 0f);
				float m = playAnim.target(playing ? 1 : 0).get();
				if (!animate) {
					m = playing ? 1 : 0;
				}
				int ink = Colors.readableTextOn(disc);
				// play e pausa si scambiano ruotando
				if (m < 1) {
					UiIcons.draw(g, UiIcons.PLAY, cx, y, 11, Colors.fade(ink, 1 - m), scale * (1 - 0.5f * m), m * 1.57f);
				}
				if (m > 0) {
					UiIcons.draw(g, UiIcons.PAUSE, cx, y, 11, Colors.fade(ink, m), scale * (0.5f + 0.5f * m), (m - 1) * 1.57f);
				}
				continue;
			}
			if (hover > 0.01f) {
				UiIcons.draw(g, UiIcons.DISC, cx, y, 18, Colors.withAlpha(0xFFFFFF, Math.round(45 * hover)), 0.6f + 0.4f * hover, 0f);
			}
			int color = enabled ? Colors.lerp(text, accent, on) : Colors.withAlpha(faint, 110);
			float kick = (float) Math.sin(Math.PI * done) * 4 * (click > 0 ? 1 : 0);
			switch (b) {
				case SHUFFLE -> UiIcons.draw(g, UiIcons.SHUFFLE, cx, y, 12, color, scale, (float) Math.sin(done * 4 * Math.PI) * 0.35f * click);
				case PREVIOUS -> UiIcons.draw(g, UiIcons.PREVIOUS, cx - kick, y, 12, color, scale, 0f);
				case NEXT -> UiIcons.draw(g, UiIcons.NEXT, cx + kick, y, 12, color, scale, 0f);
				default -> UiIcons.draw(g, p != null && "track".equals(p.repeat()) ? UiIcons.REPEAT_ONE : UiIcons.REPEAT, cx, y, 12, color, scale,
						click > 0 ? Anim.easeOutCubic(done) * (float) (2 * Math.PI) : 0f);
			}
			if (on > 0.01f) {
				UiIcons.draw(g, UiIcons.DISC, cx, y + 8.5f, 3, accent, on, 0f);
			}
		}
	}

	private static final java.util.Map<Long, String> TIMES = new java.util.HashMap<>();

	/** Tempo scritto; il testo di ogni secondo si crea una volta sola, non a ogni fotogramma. */
	private static String shownTime(long ms) {
		if (TIMES.size() > 4096) {
			TIMES.clear();
		}
		return TIMES.computeIfAbsent(Math.max(0, ms / 1000), s -> time(s * 1000));
	}

	static String time(long ms) {
		long s = Math.max(0, ms / 1000);
		long h = s / 3600;
		return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, (s / 60) % 60, s % 60)
				: String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
	}

	private static String tr(String key) {
		return Component.translatable(key).getString();
	}

	// ---------------------------------------------------------------- input

	private boolean interactive() {
		return hoverX >= 0;
	}

	/** Solo sviluppo: punto (coordinate GUI) al centro del pulsante "successivo", per fotografare l'effetto del mouse. */
	public double[] debugNextButton(Minecraft mc) {
		return new double[] {screenX(mc) + (buttonX(mc, Button.NEXT) + PADDING) * effectiveScale(),
				screenY(mc) + (controlsY() + PADDING) * effectiveScale()};
	}

	private int screenX(Minecraft mc) {
		if (titleMode) {
			return 8;
		}
		return position().resolveX(mc.getWindow().getGuiScaledWidth(), scaledWidth(mc));
	}

	private int screenY(Minecraft mc) {
		if (titleMode) {
			return mc.getWindow().getGuiScaledHeight() - fullHeight(mc) - 18;
		}
		return position().resolveY(mc.getWindow().getGuiScaledHeight(), scaledHeight(mc));
	}

	private double toLocalX(Minecraft mc, double mx) {
		return (mx - screenX(mc)) / effectiveScale() - PADDING;
	}

	private double toLocalY(Minecraft mc, double my) {
		return (my - screenY(mc)) / effectiveScale() - PADDING;
	}

	private double hoverLocalX(Minecraft mc) {
		return toLocalX(mc, hoverX);
	}

	private double hoverLocalY(Minecraft mc) {
		return toLocalY(mc, hoverY);
	}

	private boolean overBar(Minecraft mc, double lx, double ly) {
		float y = progressY();
		return lx >= timeW() - 2 && lx <= contentWidth(mc) - timeW() + 2 && Math.abs(ly - y) <= 5;
	}

	private boolean overButton(Minecraft mc, Button b, double lx, double ly) {
		return Math.abs(lx - buttonX(mc, b)) <= 10 && Math.abs(ly - controlsY()) <= 10;
	}

	/** Il punto (coordinate GUI) è sopra il widget visibile? */
	public boolean contains(Minecraft mc, double mx, double my) {
		if (!isEnabled() || !shouldRender(mc)) {
			return false;
		}
		int x = screenX(mc);
		int y = screenY(mc);
		return mx >= x && mx < x + fullWidth(mc) && my >= y && my < y + fullHeight(mc);
	}

	/** Clic sinistro: restituisce vero se è stato usato dal widget. */
	public boolean mouseClicked(Minecraft mc, double mx, double my, int button) {
		if (button != 0 || !contains(mc, mx, my)) {
			return false;
		}
		MediaState s = service.state();
		MediaState.Track t = s.visibleTrack(System.currentTimeMillis());
		if (t == null) {
			return true;
		}
		double lx = toLocalX(mc, mx);
		double ly = toLocalY(mc, my);
		MediaState.Playback p = s.playback();
		MediaState.Controls c = p == null ? MediaState.Controls.NONE : p.controls();
		if (showProgress.get() && c.seek() && t.durationMs() > 0 && overBar(mc, lx, ly)) {
			dragging = true;
			dragFraction = barFraction(mc, lx);
			return true;
		}
		if (card() && showControls.get()) {
			for (Button b : Button.values()) {
				if (overButton(mc, b, lx, ly)) {
					press(b);
					return true;
				}
			}
			return true;
		}
		// layout compatto: clic = play/pausa
		togglePlay();
		return true;
	}

	/** Apre (creandola se serve) la cartella dei testi locali. */
	public void openLyricsFolder() {
		try {
			java.nio.file.Files.createDirectories(lyrics.localDir());
			com.mojang.blaze3d.Blaze3D.openPath(lyrics.localDir());
		} catch (java.io.IOException | RuntimeException e) {
			BuzClient.LOG.warn("[BuzClient] Impossibile aprire la cartella dei testi: {}", e.getMessage());
		}
	}

	private void press(Button b) {
		switch (b) {
			case SHUFFLE -> {
				pressed(b);
				service.command(null, "shuffle", null);
			}
			case PREVIOUS -> previous();
			case PLAY_PAUSE -> togglePlay();
			case NEXT -> next();
			case REPEAT -> {
				pressed(b);
				service.command(null, "repeat", null);
			}
		}
	}

	public boolean mouseDragged(Minecraft mc, double mx, double my) {
		if (!dragging) {
			return false;
		}
		dragFraction = barFraction(mc, toLocalX(mc, mx));
		return true;
	}

	public boolean mouseReleased(Minecraft mc, double mx, double my) {
		if (!dragging) {
			return false;
		}
		dragging = false;
		MediaState.Track t = service.state().track();
		if (t != null && t.durationMs() > 0) {
			seekTo(t, (long) (dragFraction * t.durationMs()));
		}
		return true;
	}

	public boolean mouseScrolled(Minecraft mc, double mx, double my, double amount) {
		if (amount == 0 || !contains(mc, mx, my)) {
			return false;
		}
		cycleSession(amount > 0 ? -1 : 1);
		return true;
	}
}
