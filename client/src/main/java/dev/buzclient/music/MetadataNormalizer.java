package dev.buzclient.music;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ripulisce i metadati "sporchi", soprattutto quelli dei browser:
 * "Artista - Titolo (Official Video) [4K]" → titolo "Titolo", artista "Artista".
 * <ul>
 *   <li>toglie (Official Video), (Lyrics), [HD], (Visualizer), "| Testo"… e i "feat./ft.";</li>
 *   <li>toglie "- Topic" e "VEVO" dal nome del canale;</li>
 *   <li>separa "Artista - Titolo" quando l'artista manca o è il canale;</li>
 *   <li>Apple Music: "Artista — Album" nel campo artista viene diviso sul trattino lungo.</li>
 * </ul>
 * Senza dipendenze da Minecraft: coperto da test unitari.
 */
public final class MetadataNormalizer {
	public record Result(String title, String artist, String album) {
	}

	private static final String KEYWORDS =
			"official|video|audio|lyrics?|lyric video|visuali[sz]er|hd|hq|4k|8k|1080p|720p|mv|m/v|music video"
					+ "|clip|clip officiel|videoclip|video oficial|audio oficial|letra|testo|sub(?:titulado|s)?|explicit"
					+ "|remaster(?:ed)?(?: \\d{4})?|\\d{4} remaster(?:ed)?|live|en vivo|dal vivo";
	/** Parentesi il cui contenuto contiene una parola chiave da rimuovere. */
	private static final Pattern NOISE_BRACKETS = Pattern.compile(
			"\\s*[\\(\\[【][^\\)\\]】]*\\b(?:" + KEYWORDS + ")\\b[^\\)\\]】]*[\\)\\]】]", Pattern.CASE_INSENSITIVE);
	private static final Pattern FEAT_BRACKETS = Pattern.compile(
			"\\s*[\\(\\[](?:feat\\.?|ft\\.?|featuring|with)\\s[^\\)\\]]*[\\)\\]]", Pattern.CASE_INSENSITIVE);
	private static final Pattern FEAT_TRAILING = Pattern.compile(
			"\\s+(?:feat\\.?|ft\\.?|featuring)\\s.*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern REMASTER_SUFFIX = Pattern.compile(
			"\\s+-\\s+(?:\\d{4}\\s+)?remaster(?:ed)?(?:\\s+\\d{4})?(?:\\s+version)?\\s*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern PIPE_TAIL = Pattern.compile("\\s+[|｜].*$");
	private static final Pattern EMPTY_BRACKETS = Pattern.compile("\\s*[\\(\\[]\\s*[\\)\\]]");
	private static final Pattern CHANNEL_SUFFIX = Pattern.compile("\\s*(?:-\\s*Topic|VEVO|Official)\\s*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern DASH_SPLIT = Pattern.compile("\\s+[-–—~]\\s+");
	private static final Pattern ALBUM_KIND = Pattern.compile("\\s+-\\s+(?:Single|EP)\\s*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern SPACES = Pattern.compile("\\s+");
	private static final Pattern QUOTES = Pattern.compile("^[\"“”'']+|[\"“”'']+$");

	private MetadataNormalizer() {
	}

	private static boolean isBrowser(String source) {
		if (source == null) {
			return false;
		}
		String s = source.toLowerCase(Locale.ROOT);
		return s.contains("chrome") || s.contains("msedge") || s.contains("firefox") || s.contains("brave")
				|| s.contains("opera") || s.contains("vivaldi") || s.contains("edge");
	}

	public static Result normalize(String title, String artist, String album, String source) {
		String t = clean(title);
		String a = clean(artist);
		String al = clean(album);

		// Apple Music: "Artista — Album - Single"
		if (al.isEmpty() && a.contains(" — ")) {
			int i = a.indexOf(" — ");
			al = a.substring(i + 3).trim();
			a = a.substring(0, i).trim();
		}
		al = ALBUM_KIND.matcher(al).replaceAll("").trim();

		boolean channel = CHANNEL_SUFFIX.matcher(a).find();
		a = CHANNEL_SUFFIX.matcher(a).replaceAll("").trim();

		t = stripNoise(t);
		// "Artista - Titolo" nel titolo: se l'artista manca, è il canale, o la sorgente è un browser
		Matcher m = DASH_SPLIT.matcher(t);
		if (m.find()) {
			String left = t.substring(0, m.start()).trim();
			String right = t.substring(m.end()).trim();
			boolean leftIsArtist = !a.isEmpty() && (left.equalsIgnoreCase(a)
					|| left.toLowerCase(Locale.ROOT).contains(a.toLowerCase(Locale.ROOT))
					|| a.toLowerCase(Locale.ROOT).contains(left.toLowerCase(Locale.ROOT)));
			if (!left.isEmpty() && !right.isEmpty() && (a.isEmpty() || channel || leftIsArtist || isBrowser(source))) {
				a = left;
				t = stripNoise(right);
			}
		}
		a = FEAT_TRAILING.matcher(a).replaceAll("").trim();
		t = QUOTES.matcher(t).replaceAll("").trim();
		if (t.isEmpty()) {
			t = clean(title);
		}
		return new Result(t, a, al);
	}

	private static String stripNoise(String s) {
		String prev;
		do {
			prev = s;
			s = PIPE_TAIL.matcher(s).replaceAll("");
			s = NOISE_BRACKETS.matcher(s).replaceAll("");
			s = FEAT_BRACKETS.matcher(s).replaceAll("");
			s = FEAT_TRAILING.matcher(s).replaceAll("");
			s = REMASTER_SUFFIX.matcher(s).replaceAll("");
			s = EMPTY_BRACKETS.matcher(s).replaceAll("");
			s = s.trim();
		} while (!s.equals(prev));
		return s;
	}

	private static String clean(String s) {
		return s == null ? "" : SPACES.matcher(s).replaceAll(" ").trim();
	}
}
