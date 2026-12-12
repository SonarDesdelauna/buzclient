package dev.buzclient.lyrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class LrcParserTest {
	@Test
	void basicLinesAndMetadata() {
		Lyrics l = LrcParser.parse("""
				[ar:Artista]
				[ti:Titolo]
				[al:Album]
				[length: 03:30]
				[00:01.00]Prima riga
				[00:05.50]Seconda riga
				[00:09.123]Terza riga
				""", "test");
		assertEquals(Lyrics.Kind.SYNCED, l.kind());
		assertEquals(3, l.lines().size());
		assertEquals(1000, l.lines().get(0).startMs());
		assertEquals(5500, l.lines().get(0).endMs());
		assertEquals(5500, l.lines().get(1).startMs());
		assertEquals(9123, l.lines().get(2).startMs());
		assertEquals(9123 + LrcParser.LAST_LINE_MS, l.lines().get(2).endMs());
		assertEquals("Seconda riga", l.lines().get(1).text());
	}

	@Test
	void fractionPrecision() {
		assertEquals(61_500, LrcParser.toMs("01", "01", "5"));
		assertEquals(61_050, LrcParser.toMs("01", "01", "05"));
		assertEquals(61_005, LrcParser.toMs("01", "01", "005"));
		assertEquals(61_000, LrcParser.toMs("01", "01", null));
		Lyrics l = LrcParser.parse("[00:10]Senza decimali\n[00:12:50]Due punti", "t");
		assertEquals(10_000, l.lines().get(0).startMs());
		assertEquals(12_500, l.lines().get(1).startMs());
	}

	@Test
	void multipleTimestampsAreSorted() {
		Lyrics l = LrcParser.parse("""
				[00:30.00][01:30.00]Ritornello
				[00:10.00]Strofa
				[01:00.00]Strofa due
				""", "t");
		assertEquals(List.of("Strofa", "Ritornello", "Strofa due", "Ritornello"),
				l.lines().stream().map(Lyrics.LyricLine::text).toList());
		assertEquals(90_000, l.lines().get(3).startMs());
	}

	@Test
	void offsetShiftsEverything() {
		// offset positivo = il testo compare prima
		Lyrics l = LrcParser.parse("[offset:+500]\n[00:02.00]A\n[00:04.00]B", "t");
		assertEquals(1500, l.lines().get(0).startMs());
		assertEquals(3500, l.lines().get(0).endMs());
		Lyrics neg = LrcParser.parse("[offset:-250]\n[00:00.10]A", "t");
		assertEquals(350, neg.lines().get(0).startMs());
		Lyrics clamp = LrcParser.parse("[offset:1000]\n[00:00.20]A", "t");
		assertEquals(0, clamp.lines().get(0).startMs());
	}

	@Test
	void emptyLinesArePauses() {
		Lyrics l = LrcParser.parse("[00:01.00]Canto\n[00:04.00]\n[00:20.00]Ancora", "t");
		assertEquals(3, l.lines().size());
		assertTrue(l.lines().get(1).pause());
		assertEquals(20_000, l.lines().get(1).endMs());
	}

	@Test
	void wordLevel() {
		Lyrics l = LrcParser.parse("[00:10.00]<00:10.00>Never <00:10.50>gonna <00:11.00>give <00:11.40>you <00:11.70>up", "t");
		Lyrics.LyricLine line = l.lines().get(0);
		assertEquals("Never gonna give you up", line.text());
		assertEquals(5, line.words().size());
		assertEquals(10_500, line.words().get(1).startMs());
		assertEquals("gonna ", line.words().get(1).text());
		assertEquals("up", line.words().get(4).text());
	}

	@Test
	void wordLevelWithOffset() {
		Lyrics l = LrcParser.parse("[offset:200]\n[00:10.00]<00:10.00>Ciao <00:10.80>mondo", "t");
		assertEquals(9_800, l.lines().get(0).startMs());
		assertEquals(10_600, l.lines().get(0).words().get(1).startMs());
	}

	@Test
	void malformedLinesAreSkipped() {
		Lyrics l = LrcParser.parse("""
				questa riga non ha tempo
				[aa:bb]sbagliata
				[00:01.00]Buona
				testo [00:02.00] in mezzo
				[00:03.00]Altra buona
				[offset:xyz]
				""", "t");
		assertEquals(List.of("Buona", "Altra buona"), l.lines().stream().map(Lyrics.LyricLine::text).toList());
	}

	@Test
	void windowsLineEndingsAndBlank() {
		assertEquals(2, LrcParser.parse("[00:01.00]A\r\n[00:02.00]B\r\n", "t").lines().size());
		assertSame(Lyrics.NOT_FOUND, LrcParser.parse("", "t"));
		assertSame(Lyrics.NOT_FOUND, LrcParser.parse("[ar:solo metadati]", "t"));
		assertSame(Lyrics.NOT_FOUND, LrcParser.parse(null, "t"));
	}

	@Test
	void binarySearchFindsActiveLine() {
		Lyrics l = LrcParser.parse("[00:01.00]A\n[00:05.00]B\n[00:09.00]C\n[00:15.00]D", "t");
		assertEquals(-1, l.indexAt(500));
		assertEquals(0, l.indexAt(1000));
		assertEquals(0, l.indexAt(4999));
		assertEquals(1, l.indexAt(5000));
		assertEquals(2, l.indexAt(14_999));
		assertEquals(3, l.indexAt(600_000));
	}

	@Test
	void plainLyrics() {
		Lyrics l = LrcParser.plain("Riga uno\nRiga due\n", "lrclib");
		assertEquals(Lyrics.Kind.PLAIN, l.kind());
		assertEquals(2, l.lines().size());
		assertEquals(-1, l.indexAt(10_000));
	}
}
