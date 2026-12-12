package dev.buzclient.music;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Applica i messaggi del bridge (protocollo NDJSON, vedi docs/PROTOCOL.md) e produce {@link MediaState}.
 * Non è thread-safe: lo usa solo il thread che legge lo stdout del bridge.
 */
public final class MediaModel {
	/** Esito di un comando inviato al bridge. */
	public record CommandResult(long reqId, boolean ok, String error) {
	}

	private static final int ARTWORK_CACHE = 8;

	private final Map<String, MediaState.Artwork> artworks = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, MediaState.Artwork> eldest) {
			return size() > ARTWORK_CACHE;
		}
	};
	private List<MediaState.SessionInfo> sessions = List.of();
	private String current;
	private MediaState.Track track;
	private MediaState.Track previousTrack;
	private long clearedAt;
	private MediaState.Playback playback;
	private int version = -1;

	/** Versione del protocollo annunciata dal bridge, o -1 prima di {@code hello}. */
	public int version() {
		return version;
	}

	/**
	 * Applica una riga. Restituisce l'esito se la riga era un {@code result}, altrimenti {@code null}.
	 *
	 * @throws IllegalArgumentException se la riga non è JSON valido
	 */
	public CommandResult apply(String line, long nowMs) {
		JsonObject o;
		try {
			o = JsonParser.parseString(line).getAsJsonObject();
		} catch (RuntimeException e) {
			throw new IllegalArgumentException("riga non valida dal bridge", e);
		}
		switch (str(o, "type", "")) {
			case "hello" -> version = o.has("version") ? o.get("version").getAsInt() : 0;
			case "sessions" -> {
				current = str(o, "current", null);
				List<MediaState.SessionInfo> list = new ArrayList<>();
				if (o.get("list") instanceof JsonArray arr) {
					for (JsonElement e : arr) {
						JsonObject s = e.getAsJsonObject();
						list.add(new MediaState.SessionInfo(str(s, "id", ""), str(s, "app", ""), str(s, "status", "closed")));
					}
				}
				sessions = List.copyOf(list);
			}
			case "track" -> {
				String session = str(o, "session", null);
				if (session == null) {
					if (track != null) {
						previousTrack = track;
						clearedAt = nowMs;
					}
					track = null;
					playback = null;
				} else {
					String title = str(o, "title", "");
					String artist = str(o, "artist", "");
					String album = str(o, "album", "");
					MetadataNormalizer.Result n = MetadataNormalizer.normalize(title, artist, album, session);
					track = new MediaState.Track(session, title, artist, album, n.title(), n.artist(), n.album(),
							o.has("durationMs") ? o.get("durationMs").getAsLong() : 0, str(o, "artworkHash", null));
					previousTrack = null;
					if (playback != null && !session.equals(playback.session())) {
						playback = null;
					}
				}
			}
			case "artwork" -> {
				String hash = str(o, "hash", null);
				String b64 = str(o, "pngBase64", null);
				if (hash != null && b64 != null) {
					artworks.put(hash, new MediaState.Artwork(hash, Base64.getDecoder().decode(b64),
							parseColor(str(o, "dominantColor", "#808080"))));
				}
			}
			case "playback" -> {
				JsonObject c = o.has("controls") ? o.getAsJsonObject("controls") : new JsonObject();
				playback = new MediaState.Playback(str(o, "session", ""), str(o, "status", "closed"),
						o.has("positionMs") ? o.get("positionMs").getAsLong() : 0,
						o.has("updatedAtEpochMs") ? o.get("updatedAtEpochMs").getAsLong() : nowMs,
						bool(o, "shuffle"), str(o, "repeat", "none"),
						new MediaState.Controls(bool(c, "play"), bool(c, "pause"), bool(c, "next"), bool(c, "previous"),
								bool(c, "seek"), bool(c, "shuffle"), bool(c, "repeat")));
			}
			case "result" -> {
				return new CommandResult(o.has("reqId") ? o.get("reqId").getAsLong() : 0, bool(o, "ok"), str(o, "error", null));
			}
			default -> {
				// "error" e tipi futuri: ignorati qui, registrati da chi legge
			}
		}
		return null;
	}

	public MediaState snapshot() {
		MediaState.Track shown = track != null ? track : previousTrack;
		MediaState.Artwork art = shown == null || shown.artworkHash() == null ? null : artworks.get(shown.artworkHash());
		return new MediaState(MediaState.Status.CONNECTED, sessions, current, track, previousTrack, clearedAt, playback, art);
	}

	/** {@code "#RRGGBB"} → ARGB opaco; grigio se non valido. */
	static int parseColor(String hex) {
		try {
			String h = hex.startsWith("#") ? hex.substring(1) : hex;
			if (h.length() == 6) {
				return 0xFF000000 | Integer.parseInt(h, 16);
			}
		} catch (NumberFormatException ignored) {
			// valore non valido dal bridge
		}
		return 0xFF808080;
	}

	private static String str(JsonObject o, String key, String fallback) {
		JsonElement e = o.get(key);
		return e == null || e.isJsonNull() ? fallback : e.getAsString();
	}

	private static boolean bool(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() && e.getAsBoolean();
	}

	/** Comando per il bridge: {@code {"type":"cmd","reqId":…,"action":…}}. */
	public static String command(long reqId, String session, String action, Long value) {
		JsonObject o = new JsonObject();
		o.addProperty("type", "cmd");
		o.addProperty("reqId", reqId);
		if (session != null) {
			o.addProperty("session", session);
		}
		o.addProperty("action", action);
		if (value != null) {
			o.addProperty("value", value);
		}
		return o.toString();
	}

	/** Sceglie la sessione da seguire; {@code null} = quella corrente di Windows. */
	public static String select(String session) {
		JsonObject o = new JsonObject();
		o.addProperty("type", "select");
		if (session == null) {
			o.add("session", com.google.gson.JsonNull.INSTANCE);
		} else {
			o.addProperty("session", session);
		}
		return o.toString();
	}

	public static final String PING = "{\"type\":\"ping\"}";
}
