package dev.buzclient.lyrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Prova reale contro LRCLIB su 10 brani noti. Usa la rete, quindi parte solo con
 * {@code ./gradlew :client:test -Pbuz.network=true --tests "*LrclibLiveTest"}.
 */
class LrclibLiveTest {
	@TempDir
	Path dir;

	static Stream<Arguments> songs() {
		// titolo, artista, album ("" = solo ricerca), durata ms, testo atteso in una delle prime righe
		return Stream.of(
				Arguments.of("Never Gonna Give You Up", "Rick Astley", "Whenever You Need Somebody", 213_000, "know the rules"),
				Arguments.of("Bohemian Rhapsody", "Queen", "A Night at the Opera", 355_000, "real life"),
				Arguments.of("Blinding Lights", "The Weeknd", "After Hours", 200_000, "tryna call"),
				Arguments.of("Shape of You", "Ed Sheeran", "", 233_000, "club"),
				Arguments.of("Levitating", "Dua Lipa", "", 203_000, "moonlight"),
				Arguments.of("Zitti e buoni", "Måneskin", "", 194_000, "Loro non sanno"),
				Arguments.of("Yellow", "Coldplay", "Parachutes", 269_000, "stars"),
				Arguments.of("Hotel California", "Eagles", "", 391_000, "desert highway"),
				Arguments.of("Billie Jean", "Michael Jackson", "Thriller", 294_000, "movie scene"),
				Arguments.of("Smells Like Teen Spirit", "Nirvana", "Nevermind", 301_000, "guns"),
				// più artisti: LRCLIB trova solo col primo
				Arguments.of("CUPIDO", "Sfera Ebbasta, Tony Effe", "", 210_000, "faccio lo stupido"),
				Arguments.of("Acqua Santa", "Shiva", "Acqua Santa", 200_000, "tasche"));
	}

	@ParameterizedTest
	@MethodSource("songs")
	void findsSyncedLyrics(String title, String artist, String album, long durationMs, String expected) throws Exception {
		assumeTrue("true".equals(System.getProperty("buz.network")), "test di rete disattivato");
		LyricsService s = new LyricsService(dir, "test", () -> true);
		s.request(new LyricsService.Query(title, artist, album, durationMs));
		long deadline = System.currentTimeMillis() + 15_000;
		while (s.state().status() == LyricsService.Status.LOADING && System.currentTimeMillis() < deadline) {
			Thread.sleep(100);
		}
		LyricsService.State st = s.state();
		s.shutdown();
		assertEquals(LyricsService.Status.READY, st.status(), title);
		Lyrics l = st.lyrics();
		assertEquals(Lyrics.Kind.SYNCED, l.kind(), title);
		assertTrue(l.lines().size() > 15, title + ": poche righe");
		boolean found = l.lines().stream().limit(25).anyMatch(x -> x.text().toLowerCase().contains(expected.toLowerCase()));
		assertTrue(found, title + ": testo atteso non trovato all'inizio");
		// tempi crescenti e dentro la durata del brano
		for (int i = 1; i < l.lines().size(); i++) {
			assertTrue(l.lines().get(i).startMs() >= l.lines().get(i - 1).startMs());
		}
		assertTrue(l.lines().get(l.lines().size() - 1).startMs() < durationMs + 5_000, title + ": tempi oltre la durata");
		System.out.printf("%-28s %-16s %3d righe, prima a %5d ms: %s%n", title, artist, l.lines().size(),
				l.lines().stream().filter(x -> !x.pause()).findFirst().get().startMs(),
				l.lines().stream().filter(x -> !x.pause()).findFirst().get().text());
	}
}
