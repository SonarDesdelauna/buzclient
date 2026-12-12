package dev.buzclient.music;

import java.util.List;

/**
 * Istantanea immutabile di ciò che sta suonando, pubblicata dal thread che legge il bridge e letta
 * dal thread di rendering. Tutti i campi possono essere {@code null} quando non ci sono dati.
 */
public record MediaState(
		Status status,
		List<SessionInfo> sessions,
		String currentSession,
		Track track,
		/** Brano precedente, ancora mostrato per un attimo quando la sessione sparisce (vedi {@link #trackClearedAtMs}). */
		Track previousTrack,
		long trackClearedAtMs,
		Playback playback,
		Artwork artwork) {

	/** Stato del collegamento con il bridge. */
	public enum Status {
		/** Sistema operativo non supportato o bridge mancante: la funzione è disattivata. */
		UNAVAILABLE,
		/** Bridge in avvio o in riavvio. */
		CONNECTING,
		CONNECTED
	}

	public static final MediaState CONNECTING = new MediaState(Status.CONNECTING, List.of(), null, null, null, 0, null, null);
	public static final MediaState UNAVAILABLE = new MediaState(Status.UNAVAILABLE, List.of(), null, null, null, 0, null, null);

	public record SessionInfo(String id, String app, String status) {
	}

	/** Metadati del brano: {@code raw*} come arrivano dall'app, gli altri ripuliti da {@link MetadataNormalizer}. */
	public record Track(String session, String rawTitle, String rawArtist, String rawAlbum,
			String title, String artist, String album, long durationMs, String artworkHash) {
	}

	public record Controls(boolean play, boolean pause, boolean next, boolean previous,
			boolean seek, boolean shuffle, boolean repeat) {
		public static final Controls NONE = new Controls(false, false, false, false, false, false, false);
	}

	public record Playback(String session, String status, long positionMs, long updatedAtEpochMs,
			boolean shuffle, String repeat, Controls controls) {
		public boolean playing() {
			return "playing".equals(status);
		}
	}

	/** Copertina PNG 256×256 e colore dominante ARGB. */
	public record Artwork(String hash, byte[] png, int color) {
	}

	/** Grazia di 2 s: se la sessione scompare per un istante (succede con i browser) il widget non sfarfalla. */
	public static final long TRACK_GRACE_MS = 2000;

	/** Il brano da mostrare adesso, tenendo conto della grazia dopo la scomparsa. */
	public Track visibleTrack(long nowMs) {
		if (track != null) {
			return track;
		}
		if (previousTrack != null && nowMs - trackClearedAtMs < TRACK_GRACE_MS) {
			return previousTrack;
		}
		return null;
	}

	/** Nome leggibile dell'app che riproduce il brano, se noto. */
	public String appName(Track t) {
		if (t == null) {
			return null;
		}
		for (SessionInfo s : sessions) {
			if (s.id().equals(t.session())) {
				return s.app();
			}
		}
		return null;
	}
}
