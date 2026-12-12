package dev.buzclient.core.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class SnappingTest {
	@Test
	void snapsLeftEdgeCenterAndRightEdge() {
		List<Integer> guides = List.of(0, 200, 400);
		assertEquals(new Snapping.Result(0, 0), Snapping.snap(3, 40, guides, 4));
		assertEquals(new Snapping.Result(180, 200), Snapping.snap(182, 40, guides, 4));
		assertEquals(new Snapping.Result(360, 400), Snapping.snap(357, 40, guides, 4));
	}

	@Test
	void farFromGuidesStaysPut() {
		assertEquals(new Snapping.Result(100, -1), Snapping.snap(100, 40, List.of(0, 200, 400), 4));
	}

	@Test
	void picksClosestGuide() {
		Snapping.Result r = Snapping.snap(97, 10, List.of(100, 96), 4);
		assertEquals(96, r.guide());
	}
}
