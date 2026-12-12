package dev.buzclient.lyrics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser LRC:
 * <ul>
 *   <li>{@code [mm:ss]}, {@code [mm:ss.xx]}, {@code [mm:ss.xxx]}, anche {@code [mm:ss:xx]};</li>
 *   <li>più tempi sulla stessa riga ({@code [00:12.00][01:30.50]Ritornello});</li>
 *   <li>{@code [offset:±ms]} (positivo = il testo arriva prima, come da specifica LRC);</li>
 *   <li>tag {@code [ar:]}, {@code [ti:]}, {@code [al:]}, {@code [by:]}… ignorati;</li>
 *   <li>righe vuote con tempo = pause;</li>
 *   <li>parola per parola {@code <mm:ss.xx>} (formato "enhanced");</li>
 *   <li>righe malformate scartate senza errori.</li>
 * </ul>
 */
public final class LrcParser {
	private static final Pattern TIME_TAG = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]");
	private static final Pattern OFFSET = Pattern.compile("\\[offset:\\s*([+-]?\\d+)\\s*]", Pattern.CASE_INSENSITIVE);
	private static final Pattern WORD_TAG = Pattern.compile("<(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?>");
	/** Durata data all'ultima riga, che non ha una successiva. */
	static final long LAST_LINE_MS = 5_000;

	private LrcParser() {
	}

	/** Restituisce {@link Lyrics.Kind#SYNCED}, o {@link Lyrics#NOT_FOUND} se non c'è nessuna riga con tempo. */
	public static Lyrics parse(String lrc, String source) {
		if (lrc == null || lrc.isBlank()) {
			return Lyrics.NOT_FOUND;
		}
		long offset = 0;
		record Raw(long start, String text, List<Lyrics.Word> words) {
		}
		List<Raw> raw = new ArrayList<>();
		for (String line : lrc.split("\\r?\\n")) {
			line = line.strip();
			if (line.isEmpty()) {
				continue;
			}
			Matcher off = OFFSET.matcher(line);
			if (off.matches()) {
				try {
					offset = Long.parseLong(off.group(1));
				} catch (NumberFormatException ignored) {
					// offset illeggibile: ignorato
				}
				continue;
			}
			List<Long> times = new ArrayList<>();
			Matcher m = TIME_TAG.matcher(line);
			int end = 0;
			while (m.find() && m.start() == end) {
				times.add(toMs(m.group(1), m.group(2), m.group(3)));
				end = m.end();
			}
			if (times.isEmpty()) {
				continue; // tag di metadati ([ar:], [ti:]…) o testo senza tempo
			}
			String rest = line.substring(end);
			List<Lyrics.Word> words = new ArrayList<>();
			String text = parseWords(rest, words);
			for (long t : times) {
				raw.add(new Raw(t, text, words));
			}
		}
		if (raw.isEmpty()) {
			return Lyrics.NOT_FOUND;
		}
		raw.sort(Comparator.comparingLong(Raw::start));
		List<Lyrics.LyricLine> lines = new ArrayList<>(raw.size());
		for (int i = 0; i < raw.size(); i++) {
			Raw r = raw.get(i);
			long start = Math.max(0, r.start() - offset);
			long end = i + 1 < raw.size() ? Math.max(start, raw.get(i + 1).start() - offset) : start + LAST_LINE_MS;
			List<Lyrics.Word> words = r.words();
			if (offset != 0 && !words.isEmpty()) {
				List<Lyrics.Word> shifted = new ArrayList<>(words.size());
				for (Lyrics.Word w : words) {
					shifted.add(new Lyrics.Word(Math.max(0, w.startMs() - offset), w.text()));
				}
				words = shifted;
			}
			lines.add(new Lyrics.LyricLine(start, end, r.text(), List.copyOf(words)));
		}
		return new Lyrics(Lyrics.Kind.SYNCED, List.copyOf(lines), source);
	}

	/** Testo non sincronizzato: una riga per riga di testo, senza tempi. */
	public static Lyrics plain(String text, String source) {
		if (text == null || text.isBlank()) {
			return Lyrics.NOT_FOUND;
		}
		List<Lyrics.LyricLine> lines = new ArrayList<>();
		for (String line : text.split("\\r?\\n")) {
			lines.add(new Lyrics.LyricLine(0, 0, line.strip(), List.of()));
		}
		return new Lyrics(Lyrics.Kind.PLAIN, List.copyOf(lines), source);
	}

	/** Estrae le parole con tempo e restituisce il testo della riga senza i tag. */
	private static String parseWords(String rest, List<Lyrics.Word> words) {
		Matcher w = WORD_TAG.matcher(rest);
		if (!w.find()) {
			return rest.strip();
		}
		StringBuilder text = new StringBuilder(rest.substring(0, w.start()));
		long time = toMs(w.group(1), w.group(2), w.group(3));
		int from = w.end();
		while (true) {
			boolean more = w.find();
			String chunk = rest.substring(from, more ? w.start() : rest.length());
			if (!chunk.isBlank()) {
				words.add(new Lyrics.Word(time, chunk));
			}
			text.append(chunk);
			if (!more) {
				break;
			}
			time = toMs(w.group(1), w.group(2), w.group(3));
			from = w.end();
		}
		return text.toString().strip();
	}

	static long toMs(String min, String sec, String frac) {
		long ms = Long.parseLong(min) * 60_000 + Long.parseLong(sec) * 1000;
		if (frac != null) {
			// ".5" = 500 ms, ".05" = 50 ms, ".005" = 5 ms
			int f = Integer.parseInt(frac);
			ms += switch (frac.length()) {
				case 1 -> f * 100L;
				case 2 -> f * 10L;
				default -> f;
			};
		}
		return ms;
	}
}
