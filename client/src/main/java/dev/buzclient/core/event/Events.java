package dev.buzclient.core.event;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Eventi di base del client. Sono record immutabili: gli handler non devono conservarli oltre la chiamata. */
public final class Events {
	private Events() {
	}

	/** Inizio del tick del client (20 volte al secondo). */
	public record TickPre() implements Event {
		public static final TickPre INSTANCE = new TickPre();
	}

	/** Fine del tick del client. */
	public record TickPost() implements Event {
		public static final TickPost INSTANCE = new TickPost();
	}

	/** Rendering dell'HUD 2D, dopo gli elementi vanilla. */
	public record HudRender(GuiGraphicsExtractor graphics, DeltaTracker delta) implements Event {
	}

	/** Il giocatore è entrato in un mondo/server. {@code serverAddress} è {@code null} in singleplayer. */
	public record WorldJoin(String serverAddress) implements Event {
	}

	/** Il giocatore ha lasciato il mondo/server. */
	public record WorldLeave() implements Event {
	}

	/** Il client si sta chiudendo. */
	public record Shutdown() implements Event {
		public static final Shutdown INSTANCE = new Shutdown();
	}
}
