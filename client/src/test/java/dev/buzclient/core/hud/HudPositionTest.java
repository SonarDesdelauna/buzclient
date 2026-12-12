package dev.buzclient.core.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HudPositionTest {
	@Test
	void bottomRightStaysBottomRightAcrossResolutions() {
		HudPosition p = new HudPosition(HudAnchor.BOTTOM_RIGHT, 0f, 0f);
		assertEquals(480 - 40, p.resolveX(480, 40));
		assertEquals(270 - 10, p.resolveY(270, 10));
		assertEquals(960 - 40, p.resolveX(960, 40));
		assertEquals(540 - 10, p.resolveY(540, 10));
	}

	@Test
	void centerIsCentered() {
		HudPosition p = new HudPosition(HudAnchor.CENTER, 0f, 0f);
		assertEquals(200, p.resolveX(500, 100));
		assertEquals(140, p.resolveY(300, 20));
	}

	@Test
	void resolvedPositionIsClampedOnScreen() {
		HudPosition p = new HudPosition(HudAnchor.TOP_LEFT, 2f, -1f);
		assertEquals(400 - 50, p.resolveX(400, 50));
		assertEquals(0, p.resolveY(300, 20));
	}

	@Test
	void absoluteRoundTripPicksNearestAnchor() {
		int sw = 427;
		int sh = 240;
		int[][] points = {{5, 5}, {200, 4}, {380, 220}, {10, 120}, {190, 110}};
		for (int[] pt : points) {
			HudPosition p = new HudPosition(HudAnchor.TOP_LEFT, 0f, 0f);
			p.setFromAbsolute(pt[0], pt[1], 40, 12, sw, sh);
			assertEquals(pt[0], p.resolveX(sw, 40), "x per " + pt[0]);
			assertEquals(pt[1], p.resolveY(sh, 12), "y per " + pt[1]);
		}
		HudPosition p = new HudPosition(HudAnchor.TOP_LEFT, 0f, 0f);
		p.setFromAbsolute(380, 220, 40, 12, sw, sh);
		assertEquals(HudAnchor.BOTTOM_RIGHT, p.anchor());
	}

	@Test
	void jsonRoundTripAndCorruptJsonIsIgnored() {
		HudPosition p = new HudPosition(HudAnchor.MIDDLE_RIGHT, -0.01f, 0.2f);
		HudPosition q = new HudPosition(HudAnchor.TOP_LEFT, 0f, 0f);
		q.fromJson(p.toJson());
		assertEquals(HudAnchor.MIDDLE_RIGHT, q.anchor());
		assertEquals(-0.01f, q.offsetX());
		assertEquals(0.2f, q.offsetY());

		var bad = p.toJson();
		bad.addProperty("anchor", "SIDEWAYS");
		q.fromJson(bad);
		assertEquals(HudAnchor.MIDDLE_RIGHT, q.anchor());
	}
}
