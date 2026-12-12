package dev.buzclient.module.visual;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FreelookModuleTest {
	@Test
	void blocksOnlyListedServers() {
		assertTrue(FreelookModule.isBlocked("hypixel.net"));
		assertTrue(FreelookModule.isBlocked("MC.Hypixel.net:25565"));
		assertTrue(FreelookModule.isBlocked("mc.hypixel.net."));
		assertFalse(FreelookModule.isBlocked("nothypixel.net"));
		assertFalse(FreelookModule.isBlocked("play.example.net"));
	}
}
