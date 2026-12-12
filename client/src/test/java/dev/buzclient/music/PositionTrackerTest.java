package dev.buzclient.music;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PositionTrackerTest {
	@Test
	void extrapolatesWhilePlaying() {
		PositionTracker t = new PositionTracker();
		t.update("a", 10_000, 1_000, true, 200_000, 1_000);
		assertEquals(10_000, t.position(1_000));
		assertEquals(15_000, t.position(6_000));
	}

	@Test
	void freezesWhenPaused() {
		PositionTracker t = new PositionTracker();
		t.update("a", 42_000, 1_000, false, 200_000, 1_000);
		assertEquals(42_000, t.position(60_000));
	}

	@Test
	void largeJumpIsSeek() {
		PositionTracker t = new PositionTracker();
		t.update("a", 10_000, 0, true, 200_000, 0);
		t.update("a", 90_000, 5_000, true, 200_000, 5_000);
		assertEquals(90_000, t.position(5_000));
	}

	@Test
	void smallCorrectionIsSmoothed() {
		PositionTracker t = new PositionTracker();
		t.update("a", 10_000, 0, true, 200_000, 0);
		// a 5 s stimiamo 15000, il player dice 14600: correzione morbida
		t.update("a", 14_600, 5_000, true, 200_000, 5_000);
		assertEquals(15_000, t.position(5_000));
		long mid = t.position(5_150);
		assertTrue(mid > 14_750 && mid < 15_150, "mid=" + mid);
		assertEquals(14_600 + 400, t.position(5_400));
	}

	@Test
	void newTrackNoSmoothing() {
		PositionTracker t = new PositionTracker();
		t.update("a", 100_000, 0, true, 200_000, 0);
		t.update("b", 500, 1_000, true, 180_000, 1_000);
		assertEquals(500, t.position(1_000));
	}

	@Test
	void clampedToDuration() {
		PositionTracker t = new PositionTracker();
		t.update("a", 179_000, 0, true, 180_000, 0);
		assertEquals(180_000, t.position(10_000));
	}

	@Test
	void futureTimestampDoesNotGoBackwards() {
		PositionTracker t = new PositionTracker();
		t.update("a", 5_000, 2_000, true, 0, 1_000);
		assertEquals(5_000, t.position(1_000));
		assertEquals(6_000, t.position(2_000));
	}

	@Test
	void resetGivesZero() {
		PositionTracker t = new PositionTracker();
		t.update("a", 5_000, 0, true, 0, 0);
		t.reset();
		assertEquals(0, t.position(10_000));
	}

	@Test
	void staleTimestampDoesNotPushAhead() {
		PositionTracker t = new PositionTracker();
		t.update("a", 10_000, 0, true, 200_000, 0);
		// il player dice 20 s ma con l'ora di 10 s fa: senza la correzione sarebbe 30 s
		t.update("a", 20_000, 0, true, 200_000, 10_000);
		assertEquals(20_000, t.position(10_000), 400);
	}

	@Test
	void lyricsKeepGoingPastStaleDuration() {
		PositionTracker t = new PositionTracker();
		// durata vecchia (brano di prima, 60 s) ma il brano nuovo continua
		t.update("b", 55_000, 0, true, 60_000, 0);
		assertEquals(60_000, t.position(20_000));
		assertEquals(75_000, t.unclamped(20_000));
	}
}
