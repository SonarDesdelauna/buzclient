package dev.buzclient.lyrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class LyricsMatcherTest {
	private static LyricsMatcher.Candidate c(String title, String artist, double dur) {
		return new LyricsMatcher.Candidate(title, artist, dur, title + "|" + artist);
	}

	@Test
	void jaroWinklerKnownValues() {
		assertEquals(1.0, LyricsMatcher.jaroWinkler("abc", "abc"));
		assertEquals(0.0, LyricsMatcher.jaroWinkler("", "abc"));
		assertEquals(0.961, LyricsMatcher.jaroWinkler("martha", "marhta"), 0.001);
		assertEquals(0.840, LyricsMatcher.jaroWinkler("dwayne", "duane"), 0.001);
		assertEquals(0.813, LyricsMatcher.jaroWinkler("dixon", "dicksonx"), 0.001);
	}

	@Test
	void normalization() {
		assertEquals("titi me pregunto", LyricsMatcher.normalize("Tití Me Preguntó (Remix)"));
		assertEquals("don t stop me now", LyricsMatcher.normalize("Don't Stop Me Now [Remastered]"));
		assertEquals("", LyricsMatcher.normalize(null));
	}

	@Test
	void picksExactOverOtherVersions() {
		List<LyricsMatcher.Candidate> list = List.of(
				c("Bohemian Rhapsody (Live Aid)", "Queen", 380),
				c("Bohemian Rhapsody", "Queen", 354),
				c("Bohemian Rhapsody", "Panic! At The Disco", 361));
		assertEquals("Bohemian Rhapsody|Queen", LyricsMatcher.best("Bohemian Rhapsody", "Queen", 355, list).payload());
	}

	@Test
	void featuredArtistsStillMatch() {
		List<LyricsMatcher.Candidate> list = List.of(c("Stay", "The Kid LAROI & Justin Bieber", 141));
		assertEquals("Stay|The Kid LAROI & Justin Bieber", LyricsMatcher.best("Stay", "The Kid LAROI", 141, list).payload());
	}

	@Test
	void rejectsWrongSong() {
		List<LyricsMatcher.Candidate> list = List.of(c("Yellow Submarine", "The Beatles", 158), c("Hello", "Lionel Richie", 250));
		assertNull(LyricsMatcher.best("Yellow", "Coldplay", 269, list));
	}

	@Test
	void durationMattersWhenTitlesTie() {
		List<LyricsMatcher.Candidate> list = List.of(c("Intro", "The xx", 128), c("Intro", "The xx", 300));
		assertEquals(128.0, LyricsMatcher.best("Intro", "The xx", 127, list).durationSec());
	}

	@Test
	void veryDifferentDurationIsPenalized() {
		double near = LyricsMatcher.score("Song", "Band", 200, c("Song", "Band", 201));
		double far = LyricsMatcher.score("Song", "Band", 200, c("Song", "Band", 260));
		assertTrue(near > LyricsMatcher.THRESHOLD);
		assertTrue(far < LyricsMatcher.THRESHOLD);
	}

	@Test
	void unknownArtistUsesTitle() {
		assertTrue(LyricsMatcher.score("Never Gonna Give You Up", "", 213, c("Never Gonna Give You Up", "Rick Astley", 213)) > 0.9);
	}

	@Test
	void accentsAndPunctuationIgnored() {
		assertTrue(LyricsMatcher.score("Tití Me Preguntó", "Bad Bunny", 243, c("Titi Me Pregunto", "Bad Bunny", 243)) > 0.97);
	}
}
