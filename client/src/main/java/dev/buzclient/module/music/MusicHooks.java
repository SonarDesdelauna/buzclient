package dev.buzclient.module.music;

import dev.buzclient.render.MouseButtons;
import com.mojang.blaze3d.platform.InputConstants;
import dev.buzclient.gui.BuzTitleScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;

/**
 * Collega il widget musica a schermate e tastiera:
 * <ul>
 *   <li>menu di pausa e schermata del titolo: il widget viene disegnato sopra ed è cliccabile;</li>
 *   <li>chat: il widget (già sull'HUD) diventa cliccabile;</li>
 *   <li>Alt sinistro tenuto premuto in gioco: apre {@link MusicInteractScreen};</li>
 *   <li>scorciatoie con Ctrl (P, frecce, Maiusc+frecce, M, K), gestite prima di Minecraft così non attivano
 *       anche il tasto vanilla (Ctrl+P non apre "Interazioni sociali").</li>
 * </ul>
 */
public final class MusicHooks {
	private static final long SEEK_STEP_MS = 10_000;

	private static final long OFFSET_STEP_MS = 100;

	private final NowPlayingModule widget;
	private final LyricsKaraokeModule karaoke;

	public MusicHooks(NowPlayingModule widget, LyricsKaraokeModule karaoke) {
		this.widget = widget;
		this.karaoke = karaoke;
	}

	/**
	 * Tasti [ e ] (posizione fisica: è e + sulla tastiera italiana): sposta il testo di 100 ms. Solo con il widget
	 * "in primo piano", cioè nel menu di pausa o tenendo premuto Alt, non mentre si scrive in chat.
	 */
	public boolean onOffsetKey(KeyEvent event) {
		if (event.key() == InputConstants.KEY_RBRACKET) {
			widget.nudgeLyrics(OFFSET_STEP_MS);
			return true;
		}
		if (event.key() == InputConstants.KEY_LBRACKET) {
			widget.nudgeLyrics(-OFFSET_STEP_MS);
			return true;
		}
		return false;
	}

	public void register() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			boolean pause = screen instanceof PauseScreen;
			boolean title = screen instanceof BuzTitleScreen || screen instanceof TitleScreen;
			boolean chat = screen instanceof ChatScreen;
			if (!pause && !title && !chat) {
				return;
			}
			widget.setTitleMode(title);
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
				if (!usable(mc, s)) {
					widget.clearHover();
					return;
				}
				if (chat) {
					widget.setHover(mx, my);
				} else {
					widget.renderOverlay(g, mc, mx, my);
				}
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, e) ->
					!(usable(mc, s) && widget.mouseClicked(mc, e.x(), e.y(), MouseButtons.fromInput(e.button()))));
			ScreenMouseEvents.allowMouseDrag(screen).register((s, e, dx, dy) ->
					!(usable(mc, s) && widget.mouseDragged(mc, e.x(), e.y())));
			ScreenMouseEvents.allowMouseRelease(screen).register((s, e) ->
					!(usable(mc, s) && widget.mouseReleased(mc, e.x(), e.y())));
			ScreenMouseEvents.allowMouseScroll(screen).register((s, x, y, sx, sy) ->
					!(usable(mc, s) && widget.mouseScrolled(mc, x, y, sy)));
			if (pause) {
				ScreenKeyboardEvents.allowKeyPress(screen).register((s, e) -> !(usable(mc, s) && onOffsetKey(e)));
			}
			ScreenEvents.remove(screen).register(s -> {
				widget.clearHover();
				widget.setTitleMode(false);
			});
		});
	}

	/** Il widget è mostrato (e quindi cliccabile) su questa schermata? */
	private boolean usable(Minecraft mc, Screen s) {
		if (!widget.isEnabled() || !widget.shouldRender(mc)) {
			return false;
		}
		if (s instanceof PauseScreen) {
			return widget.showOnPause();
		}
		if (s instanceof ChatScreen) {
			return !mc.gui.hud.isHidden();
		}
		return widget.showOnTitle();
	}

	/** Tasto che libera il cursore sul widget: Alt sinistro, o Alt destro se il sinistro serve al freelook. */
	static int interactKey() {
		return dev.buzclient.module.visual.FreelookModule.usesKey(InputConstants.KEY_LALT) ? InputConstants.KEY_RALT : InputConstants.KEY_LALT;
	}

	/** Chiamato a fine tick del client. */
	public void tick(Minecraft mc) {
		widget.tick(mc);
		widget.updateLyricsRequest(karaoke.isEnabled());
		if (mc.gui.screen() == null && mc.player != null && widget.altInteract() && widget.isEnabled()
				&& widget.shouldRender(mc) && InputConstants.isKeyDown(interactKey())
				&& !InputConstants.isKeyDown(InputConstants.KEY_TAB)) {
			mc.gui.setScreen(new MusicInteractScreen(widget));
		}
	}

	/**
	 * Tasto premuto (o ripetuto) senza schermate aperte. Restituisce vero se è una scorciatoia musica,
	 * così Minecraft non la riceve.
	 */
	public boolean onKey(KeyEvent event, int action) {
		if (!widget.hotkeys() || !event.hasControlDown() || event.hasAltDown()) {
			return false;
		}
		boolean press = action == 1;
		switch (event.key()) {
			case InputConstants.KEY_P -> {
				if (press) {
					widget.togglePlay();
				}
			}
			case InputConstants.KEY_RIGHT -> {
				if (event.hasShiftDown()) {
					widget.seekBy(SEEK_STEP_MS);
				} else if (press) {
					widget.next();
				}
			}
			case InputConstants.KEY_LEFT -> {
				if (event.hasShiftDown()) {
					widget.seekBy(-SEEK_STEP_MS);
				} else if (press) {
					widget.previous();
				}
			}
			case InputConstants.KEY_M -> {
				if (press) {
					widget.toggle();
				}
			}
			case InputConstants.KEY_K -> {
				if (press) {
					widget.cycleLayout();
				}
			}
			default -> {
				return false;
			}
		}
		return true;
	}
}
