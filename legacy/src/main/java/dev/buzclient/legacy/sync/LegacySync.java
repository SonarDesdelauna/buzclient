package dev.buzclient.legacy.sync;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.buzclient.cosmetic.Cosmetic;
import dev.buzclient.cosmetic.LegacyCosmetics;
import dev.buzclient.legacy.BuzLegacy;
import dev.buzclient.sync.SyncState;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.Session;
import net.minecraft.entity.player.PlayerEntity;

/**
 * BuzClient Sync sulla 1.8.9: stesso server e stessi messaggi delle altre versioni. Per provare l'account chiede a
 * Mojang il certificato della chat (la 1.8.9 non ce l'ha di suo): il token va solo a Mojang, mai a BuzClient Sync.
 */
public final class LegacySync {
	private static final String URL = System.getenv().getOrDefault("BUZ_SYNC_URL", "wss://buzclient-sync.windowshot-exe.workers.dev/v1");
	private static final String CERTIFICATES = "https://api.minecraftservices.com/player/certificates";
	private static final LegacySync INSTANCE = new LegacySync();

	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	private final SyncState state = new SyncState();
	private final Object sendLock = new Object();
	private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "BuzClient-Sync-messaggi");
		t.setDaemon(true);
		return t;
	});
	private volatile WebSocket socket;
	private volatile boolean ready;
	private volatile long wait = 1000;
	private Set<String> watched = new HashSet<>();
	private List<String> sentLook;
	private Thread thread;
	/** Certificato della chat: chiave privata, chiave pubblica (DER), firma di Mojang, scadenza. */
	private record Certificate(PrivateKey key, byte[] publicKey, String signature, long expires, String token) {
	}
	private Certificate certificate;

	private LegacySync() {
	}

	public static LegacySync get() {
		return INSTANCE;
	}

	public SyncState state() {
		return state;
	}

	private final dev.buzclient.sync.Friends friends = new dev.buzclient.sync.Friends();
	private String sentPresence;

	public dev.buzclient.sync.Friends friends() {
		return friends;
	}

	public boolean connected() {
		return ready;
	}

	/** Vero se quel giocatore usa BuzClient ed è collegato a Sync. */
	public boolean usesBuzClient(UUID id) {
		return ready && id != null && state.get(hex(id)) != null;
	}

	public static String hex(UUID id) {
		return id.toString().replace("-", "");
	}

	private static boolean enabled() {
		return BuzLegacy.config() != null && BuzLegacy.config().shareLooks;
	}

	public void start() {
		if (thread != null) {
			return;
		}
		BuzLegacy.LOG.info("[BuzClient] Sync: {}", URL);
		thread = new Thread(this::loop, "BuzClient-Sync");
		thread.setDaemon(true);
		thread.start();
	}

	private void loop() {
		while (true) {
			MinecraftClient mc = MinecraftClient.getInstance();
			if (!enabled() || mc == null || mc.getSession() == null) {
				wait = 1000;
				sleep(1000);
				continue;
			}
			try {
				connectOnce(mc.getSession());
			} catch (Exception e) {
				BuzLegacy.LOG.info("[BuzClient] Sync non raggiungibile: {}", e.toString());
			}
			socket = null;
			ready = false;
			state.clear();
			friends.clear();
			sentPresence = null;
			synchronized (sendLock) {
				watched = new HashSet<>();
				sentLook = null;
			}
			sleep(wait);
			wait = Math.min(wait * 2, 60_000);
		}
	}

	private void connectOnce(Session session) throws Exception {
		CompletableFuture<Void> closed = new CompletableFuture<>();
		WebSocket ws = http.newWebSocketBuilder().buildAsync(URI.create(URL), new Listener(session, closed)).get(15, TimeUnit.SECONDS);
		socket = ws;
		while (!closed.isDone()) {
			if (!enabled() || MinecraftClient.getInstance().getSession() != session) {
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

	private void send(JsonObject m) {
		WebSocket ws = socket;
		if (ws == null) {
			return;
		}
		synchronized (sendLock) {
			try {
				ws.sendText(m.toString(), true).get(5, TimeUnit.SECONDS);
			} catch (Exception e) {
				ws.abort();
			}
		}
	}

	private final class Listener implements WebSocket.Listener {
		private final Session session;
		private final CompletableFuture<Void> closed;
		private final StringBuilder partial = new StringBuilder();

		Listener(Session session, CompletableFuture<Void> closed) {
			this.session = session;
			this.closed = closed;
		}

		@Override
		public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
			partial.append(data);
			if (last) {
				String text = partial.toString();
				partial.setLength(0);
				worker.execute(() -> {
					try {
						JsonElement e = new JsonParser().parse(text);
						if (e.isJsonObject()) {
							handle(session, e.getAsJsonObject());
						}
					} catch (Exception ex) {
						BuzLegacy.LOG.debug("[BuzClient] Sync: messaggio scartato: {}", ex.toString());
					}
				});
			}
			ws.request(1);
			return null;
		}

		@Override
		public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
			BuzLegacy.LOG.info("[BuzClient] Sync chiuso: {} {}", code, reason);
			closed.complete(null);
			return null;
		}

		@Override
		public void onError(WebSocket ws, Throwable error) {
			closed.complete(null);
		}
	}

	private void handle(Session session, JsonObject m) {
		String type = m.has("t") ? m.get("t").getAsString() : "";
		switch (type) {
			case "challenge" -> {
				JsonObject auth = new JsonObject();
				auth.addProperty("t", "auth");
				auth.addProperty("name", session.getUsername());
				auth.addProperty("client", "game");
				auth.addProperty("mc", "1.8.9");
				try {
					Certificate c = certificate(session);
					Signature sig = Signature.getInstance("SHA256withRSA");
					sig.initSign(c.key());
					sig.update(m.get("code").getAsString().getBytes(StandardCharsets.UTF_8));
					Base64.Encoder b64 = Base64.getEncoder();
					auth.addProperty("uuid", session.getUuid().replace("-", ""));
					auth.addProperty("key", b64.encodeToString(c.publicKey()));
					auth.addProperty("expires", c.expires());
					auth.addProperty("keySig", c.signature());
					auth.addProperty("sig", b64.encodeToString(sig.sign()));
				} catch (Exception e) {
					// senza certificato il server rifiuta l'accesso (gli account di prova "Test…" in locale passano lo stesso)
					BuzLegacy.LOG.warn("[BuzClient] Sync: certificato dell'account non disponibile: {}", e.toString());
				}
				send(auth);
			}
			case "ready" -> {
				ready = true;
				wait = 1000;
				BuzLegacy.LOG.info("[BuzClient] Sync collegato");
			}
			case "friends", "friend", "invite", "dm", "dm_sent", "notice" -> friends.apply(m, System.currentTimeMillis());
			default -> state.apply(m, System.currentTimeMillis());
		}
	}

	private String sentDiscord;

	/** L'attività su Discord: va anche senza il collegamento agli amici. */
	private void discord(MinecraftClient mc) {
		dev.buzclient.sync.DiscordPresence.setEnabled(BuzLegacy.config().discordActivity);
		String where = mc.world == null ? "menu" : mc.isIntegratedServerRunning() ? "single" : "server";
		String server = null;
		if ("server".equals(where) && BuzLegacy.config().shareServer && mc.getCurrentServerEntry() != null) {
			server = mc.getCurrentServerEntry().address;
		}
		String key = where + "|" + server;
		if (!key.equals(sentDiscord)) {
			sentDiscord = key;
			dev.buzclient.sync.DiscordPresence.update(where, server, "1.8.9");
		}
	}

	/** Dove sei, per gli amici (come nelle versioni nuove). */
	private void presence(MinecraftClient mc) {
		String where = mc.world == null ? "menu" : mc.isIntegratedServerRunning() ? "single" : "server";
		String server = null;
		if ("server".equals(where) && BuzLegacy.config().shareServer && mc.getCurrentServerEntry() != null) {
			server = mc.getCurrentServerEntry().address;
		}
		String key = where + "|" + server;
		if (key.equals(sentPresence)) {
			return;
		}
		sentPresence = key;
		JsonObject m = new JsonObject();
		m.addProperty("t", "presence");
		m.addProperty("where", where);
		m.addProperty("mc", "1.8.9");
		if (server != null) {
			m.addProperty("server", server);
		}
		CompletableFuture.runAsync(() -> send(m));
	}

	/** Certificato della chat da Mojang, tenuto finché non sta per scadere. Il token va solo a Mojang. */
	private Certificate certificate(Session session) throws Exception {
		String token = session.getAccessToken();
		Certificate c = certificate;
		if (c != null && c.token().equals(token) && c.expires() - System.currentTimeMillis() > 10 * 60_000) {
			return c;
		}
		HttpRequest req = HttpRequest.newBuilder(URI.create(CERTIFICATES)).timeout(Duration.ofSeconds(15))
				.header("Authorization", "Bearer " + token).POST(HttpRequest.BodyPublishers.noBody()).build();
		HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
		if (res.statusCode() != 200) {
			throw new IllegalStateException("Mojang risponde " + res.statusCode());
		}
		JsonObject body = new JsonParser().parse(res.body()).getAsJsonObject();
		JsonObject pair = body.getAsJsonObject("keyPair");
		byte[] priv = pem(pair.get("privateKey").getAsString());
		byte[] pub = pem(pair.get("publicKey").getAsString());
		PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(priv));
		long expires = Instant.parse(body.get("expiresAt").getAsString()).toEpochMilli();
		c = new Certificate(key, pub, body.get("publicKeySignatureV2").getAsString(), expires, token);
		certificate = c;
		return c;
	}

	private static byte[] pem(String text) {
		String b64 = text.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
		return Base64.getDecoder().decode(b64);
	}

	/** A ogni tick: cosa indosso e quali giocatori mi interessano (vicini e nella lista Tab). */
	public void tick(MinecraftClient mc) {
		discord(mc);
		if (ready) {
			presence(mc);
		}
		if (!ready || mc.player == null) {
			return;
		}
		List<String> look = LegacyCosmetics.wardrobe().worn().stream().map(Cosmetic::id).toList();
		if (!look.equals(sentLook)) {
			sentLook = look;
			JsonObject m = new JsonObject();
			m.addProperty("t", "look");
			JsonArray a = new JsonArray();
			look.forEach(id -> a.add(new com.google.gson.JsonPrimitive(id)));
			m.add("cosmetics", a);
			CompletableFuture.runAsync(() -> send(m));
		}
		Set<String> visible = new HashSet<>();
		if (dev.buzclient.cosmetic.LegacyCosmetics.DEBUG_AS != null) {
			visible.add(dev.buzclient.cosmetic.LegacyCosmetics.DEBUG_AS);
		}
		UUID me = mc.player.getUuid();
		if (mc.world != null) {
			for (PlayerEntity p : mc.world.playerEntities) {
				if (!p.getUuid().equals(me) && visible.size() < 200) {
					visible.add(hex(p.getUuid()));
				}
			}
		}
		if (mc.getNetworkHandler() != null) {
			for (PlayerListEntry info : mc.getNetworkHandler().getPlayerList()) {
				UUID id = info.getProfile().getId();
				if (id != null && !id.equals(me) && visible.size() < 200) {
					visible.add(hex(id));
				}
			}
		}
		SyncState.Delta delta;
		synchronized (sendLock) {
			delta = SyncState.diff(watched, visible);
			watched = visible;
		}
		state.keepOnly(visible);
		if (!delta.isEmpty()) {
			JsonObject m = new JsonObject();
			m.addProperty("t", "watch");
			JsonArray add = new JsonArray();
			delta.add().forEach(u -> add.add(new com.google.gson.JsonPrimitive(u)));
			JsonArray remove = new JsonArray();
			delta.remove().forEach(u -> remove.add(new com.google.gson.JsonPrimitive(u)));
			m.add("add", add);
			m.add("remove", remove);
			CompletableFuture.runAsync(() -> send(m));
		}
	}

	private static void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
