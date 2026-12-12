package dev.buzclient.sync;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cosa sappiamo degli altri giocatori BuzClient, aggiornato dai messaggi del server Sync (vedi docs/SYNC.md).
 * Non usa Minecraft, così si prova con i test.
 */
public final class SyncState {
	/** Quanto dura un'emote vista dagli altri, come quelle locali. */
	public static final long EMOTE_MS = 5000;

	/** Aspetto di un altro giocatore: id dei cosmetici e, se balla, l'emote e da quando (in millisecondi di sistema). */
	public record Remote(List<String> cosmetics, String emote, long emoteStart) {
		public boolean dancing(long now) {
			return emote != null && now - emoteStart < EMOTE_MS;
		}
	}

	private final Map<String, Remote> remotes = new ConcurrentHashMap<>();

	public Remote get(String uuid) {
		return remotes.get(uuid);
	}

	public void clear() {
		remotes.clear();
	}

	public int size() {
		return remotes.size();
	}

	/** Applica un messaggio del server. */
	public void apply(JsonObject m, long now) {
		String type = string(m, "t");
		String uuid = string(m, "uuid");
		if (uuid == null) {
			return;
		}
		if ("state".equals(type)) {
			List<String> cosmetics = strings(m.get("cosmetics"));
			String emote = string(m, "emote");
			long since = m.has("since") && m.get("since").isJsonPrimitive() ? m.get("since").getAsLong() : 0;
			// anche senza cosmetici resta: si sa che usa BuzClient (logo nella lista giocatori)
			remotes.put(uuid, new Remote(cosmetics, emote, now - since));
		} else if ("gone".equals(type)) {
			remotes.remove(uuid);
		} else if ("emote".equals(type)) {
			String id = string(m, "id");
			if (id != null) {
				Remote old = remotes.get(uuid);
				remotes.put(uuid, new Remote(old == null ? List.of() : old.cosmetics(), id, now));
			}
		}
	}

	/** Giocatori che ora si vedono e prima no ({@code add}), e il contrario ({@code remove}). */
	public record Delta(List<String> add, List<String> remove) {
		public boolean isEmpty() {
			return add.isEmpty() && remove.isEmpty();
		}
	}

	public static Delta diff(Set<String> before, Set<String> now) {
		List<String> add = new ArrayList<>();
		for (String u : now) {
			if (!before.contains(u)) {
				add.add(u);
			}
		}
		List<String> remove = new ArrayList<>();
		for (String u : before) {
			if (!now.contains(u)) {
				remove.add(u);
			}
		}
		Collections.sort(add);
		Collections.sort(remove);
		return new Delta(add, remove);
	}

	/** Toglie quelli che non si vedono più: il server non manda più niente su di loro. */
	public void keepOnly(Set<String> visible) {
		remotes.keySet().retainAll(new HashSet<>(visible));
	}

	private static String string(JsonObject m, String key) {
		JsonElement e = m.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
	}

	private static List<String> strings(JsonElement e) {
		List<String> out = new ArrayList<>();
		if (e instanceof JsonArray a) {
			for (JsonElement x : a) {
				if (x.isJsonPrimitive()) {
					out.add(x.getAsString());
				}
			}
		}
		return List.copyOf(out);
	}
}
