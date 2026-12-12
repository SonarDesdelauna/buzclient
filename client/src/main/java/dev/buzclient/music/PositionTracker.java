package dev.buzclient.music;

/**
 * Stima la posizione di riproduzione fra un aggiornamento e l'altro.
 * <p>
 * Molti player (Spotify, i browser) aggiornano la posizione di rado. Fra due aggiornamenti la posizione
 * cresce con l'orologio; quando arriva un valore nuovo:
 * <ul>
 *   <li>differenza oltre 1,5 s → è un salto (seek): si passa subito al nuovo valore;</li>
 *   <li>altrimenti → correzione morbida in 300 ms, così testo e barra non "saltano".</li>
 * </ul>
 * Tutti i tempi sono millisecondi Unix (stesso orologio del bridge, che gira sulla stessa macchina).
 */
public final class PositionTracker {
	static final long SEEK_THRESHOLD_MS = 1500;
	static final long SMOOTH_MS = 300;

	private String key;
	private long basePosition;
	private long baseTime;
	private boolean playing;
	private long duration;
	private long offset;
	private long offsetStart;

	/**
	 * Nuovo dato dal bridge.
	 *
	 * @param trackKey identifica il brano: se cambia, nessuna correzione morbida
	 */
	public void update(String trackKey, long positionMs, long updatedAtMs, boolean isPlaying, long durationMs, long nowMs) {
		long before = position(nowMs);
		boolean sameTrack = trackKey != null && trackKey.equals(key);
		boolean wasPlaying = playing;
		key = trackKey;
		basePosition = positionMs;
		baseTime = Math.min(updatedAtMs, nowMs);
		playing = isPlaying;
		duration = durationMs;
		offset = 0;
		long after = position(nowMs);
		long diff = before - after;
		// alcuni player (Apple Music, i browser) aggiornano la posizione ma lasciano vecchia l'ora dell'aggiornamento:
		// sommare il tempo da quell'ora manda il testo avanti. Se la posizione presa "adesso" torna e l'altra no, si usa quella.
		if (sameTrack && wasPlaying && isPlaying && Math.abs(diff) > SEEK_THRESHOLD_MS && baseTime < nowMs) {
			long saved = baseTime;
			baseTime = nowMs;
			long fresh = position(nowMs);
			if (Math.abs(before - fresh) <= SEEK_THRESHOLD_MS) {
				after = fresh;
				diff = before - after;
			} else {
				baseTime = saved;
			}
		}
		if (sameTrack && wasPlaying && isPlaying && Math.abs(diff) <= SEEK_THRESHOLD_MS) {
			offset = diff;
			offsetStart = nowMs;
		}
	}

	/** Posizione stimata, limitata a [0, durata] quando la durata è nota (per la barra). */
	public long position(long nowMs) {
		long p = unclamped(nowMs);
		return duration > 0 && p > duration ? duration : p;
	}

	/**
	 * Posizione stimata senza il limite della durata, per il testo: alcuni player (Spotify) cambiando brano mandano
	 * ancora la durata di quello prima; se era più corto, la posizione si fermerebbe lì e il testo con lei.
	 */
	public long unclamped(long nowMs) {
		if (key == null) {
			return 0;
		}
		long p = basePosition + (playing ? Math.max(0, nowMs - baseTime) : 0);
		if (offset != 0) {
			long t = nowMs - offsetStart;
			if (t < SMOOTH_MS) {
				p += offset * (SMOOTH_MS - t) / SMOOTH_MS;
			} else {
				offset = 0;
			}
		}
		return Math.max(0, p);
	}

	/** La durata del brano è cambiata (arrivata dopo il brano). */
	public void duration(long durationMs) {
		duration = durationMs;
	}

	public void reset() {
		key = null;
		offset = 0;
	}
}
