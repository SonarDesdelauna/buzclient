package dev.buzclient.music;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class MediaModelTest {
	private static final String SESSION = "Spotify.exe";

	@Test
	void fullFlow() {
		MediaModel m = new MediaModel();
		assertNull(m.apply("{\"type\":\"hello\",\"version\":1,\"bridge\":\"0.1.0\"}", 0));
		assertEquals(1, m.version());
		m.apply("{\"type\":\"sessions\",\"current\":\"Spotify.exe\",\"list\":[{\"id\":\"Spotify.exe\",\"app\":\"Spotify\",\"status\":\"playing\"}]}", 0);
		m.apply("{\"type\":\"track\",\"session\":\"Spotify.exe\",\"title\":\"Sunflower (feat. Swae Lee)\",\"artist\":\"Post Malone\",\"album\":\"Hollywood's Bleeding\",\"durationMs\":158000,\"artworkHash\":\"abc\"}", 0);
		byte[] png = {1, 2, 3};
		m.apply("{\"type\":\"artwork\",\"hash\":\"abc\",\"pngBase64\":\"" + Base64.getEncoder().encodeToString(png) + "\",\"dominantColor\":\"#1E90FF\"}", 0);
		m.apply("{\"type\":\"playback\",\"session\":\"Spotify.exe\",\"status\":\"playing\",\"positionMs\":1000,\"updatedAtEpochMs\":5,"
				+ "\"shuffle\":true,\"repeat\":\"list\",\"controls\":{\"play\":false,\"pause\":true,\"next\":true,\"previous\":true,\"seek\":true,\"shuffle\":true,\"repeat\":true}}", 0);

		MediaState s = m.snapshot();
		assertEquals(MediaState.Status.CONNECTED, s.status());
		assertEquals("Spotify", s.appName(s.track()));
		assertEquals("Sunflower", s.track().title());
		assertEquals("Sunflower (feat. Swae Lee)", s.track().rawTitle());
		assertEquals(158000, s.track().durationMs());
		assertArrayEquals(png, s.artwork().png());
		assertEquals(0xFF1E90FF, s.artwork().color());
		assertTrue(s.playback().playing());
		assertTrue(s.playback().shuffle());
		assertEquals("list", s.playback().repeat());
		assertTrue(s.playback().controls().next());
		assertFalse(s.playback().controls().play());
	}

	@Test
	void clearedTrackHasGrace() {
		MediaModel m = new MediaModel();
		m.apply("{\"type\":\"track\",\"session\":\"" + SESSION + "\",\"title\":\"A\",\"artist\":\"B\"}", 0);
		m.apply("{\"type\":\"track\",\"session\":null}", 10_000);
		MediaState s = m.snapshot();
		assertNull(s.track());
		assertNotNull(s.visibleTrack(11_000));
		assertNull(s.visibleTrack(12_500));
	}

	@Test
	void resultIsReturned() {
		MediaModel m = new MediaModel();
		MediaModel.CommandResult r = m.apply("{\"type\":\"result\",\"reqId\":7,\"ok\":false,\"error\":\"unsupported\"}", 0);
		assertEquals(new MediaModel.CommandResult(7, false, "unsupported"), r);
	}

	@Test
	void unknownTypesIgnoredInvalidRejected() {
		MediaModel m = new MediaModel();
		assertNull(m.apply("{\"type\":\"future_thing\",\"x\":1}", 0));
		assertThrows(IllegalArgumentException.class, () -> m.apply("not json", 0));
	}

	@Test
	void artworkCacheIsBounded() {
		MediaModel m = new MediaModel();
		for (int i = 0; i < 20; i++) {
			m.apply("{\"type\":\"artwork\",\"hash\":\"h" + i + "\",\"pngBase64\":\"AA==\",\"dominantColor\":\"#000000\"}", 0);
		}
		m.apply("{\"type\":\"track\",\"session\":\"s\",\"title\":\"T\",\"artworkHash\":\"h0\"}", 0);
		assertNull(m.snapshot().artwork());
		m.apply("{\"type\":\"track\",\"session\":\"s\",\"title\":\"T\",\"artworkHash\":\"h19\"}", 0);
		assertNotNull(m.snapshot().artwork());
	}

	@Test
	void outgoingMessages() {
		assertEquals("{\"type\":\"cmd\",\"reqId\":3,\"session\":\"x\",\"action\":\"seek\",\"value\":5000}",
				MediaModel.command(3, "x", "seek", 5000L));
		assertEquals("{\"type\":\"cmd\",\"reqId\":4,\"action\":\"toggle\"}", MediaModel.command(4, null, "toggle", null));
		assertEquals("{\"type\":\"select\",\"session\":null}", MediaModel.select(null));
		assertEquals(0xFF808080, MediaModel.parseColor("bad"));
	}
}
