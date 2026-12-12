package dev.buzclient.module.visual;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ZoomModuleTest {
	@Test
	void reachesTheTargetWithoutOvershooting() {
		double z = 1;
		for (int i = 0; i < 60; i++) {
			double next = ZoomModule.step(z, 4, 1 / 60.0);
			assertTrue(next >= z && next <= 4);
			z = next;
		}
		assertEquals(4, z);
		assertEquals(1, ZoomModule.step(4, 1, Double.POSITIVE_INFINITY));
	}

	@Test
	void magnifiesTheCentreByTheChosenAmount() {
		double before = Math.tan(Math.toRadians(70) / 2);
		double after = Math.tan(Math.toRadians(ZoomModule.zoomed(70, 4)) / 2);
		assertEquals(4, before / after, 1e-3);
	}
}
