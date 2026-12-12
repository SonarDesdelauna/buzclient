package dev.buzclient.core.stats;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StatsTest {
	@Test
	void cpsUsesOneSecondWindowPerButton() {
		ClickTracker t = new ClickTracker();
		t.click(ClickTracker.LEFT, 0);
		t.click(ClickTracker.LEFT, 500);
		t.click(ClickTracker.RIGHT, 600);
		t.click(2, 600); // tasto centrale ignorato
		assertEquals(2, t.cps(ClickTracker.LEFT, 900));
		assertEquals(1, t.cps(ClickTracker.RIGHT, 900));
		assertEquals(1, t.cps(ClickTracker.LEFT, 1000));
		assertEquals(0, t.cps(ClickTracker.LEFT, 1500));
	}

	@Test
	void frameStatsMinAvgAndOnePercentLow() {
		FrameStats s = new FrameStats(10_000_000_000L, 1000);
		for (int i = 0; i < 99; i++) {
			s.add(10_000_000L); // 100 fps
		}
		s.add(50_000_000L); // un fotogramma a 20 fps
		FrameStats.Result r = s.compute();
		assertEquals(20, r.min());
		assertEquals(20, r.low1());
		assertEquals(96, r.avg()); // 100 fotogrammi in 1,04 s
	}

	@Test
	void frameStatsDropsOldFrames() {
		FrameStats s = new FrameStats(1_000_000_000L, 1000);
		s.add(500_000_000L);
		for (int i = 0; i < 100; i++) {
			s.add(10_000_000L);
		}
		assertEquals(100, s.size());
		assertEquals(100, s.compute().min());
	}

	@Test
	void comboCountsOnlyConfirmedHits() {
		CombatTracker c = new CombatTracker(2000);
		c.onAttack(7, 2.5, 0);
		c.onTargetHurt(7, 100);
		c.onAttack(7, 3.1, 500);
		c.onTargetHurt(8, 550); // un'altra entità: non conta
		c.onTargetHurt(7, 600);
		assertEquals(2, c.combo(700));
		assertEquals(3.1, c.reach(700, 3000));
		c.onAttack(7, 2.0, 1000);
		c.onTargetHurt(7, 1000 + CombatTracker.CONFIRM_MS + 1); // troppo tardi
		assertEquals(2, c.combo(1500));
		assertEquals(0, c.combo(2601)); // scaduta
		assertEquals(-1, c.reach(4000, 3000));
	}

	@Test
	void selfHurtResetsCombo() {
		CombatTracker c = new CombatTracker(2000);
		c.onAttack(1, 3, 0);
		c.onTargetHurt(1, 50);
		c.onSelfHurt();
		assertEquals(0, c.combo(100));
		c.onAttack(1, 3, 200);
		c.onTargetHurt(1, 250);
		assertEquals(1, c.combo(300));
	}
}
