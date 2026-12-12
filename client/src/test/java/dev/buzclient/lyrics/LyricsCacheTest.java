package dev.buzclient.lyrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LyricsCacheTest {
	@TempDir
	Path dir;

	@Test
	void keyIgnoresCaseAccentsAndSmallDurationDifferences() {
		assertEquals(LyricsCache.key("Måneskin", "Zitti e buoni", 194_000), LyricsCache.key("maneskin", "ZITTI E BUONI", 194_400));
		assertNotEquals(LyricsCache.key("A", "Song", 200_000), LyricsCache.key("A", "Song", 260_000));
	}

	@Test
	void roundTripSynced() {
		LyricsCache c = new LyricsCache(dir);
		String k = LyricsCache.key("A", "B", 1000);
		c.put(k, new LyricsCache.Entry("SYNCED", "[00:01.00]Ciao", "Ciao", "lrclib", 0));
		Lyrics l = c.get(k, 10).toLyrics();
		assertEquals(Lyrics.Kind.SYNCED, l.kind());
		assertEquals("Ciao", l.lines().get(0).text());
	}

	@Test
	void notFoundExpiresAfterSevenDays() {
		LyricsCache c = new LyricsCache(dir);
		long t0 = LyricsCache.SEARCH_V2_MS + 1000;
		c.put("k", new LyricsCache.Entry("NOT_FOUND", null, null, "lrclib", t0));
		assertNotNull(c.get("k", t0 + LyricsCache.NOT_FOUND_TTL_MS - 1));
		assertNull(c.get("k", t0 + 1 + LyricsCache.NOT_FOUND_TTL_MS + 1));
		assertTrue(Files.notExists(dir.resolve("k.json")));
	}

	@Test
	void weakResultsFromOldSearchAreRetried() {
		LyricsCache c = new LyricsCache(dir);
		long old = LyricsCache.SEARCH_V2_MS - 1000;
		c.put("plain", new LyricsCache.Entry("PLAIN", null, "testo", "lrclib", old));
		c.put("synced", new LyricsCache.Entry("SYNCED", "[00:01.00] ciao", "ciao", "lrclib", old));
		assertNull(c.get("plain", old + 2000));
		assertNotNull(c.get("synced", old + 2000));
	}

	@Test
	void lruTrimRemovesOldest() throws Exception {
		LyricsCache c = new LyricsCache(dir, 2_000);
		String big = "x".repeat(800);
		c.put("old", new LyricsCache.Entry("PLAIN", null, big, "t", 0));
		Files.setLastModifiedTime(dir.resolve("old.json"), FileTime.fromMillis(1_000));
		c.put("mid", new LyricsCache.Entry("PLAIN", null, big, "t", 0));
		Files.setLastModifiedTime(dir.resolve("mid.json"), FileTime.fromMillis(2_000));
		c.put("new", new LyricsCache.Entry("PLAIN", null, big, "t", 0));
		assertTrue(Files.notExists(dir.resolve("old.json")));
		assertTrue(Files.exists(dir.resolve("mid.json")));
		assertTrue(Files.exists(dir.resolve("new.json")));
	}

	@Test
	void offsetsPersist() {
		LyricsCache c = new LyricsCache(dir);
		c.setOffset("k", 300);
		assertEquals(300, new LyricsCache(dir).offset("k"));
		c.setOffset("k", 0);
		assertEquals(0, new LyricsCache(dir).offset("k"));
	}

	@Test
	void corruptFileIsIgnored() throws Exception {
		Files.writeString(dir.resolve("bad.json"), "{non json");
		assertNull(new LyricsCache(dir).get("bad", 0));
	}

	@Test
	void localFileNameIsSafe() {
		assertEquals("AC_DC - Back In Black.lrc", LyricsCache.localFileName("AC/DC", "Back In Black"));
		assertEquals("What_.lrc", LyricsCache.localFileName("", "What?"));
	}

	@Test
	void lrclibJsonToEntry() {
		JsonObject o = new JsonObject();
		o.addProperty("instrumental", false);
		o.addProperty("plainLyrics", "Riga");
		o.addProperty("syncedLyrics", "[00:01.00]Riga");
		assertEquals("SYNCED", LyricsService.toEntry(o, 0).kind());
		o.remove("syncedLyrics");
		assertEquals("PLAIN", LyricsService.toEntry(o, 0).kind());
		o.addProperty("instrumental", true);
		assertEquals("INSTRUMENTAL", LyricsService.toEntry(o, 0).kind());
		assertEquals("NOT_FOUND", LyricsService.toEntry(new JsonObject(), 0).kind());
	}
}
