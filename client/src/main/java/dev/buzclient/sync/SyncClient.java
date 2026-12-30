package dev.buzclient.sync;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.buzclient.BuzClient;
import dev.buzclient.cosmetic.Cosmetic;
import dev.buzclient.cosmetic.Look;
import dev.buzclient.cosmetic.RemoteLooks;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Collegamento al server BuzClient Sync (docs/SYNC.md): manda cosa indossi, le tue emote e quali giocatori vedi;
 * riceve lo stesso degli altri. Gira in un thread a parte e non blocca mai il gioco; se il server non c'è, BuzClient
 * funziona come sempre.
 */
public final class SyncClient {
	/** Indirizzo del server BuzClient Sync (Cloudflare). Per le prove si cambia con BUZ_SYNC_URL. */
	/** Solo per le prove: il giocatore locale viene disegnato come se fosse questo UUID visto da Sync. */
	public static final String DEBUG_AS = System.getenv("BUZ_DEBUG_SYNC_AS");
	private static final String DEFAULT_URL = "wss://buzclient-sync.windowshot-exe.workers.dev/v1";
	private static final String URL = System.getenv().getOrDefault("BUZ_SYNC_URL", DEFAULT_URL);

	private final SyncState state = new SyncState();
	private final Friends friends = new Friends();
	/** Ultimo stato mandato agli amici ("dove sono"); si rimanda solo quando cambia. */
	private String sentPresence;
	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	private final Object sendLock = new Object();
	private volatile WebSocket socket;
	private volatile boolean ready;
	private volatile UUID connectedAs;
	/** Ultimi dati mandati: si rimanda solo quando cambiano. */
	private Set<String> watched = new HashSet<>();
	private List<String> sentLook;
	private Thread thread;
	private volatile long wait = 1000;
	/** Un thread solo, così i messaggi si gestiscono nell'ordine in cui arrivano. */
	private final java.util.concurrent.ExecutorService worker = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "BuzClient-Sync-messaggi");
		t.setDaemon(true);
		return t;
	});

	public SyncState state() {
		return state;
	}

	public Friends friends() {
		return friends;
	}

	public boolean connected() {
		return ready;
	}

	/** Vero se il servizio ha un indirizzo (cioè è online). */
	public static boolean available() {
		return !URL.isEmpty();
	}

	private static boolean enabled() {
		BuzClient c = BuzClient.get();
		return !URL.isEmpty() && c != null && c.clientSettings() != null && c.clientSettings().shareLooks.get();
	}

	/** Avvia il thread che si collega e si ricollega da solo. */
	public void start() {
		if (thread != null) {
			return;
		}
		BuzClient.LOG.info("[BuzClient] Sync: {}", URL.isEmpty() ? "servizio non ancora online" : URL);
		thread = new Thread(this::loop, "BuzClient-Sync");
		thread.setDaemon(true);
		thread.start();
	}

	private void loop() {
		while (true) {
			if (!enabled() || Minecraft.getInstance().getUser() == null) {
				// spento: si ricontrolla ogni secondo, senza contare come errore
				wait = 1000;
				sleep(1000);
				continue;
			}
			try {
				connectOnce();
			} catch (Exception e) {
				BuzClient.LOG.info("[BuzClient] Sync non raggiungibile: {}", e.toString());
			}
			disconnected();
			sleep(wait);
			// ricollegamento con attesa crescente: 1 s, 2 s, 4 s… fino a un minuto
			wait = Math.min(wait * 2, 60_000);
		}
	}

	/** Un collegamento, fino a quando si chiude. */
	private void connectOnce() throws Exception {
		CompletableFuture<Void> closed = new CompletableFuture<>();
		User user = Minecraft.getInstance().getUser();
		connectedAs = user.getProfileId();
		WebSocket ws = http.newWebSocketBuilder().buildAsync(URI.create(URL), new Listener(user, closed)).get(15, TimeUnit.SECONDS);
		socket = ws;
		while (!closed.isDone()) {
			// chi spegne lo scambio o cambia account chiude subito il collegamento
			User now = Minecraft.getInstance().getUser();
			if (!enabled() || now == null || !now.getProfileId().equals(connectedAs)) {
				ws.sendClose(WebSocket.NORMAL_CLOSURE, "fine");
				break;
			}
			try {
				closed.get(1, TimeUnit.SECONDS);
			} catch (java.util.concurrent.TimeoutException ignored) {
				// si ricontrolla
			}
		}
	}

	private void disconnected() {
		socket = null;
		ready = false;
		state.clear();
		RemoteLooks.clear();
		synchronized (sendLock) {
			watched = new HashSet<>();
			sentLook = null;
			sentPresence = null;
		}
		friends.clear();
	}

	private void send(JsonObject m) {
		WebSocket ws = socket;
		if (ws == null) {
			return;
		}
		synchronized (sendLock) {
			try {
				// un messaggio alla volta, come vuole WebSocket di Java
				ws.sendText(m.toString(), true).get(5, TimeUnit.SECONDS);
			} catch (Exception e) {
				ws.abort();
			}
		}
	}

	private final class Listener implements WebSocket.Listener {
		private final User user;
		private final CompletableFuture<Void> closed;
		private final StringBuilder partial = new StringBuilder();

		Listener(User user, CompletableFuture<Void> closed) {
			this.user = user;
			this.closed = closed;
		}

		@Override
		public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
			partial.append(data);
			if (last) {
				String text = partial.toString();
				partial.setLength(0);
				// fuori dal thread di WebSocket: lì non si può aspettare un invio (né Mojang) senza bloccare tutto
				worker.execute(() -> {
					try {
						handle(user, JsonParser.parseString(text).getAsJsonObject());
					} catch (Exception e) {
						BuzClient.LOG.debug("[BuzClient] messaggio Sync scartato: {}", e.toString());
					}
				});
			}
			ws.request(1);
			return null;
		}

		@Override
		public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
			BuzClient.LOG.info("[BuzClient] Sync chiuso: {} {}", code, reason);
			closed.complete(null);
			return null;
		}

		@Override
		public void onError(WebSocket ws, Throwable error) {
			closed.complete(null);
		}
	}

	private void handle(User user, JsonObject m) throws Exception {
		String type = m.has("t") ? m.get("t").getAsString() : "";
		switch (type) {
			case "challenge" -> {
				// prova d'identità con la chiave della chat, firmata da Mojang: il token non viene mai usato né mandato
				JsonObject auth = new JsonObject();
				auth.addProperty("t", "auth");
				auth.addProperty("name", user.getName());
				auth.addProperty("client", "game");
				auth.addProperty("mc", net.minecraft.SharedConstants.getCurrentVersion().name());
				try {
					// all'avvio il gestore delle chiavi può non esserci ancora
					for (int i = 0; i < 100 && Minecraft.getInstance().getProfileKeyPairManager() == null; i++) {
						Thread.sleep(100);
					}
					var pair = Minecraft.getInstance().getProfileKeyPairManager().prepareKeyPair().get(30, TimeUnit.SECONDS).orElse(null);
					if (pair != null) {
						var data = pair.publicKey().data();
						java.security.Signature sig = java.security.Signature.getInstance("SHA256withRSA");
						sig.initSign(pair.privateKey());
						sig.update(m.get("code").getAsString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
						java.util.Base64.Encoder b64 = java.util.Base64.getEncoder();
						auth.addProperty("uuid", user.getProfileId().toString().replace("-", ""));
						auth.addProperty("key", b64.encodeToString(data.key().getEncoded()));
						auth.addProperty("expires", data.expiresAt().toEpochMilli());
						auth.addProperty("keySig", b64.encodeToString(data.keySignature()));
						auth.addProperty("sig", b64.encodeToString(sig.sign()));
					} else {
						BuzClient.LOG.warn("[BuzClient] Sync: nessuna chiave dell'account da Mojang");
					}
				} catch (Exception e) {
					// senza chiave il server rifiuterà l'accesso e chiuderà: lo si riprova più tardi
					BuzClient.LOG.warn("[BuzClient] Sync: chiave dell'account non disponibile: {}", e.toString());
				}
				send(auth);
			}
			case "ready" -> {
				ready = true;
				// dopo un accesso riuscito il prossimo ricollegamento riparte da un'attesa breve
				wait = 1000;
				BuzClient.LOG.info("[BuzClient] Sync collegato");
			}
			case "friends", "friend", "invite", "dm", "dm_sent", "notice" -> {
				Friends.Event e = friends.apply(m, System.currentTimeMillis());
				checkNames();
				if (e != null) {
					Minecraft.getInstance().execute(() -> FriendToasts.show(e));
				}
			}
			default -> state.apply(m, System.currentTimeMillis());
		}
	}

	// ------------------------------------------------------------------ amici

	private void sendAsync(JsonObject m) {
		if (ready) {
			CompletableFuture.runAsync(() -> send(m));
		}
	}

	private static JsonObject msg(String type, String key, String value) {
		JsonObject m = new JsonObject();
		m.addProperty("t", type);
		if (key != null) {
			m.addProperty(key, value);
		}
		return m;
	}

	/**
	 * Manda una richiesta d'amicizia a un nome di Minecraft. L'UUID lo dà Mojang (dal tuo PC, solo il nome), così
	 * nessuno può fingersi un altro. Il risultato: null se mandata, altrimenti la chiave del messaggio d'errore.
	 */
	public CompletableFuture<String> addFriend(String name) {
		if (!ready) {
			return CompletableFuture.completedFuture("buzclient.friends.offline_self");
		}
		if (!name.matches("[A-Za-z0-9_]{1,16}")) {
			return CompletableFuture.completedFuture("buzclient.friends.not_found");
		}
		var req = java.net.http.HttpRequest.newBuilder(URI.create("https://api.mojang.com/users/profiles/minecraft/" + name))
				.timeout(Duration.ofSeconds(10)).GET().build();
		return http.sendAsync(req, java.net.http.HttpResponse.BodyHandlers.ofString()).handle((r, err) -> {
			if (err != null || r.statusCode() >= 500) {
				return "buzclient.friends.mojang_down";
			}
			if (r.statusCode() != 200) {
				return "buzclient.friends.not_found";
			}
			JsonObject p = JsonParser.parseString(r.body()).getAsJsonObject();
			String id = p.get("id").getAsString();
			if (connectedAs != null && id.equalsIgnoreCase(hex(connectedAs))) {
				return "buzclient.friends.not_found";
			}
			JsonObject m = msg("friend_add", "uuid", id);
			m.addProperty("name", p.get("name").getAsString());
			send(m);
			return null;
		});
	}

	public void acceptFriend(String uuid) {
		sendAsync(msg("friend_accept", "uuid", uuid));
	}

	/** Toglie un amico, rifiuta una richiesta o annulla una mandata. */
	public void removeFriend(String uuid) {
		sendAsync(msg("friend_remove", "uuid", uuid));
	}

	/** Invita un amico nel server in cui sei. */
	public void invite(String uuid) {
		sendAsync(msg("invite", "uuid", uuid));
	}

	public void message(String uuid, String text) {
		String clean = Friends.cleanMessage(text);
		if (!clean.isEmpty()) {
			JsonObject m = msg("dm", "to", uuid);
			m.addProperty("text", clean);
			sendAsync(m);
		}
	}

	/** Nomi veri (chiesti a Mojang dall'UUID) di chi ci manda una richiesta: il nome che dà il server lo sceglie il client. */
	private final java.util.Map<String, String> realNames = new java.util.concurrent.ConcurrentHashMap<>();

	private void checkNames() {
		for (Friends.Friend f : friends.list()) {
			if (f.status() != Friends.Status.INCOMING || realNames.putIfAbsent(f.uuid(), "") != null) {
				continue;
			}
			var req = java.net.http.HttpRequest.newBuilder(URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + f.uuid()))
					.timeout(Duration.ofSeconds(10)).GET().build();
			// se Mojang non lo conosce o non risponde resta il nome dato, con un "(?)" accanto
			String unconfirmed = f.name() + " (?)";
			http.sendAsync(req, java.net.http.HttpResponse.BodyHandlers.ofString()).thenAccept(r -> {
				if (r.statusCode() == 200) {
					realNames.put(f.uuid(), JsonParser.parseString(r.body()).getAsJsonObject().get("name").getAsString());
				} else {
					realNames.put(f.uuid(), unconfirmed);
				}
			}).exceptionally(err -> {
				realNames.put(f.uuid(), unconfirmed);
				return null;
			});
		}
	}

	/** Nome da mostrare: per le richieste ricevute quello confermato da Mojang (o "…" mentre lo si chiede). */
	public String displayName(Friends.Friend f) {
		if (f.status() != Friends.Status.INCOMING) {
			return f.name();
		}
		String real = realNames.get(f.uuid());
		return real == null || real.isEmpty() ? "…" : real;
	}

	/** Cancella dal server i tuoi amici e il tuo nome. */
	public void forget() {
		sendAsync(msg("forget", null, null));
	}

	private String sentDiscord;

	/** L'attività su Discord: va anche senza il collegamento agli amici. */
	private void discord(Minecraft mc) {
		BuzClient c = BuzClient.get();
		boolean on = c == null || c.clientSettings() == null || c.clientSettings().discordActivity.get();
		DiscordPresence.setEnabled(on);
		String where = mc.level == null || mc.player == null ? "menu" : mc.isLocalServer() ? "single" : "server";
		String server = null;
		if ("server".equals(where)) {
			var data = mc.getCurrentServer();
			boolean share = c != null && c.clientSettings() != null && c.clientSettings().shareServer.get();
			if (share && data != null && !data.isRealm() && !data.isLan()) {
				server = data.ip;
			}
		}
		String key = where + "|" + server;
		if (!key.equals(sentDiscord)) {
			sentDiscord = key;
			DiscordPresence.update(where, server, net.minecraft.SharedConstants.getCurrentVersion().name());
		}
	}

	/** Dove sei, per gli amici: nel menu, in single player o in un server (con l'indirizzo, se lo condividi). */
	private void presence(Minecraft mc) {
		String where;
		String server = null;
		if (mc.level == null || mc.player == null) {
			where = "menu";
		} else if (mc.isLocalServer()) {
			where = "single";
		} else {
			where = "server";
			var data = mc.getCurrentServer();
			BuzClient c = BuzClient.get();
			boolean share = c != null && c.clientSettings() != null && c.clientSettings().shareServer.get();
			if (share && data != null && !data.isRealm() && !data.isLan()) {
				server = data.ip;
			}
		}
		String key = where + "|" + server;
		if (key.equals(sentPresence)) {
			return;
		}
		sentPresence = key;
		JsonObject m = msg("presence", "where", where);
		m.addProperty("mc", net.minecraft.SharedConstants.getCurrentVersion().name());
		if (server != null) {
			m.addProperty("server", server);
		}
		sendAsync(m);
	}

	private static String hex(UUID u) {
		return u.toString().replace("-", "");
	}

	/** Ogni tick: manda solo quello che è cambiato (cosmetici indossati, giocatori visibili). */
	public void tick(Minecraft mc) {
		discord(mc);
		if (!ready) {
			return;
		}
		presence(mc);
		BuzClient c = BuzClient.get();
		if (c != null && c.wardrobe() != null) {
			List<String> look = c.wardrobe().worn().stream().map(Cosmetic::id).toList();
			if (!look.equals(sentLook)) {
				sentLook = look;
				JsonObject m = new JsonObject();
				m.addProperty("t", "look");
				JsonArray a = new JsonArray();
				look.forEach(a::add);
				m.add("cosmetics", a);
				CompletableFuture.runAsync(() -> send(m));
			}
		}
		Set<String> visible = new HashSet<>();
		if (DEBUG_AS != null) {
			visible.add(DEBUG_AS);
		}
		if (mc.level != null) {
			for (Player p : mc.level.players()) {
				if (p != mc.player && visible.size() < 200) {
					visible.add(hex(p.getUUID()));
				}
			}
		}
		// anche chi è solo nella lista giocatori (Tab), per mostrare il logo accanto al nome
		if (mc.getConnection() != null && mc.player != null) {
			for (var info : mc.getConnection().getOnlinePlayers()) {
				java.util.UUID id = info.getProfile().id();
				if (id != null && !id.equals(mc.player.getUUID()) && visible.size() < 200) {
					visible.add(hex(id));
				}
			}
		}
		SyncState.Delta delta;
		synchronized (sendLock) {
			delta = SyncState.diff(watched, visible);
			watched = visible;
		}
		if (!delta.isEmpty()) {
			state.keepOnly(visible);
			JsonObject m = new JsonObject();
			m.addProperty("t", "watch");
			JsonArray add = new JsonArray();
			delta.add().forEach(add::add);
			JsonArray remove = new JsonArray();
			delta.remove().forEach(remove::add);
			m.add("add", add);
			m.add("remove", remove);
			CompletableFuture.runAsync(() -> send(m));
		}
	}

	/** Il giocatore locale ha iniziato un'emote ({@code id}) o l'ha fermata ({@code null}). */
	public void emote(String id) {
		if (!ready) {
			return;
		}
		JsonObject m = new JsonObject();
		m.addProperty("t", id == null ? "stop" : "emote");
		if (id != null) {
			m.addProperty("id", id);
		}
		CompletableFuture.runAsync(() -> send(m));
	}

	/** Vero se quel giocatore usa BuzClient ed è collegato a Sync. */
	public boolean usesBuzClient(java.util.UUID id) {
		return ready && id != null && state.get(hex(id)) != null;
	}

	/** UUID già scritti nel formato del server: serve per ogni giocatore visibile, a ogni fotogramma. */
	private static final java.util.Map<UUID, String> HEX = new java.util.concurrent.ConcurrentHashMap<>();

	/** Look di un altro giocatore da disegnare, o null. */
	public Look lookFor(LivingEntity entity) {
		if (!ready) {
			return null;
		}
		if (HEX.size() > 2000) {
			HEX.clear();
		}
		String uuid = DEBUG_AS != null ? DEBUG_AS : HEX.computeIfAbsent(entity.getUUID(), SyncClient::hex);
		return RemoteLooks.of(state.get(uuid), entity, uuid, System.currentTimeMillis());
	}

	private static void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
