package dev.buzclient.module.hud;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Funzioni di calcolo dei moduli HUD che non richiedono Minecraft avviato. */
class HudMathTest {
	@Test
	void compassHeadingFromMinecraftYaw() {
		assertEquals(180f, CompassModule.heading(0f)); // yaw 0 = sud
		assertEquals(270f, CompassModule.heading(90f)); // ovest
		assertEquals(0f, CompassModule.heading(180f)); // nord
		assertEquals(90f, CompassModule.heading(-90f)); // est
	}

	@Test
	void compassDeltaWrapsAround() {
		assertEquals(20f, CompassModule.delta(10f, 350f));
		assertEquals(-20f, CompassModule.delta(350f, 10f));
		assertEquals(-180f, CompassModule.delta(180f, 0f));
	}

	@Test
	void cardinalDirection() {
		assertEquals("S", CoordinatesModule.direction(0f));
		assertEquals("W", CoordinatesModule.direction(90f));
		assertEquals("N", CoordinatesModule.direction(-180f));
		assertEquals("E", CoordinatesModule.direction(-90f));
		assertEquals("SE", CoordinatesModule.direction(-45f));
	}

	@Test
	void gameTimeStartsAtSixAm() {
		assertArrayEquals(new int[] {6, 0}, ClockModule.gameTime(0));
		assertArrayEquals(new int[] {12, 0}, ClockModule.gameTime(6000));
		assertArrayEquals(new int[] {0, 0}, ClockModule.gameTime(18000));
		assertArrayEquals(new int[] {6, 30}, ClockModule.gameTime(24500));
		assertArrayEquals(new int[] {5, 0}, ClockModule.gameTime(-1000));
	}

	@Test
	void clockFormats() {
		assertEquals("07:05", ClockModule.format(7, 5, true));
		assertEquals("12:00 AM", ClockModule.format(0, 0, false));
		assertEquals("1:30 PM", ClockModule.format(13, 30, false));
		assertEquals("12:15 PM", ClockModule.format(12, 15, false));
	}

	@Test
	void effectDuration() {
		assertEquals("1:35", EffectsModule.duration(20 * 95, false));
		assertEquals("0:00", EffectsModule.duration(5, false));
		assertEquals("1:00:01", EffectsModule.duration(20 * 3601, false));
		assertEquals("∞", EffectsModule.duration(0, true));
	}

	@Test
	void thresholdColors() {
		assertEquals(0xFF55FF55, PingModule.colorFor(40));
		assertEquals(0xFFFFDD55, PingModule.colorFor(100));
		assertEquals(0xFFFF5555, PingModule.colorFor(300));
		assertEquals(0xFF55FF55, ArmorModule.colorFor(0.9f));
		assertEquals(0xFFFFDD55, ArmorModule.colorFor(0.4f));
		assertEquals(0xFFFF5555, ArmorModule.colorFor(0.1f));
	}

	@Test
	void memoryFormat() {
		long mb = 1024L * 1024L;
		assertEquals("Mem: 25%", MemoryModule.format(1024 * mb, 4096 * mb, "percent"));
		assertEquals("Mem: 1024/4096 MB", MemoryModule.format(1024 * mb, 4096 * mb, "values"));
		assertEquals("Mem: 25% 1024/4096 MB", MemoryModule.format(1024 * mb, 4096 * mb, "both"));
	}

	@Test
	void saturationFillsIconsFromTheRight() {
		assertEquals(1f, SaturationModule.iconFill(5f, 0));
		assertEquals(1f, SaturationModule.iconFill(5f, 1));
		assertEquals(0.5f, SaturationModule.iconFill(5f, 2));
		assertEquals(0f, SaturationModule.iconFill(5f, 3));
		assertEquals(0f, SaturationModule.iconFill(0f, 0));
	}
}
