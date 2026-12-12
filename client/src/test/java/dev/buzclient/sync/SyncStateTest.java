package dev.buzclient.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SyncStateTest {
	private static final String A = "a".repeat(32);

	private static void apply(SyncState s, String json, long now) {
		s.apply(JsonParser.parseString(json).getAsJsonObject(), now);
	}

	@Test
	void stateStoresCosmeticsAndGoneForgets() {
		SyncState s = new SyncState();
		apply(s, "{\"t\":\"state\",\"uuid\":\"" + A + "\",\"cosmetics\":[\"beanie\"]}", 1000);
		assertEquals(List.of("beanie"), s.get(A).cosmetics());
		assertFalse(s.get(A).dancing(1000));
		// senza cosmetici resta: usa ancora BuzClient
		apply(s, "{\"t\":\"state\",\"uuid\":\"" + A + "\",\"cosmetics\":[]}", 2000);
		assertEquals(List.of(), s.get(A).cosmetics());
		apply(s, "{\"t\":\"gone\",\"uuid\":\"" + A + "\"}", 3000);
		assertNull(s.get(A));
	}

	@Test
	void emoteKeepsCosmeticsAndEndsAfterFiveSeconds() {
		SyncState s = new SyncState();
		apply(s, "{\"t\":\"state\",\"uuid\":\"" + A + "\",\"cosmetics\":[\"beanie\"]}", 1000);
		apply(s, "{\"t\":\"emote\",\"uuid\":\"" + A + "\",\"id\":\"wave\"}", 2000);
		assertEquals(List.of("beanie"), s.get(A).cosmetics());
		assertTrue(s.get(A).dancing(6999));
		assertFalse(s.get(A).dancing(7000));
	}

	@Test
	void stateDuringEmoteStartsInThePast() {
		SyncState s = new SyncState();
		apply(s, "{\"t\":\"state\",\"uuid\":\"" + A + "\",\"cosmetics\":[],\"emote\":\"wave\",\"since\":1200}", 10_000);
		assertEquals(8800, s.get(A).emoteStart());
	}

	@Test
	void strangeMessagesAreIgnored() {
		SyncState s = new SyncState();
		apply(s, "{\"t\":\"state\"}", 0);
		apply(s, "{\"t\":\"boh\",\"uuid\":\"" + A + "\"}", 0);
		assertEquals(0, s.size());
		// cosmetici strani si scartano, ma il giocatore resta noto come utente BuzClient
		apply(s, "{\"t\":\"state\",\"uuid\":\"" + A + "\",\"cosmetics\":[{\"x\":1}]}", 0);
		assertEquals(List.of(), s.get(A).cosmetics());
	}

	@Test
	void watchDeltaAndForgettingPlayersOutOfSight() {
		SyncState.Delta d = SyncState.diff(Set.of("a", "b"), Set.of("b", "c"));
		assertEquals(List.of("c"), d.add());
		assertEquals(List.of("a"), d.remove());
		assertTrue(SyncState.diff(Set.of("a"), Set.of("a")).isEmpty());
		SyncState s = new SyncState();
		apply(s, "{\"t\":\"state\",\"uuid\":\"" + A + "\",\"cosmetics\":[\"beanie\"]}", 0);
		s.keepOnly(Set.of());
		assertNull(s.get(A));
	}
}
