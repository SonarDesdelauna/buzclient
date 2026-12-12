package dev.buzclient.sync;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Amici di BuzClient come li manda il server Sync (docs/SYNC.md, "Amici"): elenco con stato, inviti e messaggi
 * privati di questa sessione. Non usa Minecraft, così si prova con i test. Tutti i metodi sono sincronizzati: lo
 * aggiorna il thread di Sync e lo legge quello del gioco.
 */
public final class Friends {
	public static final int MAX_MESSAGES = 100;
	public static final int MAX_DM = 256;

	public enum Status { FRIEND, INCOMING, OUTGOING }

	/** {@code where}: "menu", "single", "server", "launcher" o null (offline). {@code server} solo se lo condivide. */
	public record Friend(String uuid, String name, Status status, boolean online, String mc, String where, String server) {
		public boolean canJoin() {
			return status == Status.FRIEND && online && "server".equals(where) && server != null;
		}
	}

	public record Message(boolean mine, String text, long at, boolean delivered) {
	}

	public record Invite(String uuid, String name, String server, String mc, long at) {
	}

	/** Cosa mostrare come avviso: tipo ("request", "invite", "dm", "online", o una "notice" del server) e chi. */
	public record Event(String kind, String uuid, String name, String text) {
	}

	private final Map<String, Friend> friends = new LinkedHashMap<>();
	private final Map<String, List<Message>> chats = new LinkedHashMap<>();
	private final Map<String, Invite> invites = new LinkedHashMap<>();
	private final Map<String, Integer> unread = new LinkedHashMap<>();
	private boolean loaded;
	private long version;

	/** Applica un messaggio del server; restituisce l'avviso da mostrare, o null. */
	public synchronized Event apply(JsonObject m, long now) {
		String t = string(m, "t");
		if (t == null) {
			return null;
		}
		switch (t) {
			case "friends" -> {
				Map<String, Friend> before = new LinkedHashMap<>(friends);
				friends.clear();
				if (m.get("friends") instanceof JsonArray a) {
					for (JsonElement e : a) {
						if (e instanceof JsonObject o) {
							Friend f = parse(o);
							if (f != null) {
								friends.put(f.uuid(), f);
							}
						}
					}
				}
				chats.keySet().retainAll(friends.keySet());
				invites.keySet().retainAll(friends.keySet());
				unread.keySet().retainAll(friends.keySet());
				version++;
				boolean first = !loaded;
				loaded = true;
				if (first) {
					return null;
				}
				// una richiesta nuova, o una richiesta nostra accettata
				for (Friend f : friends.values()) {
					Friend old = before.get(f.uuid());
					if (f.status() == Status.INCOMING && old == null) {
						return new Event("request", f.uuid(), f.name(), null);
					}
					if (f.status() == Status.FRIEND && old != null && old.status() == Status.OUTGOING) {
						return new Event("accepted", f.uuid(), f.name(), null);
					}
				}
				return null;
			}
			case "friend" -> {
				Friend f = parse(m);
				if (f == null) {
					return null;
				}
				Friend old = friends.put(f.uuid(), f);
				version++;
				if (old != null && !old.online() && f.online()) {
					return new Event("online", f.uuid(), f.name(), null);
				}
				return null;
			}
			case "invite" -> {
				String uuid = string(m, "uuid");
				String server = string(m, "server");
				Friend f = uuid == null ? null : friends.get(uuid);
				if (f == null || server == null) {
					return null;
				}
				invites.put(uuid, new Invite(uuid, f.name(), server, string(m, "mc"), now));
				version++;
				return new Event("invite", uuid, f.name(), server);
			}
			case "dm" -> {
				String from = string(m, "from");
				String text = string(m, "text");
				Friend f = from == null ? null : friends.get(from);
				if (f == null || text == null) {
					return null;
				}
				add(from, new Message(false, text, now, true));
				unread.merge(from, 1, Integer::sum);
				return new Event("dm", from, f.name(), text);
			}
			case "dm_sent" -> {
				String to = string(m, "to");
				String text = string(m, "text");
				if (to == null || text == null || !friends.containsKey(to)) {
					return null;
				}
				add(to, new Message(true, text, now, m.has("ok") && m.get("ok").getAsBoolean()));
				return null;
			}
			case "notice" -> {
				String key = string(m, "key");
				String uuid = string(m, "uuid");
				Friend f = uuid == null ? null : friends.get(uuid);
				return key == null ? null : new Event("notice", uuid, f == null ? null : f.name(), key);
			}
			default -> {
				return null;
			}
		}
	}

	private void add(String uuid, Message msg) {
		List<Message> list = chats.computeIfAbsent(uuid, k -> new ArrayList<>());
		list.add(msg);
		while (list.size() > MAX_MESSAGES) {
			list.remove(0);
		}
		version++;
	}

	private static Friend parse(JsonObject o) {
		String uuid = string(o, "uuid");
		String status = string(o, "status");
		if (uuid == null || status == null) {
			return null;
		}
		Status s = switch (status) {
			case "friend" -> Status.FRIEND;
			case "incoming" -> Status.INCOMING;
			case "outgoing" -> Status.OUTGOING;
			default -> null;
		};
		if (s == null) {
			return null;
		}
		boolean online = o.has("online") && o.get("online").isJsonPrimitive() && o.get("online").getAsBoolean();
		String name = string(o, "name");
		return new Friend(uuid, name == null ? "?" : name, s, online, string(o, "mc"), online ? string(o, "where") : null, string(o, "server"));
	}

	/** Richieste ricevute, poi amici (online prima, poi per nome), poi richieste mandate. */
	public synchronized List<Friend> list() {
		List<Friend> out = new ArrayList<>(friends.values());
		out.sort(Comparator.comparingInt((Friend f) -> f.status() == Status.INCOMING ? 0 : f.status() == Status.FRIEND ? 1 : 2)
				.thenComparing(f -> !f.online())
				.thenComparing(f -> f.name().toLowerCase(java.util.Locale.ROOT)));
		return out;
	}

	public synchronized Friend get(String uuid) {
		return friends.get(uuid);
	}

	public synchronized List<Message> chat(String uuid) {
		return List.copyOf(chats.getOrDefault(uuid, List.of()));
	}

	public synchronized Invite invite(String uuid) {
		return invites.get(uuid);
	}

	public synchronized void dropInvite(String uuid) {
		if (invites.remove(uuid) != null) {
			version++;
		}
	}

	public synchronized int unread(String uuid) {
		return unread.getOrDefault(uuid, 0);
	}

	public synchronized void read(String uuid) {
		unread.remove(uuid);
	}

	/** Richieste ricevute e messaggi non letti: il numero sulla scheda Amici. */
	public synchronized int badge() {
		int n = 0;
		for (Friend f : friends.values()) {
			if (f.status() == Status.INCOMING) {
				n++;
			}
		}
		for (int u : unread.values()) {
			n += u;
		}
		return n + invites.size();
	}

	public synchronized boolean loaded() {
		return loaded;
	}

	/** Cresce a ogni cambiamento: chi disegna sa quando ricalcolare. */
	public synchronized long version() {
		return version;
	}

	public synchronized void clear() {
		friends.clear();
		invites.clear();
		unread.clear();
		loaded = false;
		version++;
		// i messaggi restano finché il gioco è aperto: un ricollegamento non li cancella
	}

	/** Testo del messaggio come lo accetta il server: niente caratteri di controllo né colori, al massimo 256. */
	public static String cleanMessage(String text) {
		StringBuilder b = new StringBuilder();
		text.codePoints().filter(c -> c >= 0x20 && c != 0x7f && c != 0xa7).forEach(b::appendCodePoint);
		String s = b.toString().trim();
		return s.length() > MAX_DM ? s.substring(0, MAX_DM) : s;
	}

	private static String string(JsonObject m, String key) {
		JsonElement e = m.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
	}
}
