package dev.buzclient.module.music;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.buzclient.lyrics.Lyrics;
import java.util.List;
import org.junit.jupiter.api.Test;

class KaraokeProgressTest {
	private static Lyrics.LyricLine line(long start, long end, String text) {
		return new Lyrics.LyricLine(start, end, text, List.of());
	}

	@Test
	void interpolatesOverLine() {
		Lyrics.LyricLine l = line(10_000, 12_000, "una riga abbastanza lunga da cantare");
		assertEquals(0f, LyricsKaraokeModule.progress(null, l, 9_000));
		assertEquals(0.5f, LyricsKaraokeModule.progress(null, l, 11_000), 0.04f);
		assertEquals(1f, LyricsKaraokeModule.progress(null, l, 20_000));
	}

	@Test
	void longPauseAfterShortLineDoesNotSlowFill() {
		// riga corta seguita da 20 s di musica: si riempie in circa 2 s, non in 20
		Lyrics.LyricLine l = line(0, 20_000, "Yeah");
		assertEquals(1f, LyricsKaraokeModule.progress(null, l, 2_000));
	}

	@Test
	void followsRealLineLength() {
		// la stessa riga cantata lenta (4 s) si riempie più piano che cantata veloce (2 s)
		Lyrics.LyricLine fast = line(0, 2_000, "I will always love you");
		Lyrics.LyricLine slow = line(0, 4_000, "I will always love you");
		assertTrue(LyricsKaraokeModule.progress(null, slow, 1_000) < LyricsKaraokeModule.progress(null, fast, 1_000) * 0.6f);
		assertEquals(1f, LyricsKaraokeModule.progress(null, slow, 3_800), 0.01f);
	}

	@Test
	void countsSyllables() {
		assertEquals(4, LyricsKaraokeModule.syllables("abbastanza"));
		assertEquals(1, LyricsKaraokeModule.syllables("love"));
		assertEquals(1, LyricsKaraokeModule.syllables("yeah"));
	}

	@Test
	void pauseLinesNeverFill() {
		assertEquals(0f, LyricsKaraokeModule.progress(null, line(0, 5_000, ""), 2_500));
	}
}
