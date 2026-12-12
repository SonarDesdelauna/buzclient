package dev.buzclient.lyrics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Trova il testo del brano attuale, in quest'ordine:
 * <ol>
 *   <li>file locale {@code config/buzclient/lyrics/<Artista> - <Titolo>.lrc};</li>
 *   <li>cache su disco ({@link LyricsCache});</li>
 *   <li>LRCLIB ({@code /api/get}, poi {@code /api/search} con {@link LyricsMatcher}), solo se "Scarica testi
 *       online" è attivo.</li>
 * </ol>
 * Verso LRCLIB vengono inviati solo titolo, artista, album e durata. Al massimo una ricerca per cambio brano,
 * dopo 800 ms di attesa (se si salta di brano in brano non parte niente), timeout 5 s, nessun nuovo tentativo
 * automatico. Tutto il lavoro è su un thread a parte; lo stato si legge senza lock con {@link #state()}.
 */
public final class LyricsService {
	private static final Logger LOG = LoggerFactory.getLogger("BuzClient/Lyrics");
	private static final String API = "https://lrclib.net/api/";
	static final long DEBOUNCE_MS = 800;
	private static final Duration TIMEOUT = Duration.ofSeconds(5);
	/** "Cerca di nuovo" non può partire più spesso di così. */
	private static final long RETRY_COOLDOWN_MS = 5_000;

	public enum Status {
		IDLE,
		LOADING,
		READY,
		/** Rete non raggiungibile o risposta non valida: non salvato in cache, si può riprovare. */
		ERROR
	}

	/** Cosa cercare: titolo e artista già ripuliti. */
	public record Query(String title, String artist, String album, long durationMs) {
		public String key() {
			return LyricsCache.key(artist, title, durationMs);
		}
	}

	public record State(Status status, Query query, Lyrics lyrics, long trackOffsetMs) {
		static final State IDLE = new State(Status.IDLE, null, Lyrics.NOT_FOUND, 0);
	}

	private final Path localDir;
	private final LyricsCache cache;
	private final BooleanSupplier online;
	private final String userAgent;
	private final AtomicReference<State> state = new AtomicReference<>(State.IDLE);
	private final ScheduledExecutorService worker;
	private HttpClient http;
	private ScheduledFuture<?> pending;
	private Query current;
	private long lastRetry;

	public LyricsService(Path configDir, String version, BooleanSupplier online) {
		this.localDir = configDir.resolve("lyrics");
		this.cache = new LyricsCache(configDir.resolve("lyrics-cache"));
		this.online = online;
		this.userAgent = "BuzClient/" + version + " (Minecraft mod; lyrics widget)";
		this.worker = Executors.newSingleThreadScheduledExecutor(r -> {
			Thread t = new Thread(r, "BuzClient-Lyrics");
			t.setDaemon(true);
			return t;
		});
	}

	public State state() {
		return state.get();
	}

	public Path localDir() {
		return localDir;
	}

	/** Brano attuale (o {@code null}). Chiamare quando cambia: richieste uguali vengono ignorate. */
	public synchronized void request(Query q) {
		if (q == null) {
			current = null;
			cancelPending();
			state.set(State.IDLE);
			return;
		}
		if (current != null && current.key().equals(q.key())) {
			return;
		}
		current = q;
		cancelPending();
		state.set(new State(Status.LOADING, q, Lyrics.NOT_FOUND, 0));
		pending = worker.schedule(() -> lookup(q, false), 0, TimeUnit.MILLISECONDS);
	}

	/** "Cerca di nuovo": ignora il "non trovato" in cache e interroga di nuovo LRCLIB (al massimo ogni 5 s). */
	public synchronized boolean retry() {
		long now = System.currentTimeMillis();
		Query q = current;
		if (q == null || now - lastRetry < RETRY_COOLDOWN_MS) {
			return false;
		}
		lastRetry = now;
		cancelPending();
		state.set(new State(Status.LOADING, q, Lyrics.NOT_FOUND, cache.offset(q.key())));
		pending = worker.schedule(() -> lookup(q, true), 0, TimeUnit.MILLISECONDS);
		return true;
	}

	/** Sposta il testo del brano attuale di {@code deltaMs} (positivo = il testo arriva prima). */
	public void nudgeOffset(long deltaMs) {
		State s = state.get();
		if (s.query() == null) {
			return;
		}
		long v = Math.clamp(s.trackOffsetMs() + deltaMs, -10_000, 10_000);
		state.compareAndSet(s, new State(s.status(), s.query(), s.lyrics(), v));
		worker.execute(() -> cache.setOffset(s.query().key(), v));
	}

	public void shutdown() {
		worker.shutdownNow();
	}

	private void cancelPending() {
		if (pending != null) {
			pending.cancel(false);
			pending = null;
		}
	}

	private synchronized boolean stillCurrent(Query q) {
		return current != null && current.key().equals(q.key());
	}

	private void publish(Query q, Status status, Lyrics lyrics) {
		if (stillCurrent(q)) {
			state.set(new State(status, q, lyrics, cache.offset(q.key())));
		}
	}

	private void lookup(Query q, boolean forceOnline) {
		try {
			Lyrics local = readLocal(q);
			if (local != null) {
				publish(q, Status.READY, local);
				return;
			}
			String key = q.key();
			LyricsCache.Entry cached = cache.get(key, System.currentTimeMillis());
			if (cached != null && !(forceOnline && "NOT_FOUND".equals(cached.kind()))) {
				publish(q, Status.READY, cached.toLyrics());
				return;
			}
			if (!online.getAsBoolean()) {
				publish(q, Status.READY, Lyrics.NOT_FOUND);
				return;
			}
			if (!forceOnline) {
				// attesa prima della rete: se nel frattempo il brano cambia, questa ricerca non parte
				synchronized (this) {
					if (!stillCurrent(q)) {
						return;
					}
					pending = worker.schedule(() -> fetchOnline(q), DEBOUNCE_MS, TimeUnit.MILLISECONDS);
				}
				return;
			}
			fetchOnline(q);
		} catch (RuntimeException e) {
			LOG.warn("[BuzClient] Errore nella ricerca del testo: {}", e.toString());
			publish(q, Status.ERROR, Lyrics.NOT_FOUND);
		}
	}

	private void fetchOnline(Query q) {
		if (!stillCurrent(q)) {
			return;
		}
		try {
			LyricsCache.Entry e = queryLrclib(q);
			cache.put(q.key(), e);
			publish(q, Status.READY, e.toLyrics());
		} catch (IOException e) {
			LOG.info("[BuzClient] LRCLIB non raggiungibile: {}", e.getMessage());
			publish(q, Status.ERROR, Lyrics.NOT_FOUND);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (RuntimeException e) {
			LOG.warn("[BuzClient] Risposta LRCLIB non valida: {}", e.toString());
			publish(q, Status.ERROR, Lyrics.NOT_FOUND);
		}
	}

	// ---------------------------------------------------------------- file locali

	private Lyrics readLocal(Query q) {
		if (!Files.isDirectory(localDir)) {
			return null;
		}
		for (String name : List.of(LyricsCache.localFileName(q.artist(), q.title()), LyricsCache.localFileName(null, q.title()))) {
			Path f = localDir.resolve(name);
			if (Files.isRegularFile(f)) {
				try {
					String text = Files.readString(f, StandardCharsets.UTF_8);
					Lyrics l = LrcParser.parse(text, "local");
					return l.kind() == Lyrics.Kind.SYNCED ? l : LrcParser.plain(text, "local");
				} catch (IOException | RuntimeException e) {
					LOG.info("[BuzClient] File di testo illeggibile: {}", f.getFileName());
				}
			}
		}
		return null;
	}

	// ---------------------------------------------------------------- LRCLIB

	private synchronized HttpClient http() {
		if (http == null) {
			http = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NORMAL).build();
		}
		return http;
	}

	private LyricsCache.Entry queryLrclib(Query q) throws IOException, InterruptedException {
		long now = System.currentTimeMillis();
		long seconds = Math.round(q.durationMs() / 1000.0);
		// risultato senza tempi: si tiene, ma si continua a cercare una versione sincronizzata
		LyricsCache.Entry fallback = null;
		// 1) corrispondenza esatta: richiede album e durata
		if (!q.album().isBlank() && seconds > 0 && !q.artist().isBlank()) {
			Map<String, String> p = new LinkedHashMap<>();
			p.put("track_name", q.title());
			p.put("artist_name", q.artist());
			p.put("album_name", q.album());
			p.put("duration", Long.toString(seconds));
			HttpResponse<String> r = get("get", p);
			if (r.statusCode() == 200) {
				LyricsCache.Entry e = toEntry(JsonParser.parseString(r.body()).getAsJsonObject(), now);
				if (!"PLAIN".equals(e.kind()) && !"NOT_FOUND".equals(e.kind())) {
					return e;
				}
				fallback = "PLAIN".equals(e.kind()) ? e : null;
			} else if (r.statusCode() != 404) {
				throw new IOException("HTTP " + r.statusCode());
			}
		}
		// 2) ricerca + punteggio: con tutti gli artisti, poi solo il primo (LRCLIB non trova "A, B"), poi solo il titolo
		List<String> artists = new ArrayList<>();
		artists.add(q.artist());
		String first = LyricsMatcher.firstArtist(q.artist()).strip();
		if (!first.isEmpty() && !first.equalsIgnoreCase(q.artist().strip())) {
			artists.add(first);
		}
		if (!q.artist().isBlank()) {
			artists.add("");
		}
		List<LyricsMatcher.Candidate> candidates = new ArrayList<>();
		for (String artist : artists) {
			Map<String, String> p = new LinkedHashMap<>();
			p.put("track_name", q.title());
			if (!artist.isBlank()) {
				p.put("artist_name", artist);
			}
			HttpResponse<String> r = get("search", p);
			if (r.statusCode() != 200) {
				throw new IOException("HTTP " + r.statusCode());
			}
			if (JsonParser.parseString(r.body()) instanceof JsonArray arr) {
				for (JsonElement el : arr) {
					JsonObject o = el.getAsJsonObject();
					candidates.add(new LyricsMatcher.Candidate(str(o, "trackName"), str(o, "artistName"),
							o.has("duration") && !o.get("duration").isJsonNull() ? o.get("duration").getAsDouble() : 0, o));
				}
			}
			// già trovato un testo sincronizzato valido: niente altre richieste
			List<LyricsMatcher.Candidate> synced = candidates.stream().filter(LyricsService::hasSynced).toList();
			if (LyricsMatcher.best(q.title(), q.artist(), seconds, preferSynced(synced, q, seconds)) != null) {
				break;
			}
		}
		// prima il miglior sincronizzato, poi il migliore in assoluto
		List<LyricsMatcher.Candidate> synced = candidates.stream().filter(LyricsService::hasSynced).toList();
		LyricsMatcher.Candidate best = LyricsMatcher.best(q.title(), q.artist(), seconds, preferSynced(synced, q, seconds));
		if (best == null) {
			best = LyricsMatcher.best(q.title(), q.artist(), seconds, preferSynced(candidates, q, seconds));
		}
		if (best == null) {
			return fallback != null ? fallback : new LyricsCache.Entry("NOT_FOUND", null, null, "lrclib", now);
		}
		LyricsCache.Entry e = toEntry((JsonObject) best.payload(), now);
		return "SYNCED".equals(e.kind()) || fallback == null ? e : fallback;
	}

	/**
	 * A parità di punteggio (stesso brano, più caricamenti) conviene quello con il testo sincronizzato: lo mette
	 * prima, così {@link LyricsMatcher#best} lo sceglie in caso di pareggio.
	 */
	private static List<LyricsMatcher.Candidate> preferSynced(List<LyricsMatcher.Candidate> list, Query q, long seconds) {
		List<LyricsMatcher.Candidate> sorted = new ArrayList<>(list);
		sorted.sort((a, b) -> {
			double sa = LyricsMatcher.score(q.title(), q.artist(), seconds, a);
			double sb = LyricsMatcher.score(q.title(), q.artist(), seconds, b);
			if (Math.abs(sa - sb) > 1e-6) {
				return Double.compare(sb, sa);
			}
			return Boolean.compare(hasSynced(b), hasSynced(a));
		});
		return sorted;
	}

	private static boolean hasSynced(LyricsMatcher.Candidate c) {
		return c.payload() instanceof JsonObject o && !str(o, "syncedLyrics").isBlank();
	}

	static LyricsCache.Entry toEntry(JsonObject o, long now) {
		if (o.has("instrumental") && o.get("instrumental").isJsonPrimitive() && o.get("instrumental").getAsBoolean()) {
			return new LyricsCache.Entry("INSTRUMENTAL", null, null, "lrclib", now);
		}
		String synced = str(o, "syncedLyrics");
		if (!synced.isBlank() && LrcParser.parse(synced, "lrclib").synced()) {
			return new LyricsCache.Entry("SYNCED", synced, str(o, "plainLyrics"), "lrclib", now);
		}
		String plain = str(o, "plainLyrics");
		if (!plain.isBlank()) {
			return new LyricsCache.Entry("PLAIN", null, plain, "lrclib", now);
		}
		return new LyricsCache.Entry("NOT_FOUND", null, null, "lrclib", now);
	}

	private HttpResponse<String> get(String endpoint, Map<String, String> params) throws IOException, InterruptedException {
		StringBuilder url = new StringBuilder(API).append(endpoint).append('?');
		boolean first = true;
		for (Map.Entry<String, String> e : params.entrySet()) {
			if (!first) {
				url.append('&');
			}
			first = false;
			url.append(e.getKey()).append('=').append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
		}
		HttpRequest req = HttpRequest.newBuilder(URI.create(url.toString()))
				.timeout(TIMEOUT)
				.header("User-Agent", userAgent)
				.header("Accept", "application/json")
				.GET()
				.build();
		return http().send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
	}

	private static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() ? "" : e.getAsString();
	}
}
