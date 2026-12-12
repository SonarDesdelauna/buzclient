package dev.buzclient.lyrics;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Sceglie il risultato migliore di una ricerca LRCLIB: similarità Jaro-Winkler su titolo e artista normalizzati
 * più vicinanza della durata. Sotto {@link #THRESHOLD} il risultato viene scartato (meglio nessun testo che
 * il testo sbagliato).
 */
public final class LyricsMatcher {
	public static final double THRESHOLD = 0.85;
	private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
	private static final Pattern NON_ALNUM = Pattern.compile("[^\\p{L}\\p{N}]+");
	private static final Pattern BRACKETS = Pattern.compile("\\s*[(\\[][^)\\]]*[)\\]]");

	/** Un risultato della ricerca: durata in secondi (0 = sconosciuta). */
	public record Candidate(String title, String artist, double durationSec, Object payload) {
	}

	private LyricsMatcher() {
	}

	/** Minuscolo, senza accenti, parentesi e punteggiatura: "Tití Me Preguntó (Remix)" → "titi me pregunto". */
	public static String normalize(String s) {
		if (s == null) {
			return "";
		}
		String n = BRACKETS.matcher(s).replaceAll(" ");
		n = Normalizer.normalize(n, Normalizer.Form.NFD);
		n = ACCENTS.matcher(n).replaceAll("");
		n = NON_ALNUM.matcher(n.toLowerCase(Locale.ROOT)).replaceAll(" ");
		return n.strip();
	}

	/** Similarità Jaro-Winkler (0..1). */
	public static double jaroWinkler(String a, String b) {
		if (a.equals(b)) {
			return 1.0;
		}
		int la = a.length();
		int lb = b.length();
		if (la == 0 || lb == 0) {
			return 0.0;
		}
		int window = Math.max(0, Math.max(la, lb) / 2 - 1);
		boolean[] ma = new boolean[la];
		boolean[] mb = new boolean[lb];
		int matches = 0;
		for (int i = 0; i < la; i++) {
			int from = Math.max(0, i - window);
			int to = Math.min(lb - 1, i + window);
			for (int j = from; j <= to; j++) {
				if (!mb[j] && a.charAt(i) == b.charAt(j)) {
					ma[i] = true;
					mb[j] = true;
					matches++;
					break;
				}
			}
		}
		if (matches == 0) {
			return 0.0;
		}
		int t = 0;
		int k = 0;
		for (int i = 0; i < la; i++) {
			if (ma[i]) {
				while (!mb[k]) {
					k++;
				}
				if (a.charAt(i) != b.charAt(k)) {
					t++;
				}
				k++;
			}
		}
		double m = matches;
		double jaro = (m / la + m / lb + (m - t / 2.0) / m) / 3.0;
		int prefix = 0;
		for (int i = 0; i < Math.min(4, Math.min(la, lb)); i++) {
			if (a.charAt(i) != b.charAt(i)) {
				break;
			}
			prefix++;
		}
		return jaro + prefix * 0.1 * (1 - jaro);
	}

	/**
	 * Similarità fra artisti: confronta anche il primo artista di una lista ("A, B & C" contro "A"), perché le app
	 * e LRCLIB non elencano sempre gli stessi ospiti.
	 */
	static double artistSimilarity(String wanted, String found) {
		String w = normalize(wanted);
		String f = normalize(found);
		if (w.isEmpty()) {
			return 1.0; // artista sconosciuto: decide il titolo
		}
		double best = jaroWinkler(w, f);
		String wFirst = normalize(firstArtist(wanted));
		String fFirst = normalize(firstArtist(found));
		best = Math.max(best, jaroWinkler(wFirst, fFirst));
		if (!wFirst.isEmpty() && (f.contains(wFirst) || w.contains(fFirst) && !fFirst.isEmpty())) {
			best = Math.max(best, 0.95);
		}
		return best;
	}

	static String firstArtist(String s) {
		if (s == null) {
			return "";
		}
		return s.split("\\s*(?:,|&|;|/| x | X | feat\\.? | ft\\.? | and | e )\\s*", 2)[0];
	}

	/**
	 * Punteggio 0..1: 55% titolo, 35% artista, 10% durata (piena entro 2 s, zero oltre 15 s). Una durata molto
	 * diversa (più di 15 s) dimezza il punteggio: quasi sempre è un'altra versione del brano.
	 */
	public static double score(String title, String artist, double durationSec, Candidate c) {
		double t = jaroWinkler(normalize(title), normalize(c.title()));
		double a = artistSimilarity(artist, c.artist());
		double d;
		boolean farOff = false;
		if (durationSec <= 0 || c.durationSec() <= 0) {
			d = 0.5;
		} else {
			double diff = Math.abs(durationSec - c.durationSec());
			d = diff <= 2 ? 1.0 : Math.max(0, 1 - (diff - 2) / 13);
			farOff = diff > 15;
		}
		double s = 0.55 * t + 0.35 * a + 0.10 * d;
		return farOff ? s * 0.5 : s;
	}

	/** Il candidato migliore sopra soglia, o {@code null}. */
	public static Candidate best(String title, String artist, double durationSec, List<Candidate> candidates) {
		Candidate best = null;
		double bestScore = THRESHOLD;
		for (Candidate c : candidates) {
			double s = score(title, artist, durationSec, c);
			if (s >= bestScore) {
				bestScore = s;
				best = c;
			}
		}
		return best;
	}
}
