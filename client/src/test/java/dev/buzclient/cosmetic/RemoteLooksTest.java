package dev.buzclient.cosmetic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.buzclient.sync.SyncState;
import java.util.List;
import org.junit.jupiter.api.Test;

class RemoteLooksTest {
	@Test
	void remoteEmoteGivesADancingLook() {
		CosmeticText.italian = () -> true;
		CosmeticText.translate = k -> k;
		SyncState.Remote r = new SyncState.Remote(List.of("santa_hat"), "twerk", 1000);
		Look look = RemoteLooks.of(r, null, "a".repeat(32), 2000);
		assertNotNull(look);
		assertNotNull(look.emote);
		assertEquals("twerk", look.emote.id());
		float bend = 0;
		for (int i = 0; i < 7; i++) {
			bend += Math.abs(look.bend(i));
		}
		System.out.println("piega totale " + bend + " peso " + look.weight());
		assertTrue(look.weight() > 0.99f);
	}
}
