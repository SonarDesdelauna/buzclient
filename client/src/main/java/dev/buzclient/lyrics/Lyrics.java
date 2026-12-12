package dev.buzclient.lyrics;

import java.util.List;

/**
 * Testo di un brano. {@code synced} = righe con tempi (LRC); altrimenti {@code lines} ha tempi a 0 e il testo
 * viene mostrato senza sincronizzazione.
 */
public record Lyrics(Kind kind, List<LyricLine> lines, String source) {
	public enum Kind {
		SYNCED,
		PLAIN,
		INSTRUMENTAL,
		NOT_FOUND
	}

	public static final Lyrics NOT_FOUND = new Lyrics(Kind.NOT_FOUND, List.of(), "none");
	public static final Lyrics INSTRUMENTAL = new Lyrics(Kind.INSTRUMENTAL, List.of(), "lrclib");

	/** Parola con tempo (formato LRC "enhanced" {@code <mm:ss.xx>}). */
	public record Word(long startMs, String text) {
	}

	/**
	 * Riga di testo; {@code endMs} è l'inizio della riga successiva (o +5 s per l'ultima). Il testo vuoto indica
	 * una pausa strumentale. {@code words} è vuota se il file non ha tempi per parola.
	 */
	public record LyricLine(long startMs, long endMs, String text, List<Word> words) {
		public boolean pause() {
			return text.isBlank();
		}
	}

	public boolean synced() {
		return kind == Kind.SYNCED;
	}

	/**
	 * Indice della riga attiva alla posizione data (ricerca binaria), {@code -1} prima della prima riga o se il
	 * testo non è sincronizzato.
	 */
	public int indexAt(long positionMs) {
		if (!synced() || lines.isEmpty()) {
			return -1;
		}
		int lo = 0;
		int hi = lines.size() - 1;
		int found = -1;
		while (lo <= hi) {
			int mid = (lo + hi) >>> 1;
			if (lines.get(mid).startMs() <= positionMs) {
				found = mid;
				lo = mid + 1;
			} else {
				hi = mid - 1;
			}
		}
		return found;
	}
}
