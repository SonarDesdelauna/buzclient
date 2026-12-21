package dev.buzclient.sync;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Attività su Discord ("Sta giocando a BuzClient"): nel menu, in single player o su un server. I server dell'elenco
 * BuzClient (candidati sul sito e approvati) compaiono con nome e logo; gli altri come "a private server".
 * Parla con l'app Discord del PC dalla sua pipe locale, senza librerie e senza account: se Discord non è aperto non
 * succede niente. Usata uguale dalle versioni nuove e dalla 1.8.9.
 */
public final class DiscordPresence {
	private static final String CLIENT_ID = "1584638440555810979";
	private static final String API = "https://buzclient-sync.windowshot-exe.workers.dev";
	private static final String SITE = "https://sonardesdelauna.github.io/buzclient/";
	private static final long STARTED = System.currentTimeMillis() / 1000;

	private record Listed(String id, String name, String ip) {
	}

	private static final ScheduledExecutorService WORKER = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "BuzClient Discord");
		t.setDaemon(true);
		return t;
	});
	private static RandomAccessFile pipe;
	private static String[] wanted;
	private static String sent;
	private static volatile boolean enabled = true;
	private static List<Listed> listed = List.of();
	private static long listedAt;

	static {
		// se Discord si apre dopo il gioco, ci si collega al giro dopo
		WORKER.scheduleWithFixedDelay(DiscordPresence::push, 20, 20, TimeUnit.SECONDS);
	}

	private DiscordPresence() {
	}

	/**
	 * Dove si trova il giocatore: "menu", "single" o "server"; {@code server} è l'indirizzo, o null se non lo condivide.
	 */
	public static void update(String where, String server, String mc) {
		String[] w = {where, server, mc};
		WORKER.execute(() -> {
			wanted = w;
			push();
		});
	}

	/** Spegne o riaccende l'attività (impostazione del client). */
	public static void setEnabled(boolean on) {
		if (enabled == on) {
			return;
		}
		enabled = on;
		WORKER.execute(() -> {
			if (!on) {
				close();
			}
			sent = null;
			push();
		});
	}

	private static void push() {
		try {
			if (!enabled || wanted == null) {
				return;
			}
			JsonObject activity = activity(wanted[0], wanted[1], wanted[2]);
			String text = activity.toString();
			if (text.equals(sent) && pipe != null) {
				return;
			}
			if (pipe == null && !connect()) {
				return;
			}
			JsonObject args = new JsonObject();
			args.addProperty("pid", ProcessHandle.current().pid());
			args.add("activity", activity);
			JsonObject cmd = new JsonObject();
			cmd.addProperty("cmd", "SET_ACTIVITY");
			cmd.add("args", args);
			cmd.addProperty("nonce", UUID.randomUUID().toString());
			write(1, cmd.toString());
			read();
			sent = text;
		} catch (IOException | RuntimeException e) {
			close();
		}
	}

	private static JsonObject activity(String where, String server, String mc) {
		JsonObject a = new JsonObject();
		JsonObject assets = new JsonObject();
		Listed l = "server".equals(where) && server != null ? find(server) : null;
		a.addProperty("details", switch (where) {
			case "server" -> l != null ? "Playing on " + shown(server) : "Playing on a private server";
			case "single" -> "Singleplayer";
			default -> "In the menu";
		});
		a.addProperty("state", "Minecraft " + mc);
		JsonObject ts = new JsonObject();
		ts.addProperty("start", STARTED);
		a.add("timestamps", ts);
		if (l != null) {
			assets.addProperty("large_image", API + "/servers/" + l.id() + "/logo");
			assets.addProperty("large_text", l.name());
			// il logo di BuzClient piccolo nell'angolo, da indirizzo come quello del server
			assets.addProperty("small_image", SITE + "logo.png");
			assets.addProperty("small_text", "BuzClient");
			// "Unisciti": apre una pagina del sito che copia l'indirizzo (Discord permette solo link)
			JsonArray buttons = new JsonArray();
			JsonObject join = new JsonObject();
			join.addProperty("label", "Unisciti");
			join.addProperty("url", SITE + "join/?ip=" + java.net.URLEncoder.encode(shown(server), StandardCharsets.UTF_8) + "&name=" + java.net.URLEncoder.encode(l.name(), StandardCharsets.UTF_8));
			buttons.add(join);
			a.add("buttons", buttons);
		} else {
			assets.addProperty("large_image", "logo");
			assets.addProperty("large_text", "BuzClient");
		}
		a.add("assets", assets);
		return a;
	}

	/** Il server dell'elenco con quell'indirizzo (o lo stesso dominio: mc.x.net e play.x.net sono lo stesso server). */
	private static Listed find(String address) {
		refreshList();
		String ip = normalize(address);
		for (Listed l : listed) {
			if (l.ip().equals(ip)) {
				return l;
			}
		}
		String base = baseDomain(ip);
		if (base == null) {
			return null;
		}
		for (Listed l : listed) {
			if (base.equals(baseDomain(l.ip()))) {
				return l;
			}
		}
		return null;
	}

	/** L'indirizzo come lo si scrive in Multiplayer: senza la porta standard. */
	static String shown(String address) {
		return normalize(address);
	}

	static String normalize(String address) {
		String a = address.trim().toLowerCase(Locale.ROOT);
		if (a.endsWith(":25565")) {
			a = a.substring(0, a.length() - 6);
		}
		while (a.endsWith(".")) {
			a = a.substring(0, a.length() - 1);
		}
		return a;
	}

	/** Gli ultimi due pezzi del nome (coralmc.it), o null per gli indirizzi numerici e i nomi troppo corti. */
	static String baseDomain(String ip) {
		String host = ip.split(":")[0];
		if (host.matches("[0-9.]+")) {
			return null;
		}
		String[] parts = host.split("\\.");
		return parts.length < 2 ? null : parts[parts.length - 2] + "." + parts[parts.length - 1];
	}

	private static void refreshList() {
		long now = System.currentTimeMillis();
		if (now - listedAt < 10 * 60_000) {
			return;
		}
		listedAt = now;
		try {
			HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
			HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(API + "/servers")).timeout(Duration.ofSeconds(8)).build(), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() != 200) {
				return;
			}
			JsonArray arr = new JsonParser().parse(r.body()).getAsJsonObject().getAsJsonArray("servers");
			List<Listed> out = new java.util.ArrayList<>();
			for (JsonElement e : arr) {
				JsonObject o = e.getAsJsonObject();
				String id = o.get("id").getAsString();
				if (id.matches("[0-9a-f]+")) {
					out.add(new Listed(id, o.get("name").getAsString(), normalize(o.get("ip").getAsString())));
				}
			}
			listed = out;
		} catch (IOException | RuntimeException e) {
			// senza rete restano quelli che si conoscevano
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static boolean connect() {
		if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
			return false;
		}
		for (int i = 0; i < 10; i++) {
			try {
				pipe = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
				JsonObject hello = new JsonObject();
				hello.addProperty("v", 1);
				hello.addProperty("client_id", CLIENT_ID);
				write(0, hello.toString());
				if (read() == 1) {
					return true;
				}
				close();
			} catch (IOException e) {
				close();
			}
		}
		return false;
	}

	private static void write(int op, String json) throws IOException {
		byte[] body = json.getBytes(StandardCharsets.UTF_8);
		ByteBuffer b = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(op).putInt(body.length).put(body);
		pipe.write(b.array());
	}

	/** Legge una risposta di Discord e ne restituisce il tipo (1 = ok, 2 = chiuso). */
	private static int read() throws IOException {
		byte[] head = new byte[8];
		pipe.readFully(head);
		ByteBuffer b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
		int op = b.getInt();
		int len = b.getInt();
		if (len < 0 || len > 1 << 20) {
			throw new IOException("risposta di Discord non valida");
		}
		pipe.readFully(new byte[len]);
		return op;
	}

	private static void close() {
		if (pipe != null) {
			try {
				pipe.close();
			} catch (IOException ignored) {
				// già chiusa
			}
		}
		pipe = null;
		sent = null;
	}
}
