package dev.buzclient.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ColorsTest {
	@Test
	void hsvRoundTripForPrimaryColors() {
		int[] colors = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFB020, 0xFF27B26E, 0xFFFFFFFF, 0xFF000000};
		for (int c : colors) {
			float[] hsv = Colors.toHsv(c);
			assertEquals(c, Colors.hsv(hsv[0], hsv[1], hsv[2]), Integer.toHexString(c));
		}
	}

	@Test
	void alphaHelpers() {
		assertEquals(0x80FFB020, Colors.withAlpha(0xFFFFB020, 0x80));
		assertEquals(0x40FFFFFF, Colors.fade(0x80FFFFFF, 0.5f));
		assertEquals(0xFF808080, Colors.lerp(0xFF000000, 0xFFFFFFFF, 0.5f));
	}

	@Test
	void readableTextPicksContrast() {
		assertEquals(0xFF14161E, Colors.readableTextOn(0xFFFFB020));
		assertEquals(0xFFFFFFFF, Colors.readableTextOn(0xFF14161E));
		assertTrue(Colors.luminance(0xFFFFFFFF) > 0.99);
	}

	@Test
	void cornerInsetIsMonotonic() {
		int rad = 12;
		int prev = Integer.MAX_VALUE;
		for (int i = 0; i < rad; i++) {
			int inset = Render2D.cornerInset(rad, i);
			assertTrue(inset <= prev, "riga " + i);
			assertTrue(inset >= 0 && inset <= rad);
			prev = inset;
		}
		assertEquals(0, Render2D.cornerInset(rad, rad - 1));
	}

	@Test
	void contrastExtremes() {
		assertEquals(21.0, Colors.contrast(0xFFFFFFFF, 0xFF000000), 0.01);
		assertEquals(1.0, Colors.contrast(0xFF336699, 0xFF336699), 0.001);
	}

	@Test
	void ensureContrastLightensDarkAccentOnDarkPanel() {
		int panel = 0xFF14161E;
		int dark = 0xFF1A2A40;
		int fixed = Colors.ensureContrast(dark, panel, 4.5);
		assertTrue(Colors.contrast(fixed, panel) >= 4.5);
		assertEquals(0xFF000000, fixed & 0xFF000000);
		// un colore già leggibile resta uguale
		assertEquals(0xFFFFB020, Colors.ensureContrast(0xFFFFB020, panel, 4.5));
		// sfondo chiaro: scurisce
		int onLight = Colors.ensureContrast(0xFFFFEE88, 0xFFF0F0F0, 4.5);
		assertTrue(Colors.contrast(onLight, 0xFFF0F0F0) >= 4.5);
	}
}
