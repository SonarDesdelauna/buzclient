package dev.buzclient.music;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Avvia e sorveglia il bridge SMTC ({@code buz-media-bridge.exe}).
 * <ul>
 *   <li>l'eseguibile è dentro il jar; viene copiato in {@code config/buzclient/native/} e verificato con SHA-256
 *       prima di ogni avvio (se l'hash non corrisponde non viene eseguito);</li>
 *   <li>un thread legge lo stdout (NDJSON) e pubblica lo stato in un {@link AtomicReference}: il thread di
 *       rendering lo legge senza lock;</li>
 *   <li>ping ogni 5 s: se il gioco si chiude male il bridge si spegne da solo dopo 15 s;</li>
 *   <li>se il bridge termina viene riavviato con attesa crescente 1, 2, 4… fino a 60 s.</li>
 * </ul>
 * Su sistemi diversi da Windows lo stato resta {@link MediaState.Status#UNAVAILABLE}.
 */
public final class MediaService {
	private static final Logger LOG = LoggerFactory.getLogger("BuzClient/Music");
	static final String RESOURCE_DIR = "/assets/buzclient/native/windows-x64/";
	static final String EXE = "buz-media-bridge.exe";
	private static final long PING_MS = 5_000;
	private static final long MAX_BACKOFF_MS = 60_000;
	/** Se il bridge è rimasto vivo almeno così a lungo, l'attesa per il riavvio riparte da 1 s. */
	private static final long STABLE_MS = 30_000;

	/** Comando fallito: {@code action} come nel protocollo, {@code error} come restituito dal bridge. */
	public record Failure(String action, String error) {
	}

	private final Path nativeDir;
	private final AtomicReference<MediaState> state = new AtomicReference<>(MediaState.CONNECTING);
	private final AtomicLong reqIds = new AtomicLong();
	private final Map<Long, String> pending = new HashMap<>();
	private final Object writeLock = new Object();
	private volatile Consumer<Failure> failureListener = f -> { };
	private volatile boolean running;
	private boolean loggedUnsupported;
	/** Cambia a ogni start/stop: i thread di un avvio precedente si fermano da soli. */
	private volatile int generation;
	private volatile Process process;
	private BufferedWriter stdin;
	private Thread supervisor;
	private Thread pinger;
	/** Sessione scelta a mano (rotella sul widget), reinviata a ogni riavvio del bridge. */
	private volatile String selected;

	public MediaService(Path nativeDir) {
		this.nativeDir = nativeDir;
	}

	public static boolean supported() {
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
		return os.startsWith("windows") && (arch.equals("amd64") || arch.equals("x86_64"));
	}

	public MediaState state() {
		return state.get();
	}

	public void onFailure(Consumer<Failure> listener) {
		this.failureListener = listener;
	}

	private final java.util.Set<String> users = new java.util.HashSet<>();

	/** Un modulo che usa il bridge (widget, karaoke): il bridge resta acceso finché almeno uno lo usa. */
	public synchronized void acquire(String user) {
		users.add(user);
		start();
	}

	public synchronized void release(String user) {
		users.remove(user);
		if (users.isEmpty()) {
			stop();
		}
	}

	public synchronized void start() {
		if (running) {
			return;
		}
		if (!supported()) {
			state.set(MediaState.UNAVAILABLE);
			if (loggedUnsupported) {
				return;
			}
			loggedUnsupported = true;
			LOG.info("[BuzClient] Widget musica non disponibile su {} {}: il bridge esiste solo per Windows x64",
					System.getProperty("os.name"), System.getProperty("os.arch"));
			return;
		}
		running = true;
		int gen = ++generation;
		state.set(MediaState.CONNECTING);
		supervisor = new Thread(() -> superviseLoop(gen), "BuzClient-MediaBridge");
		supervisor.setDaemon(true);
		supervisor.start();
		pinger = new Thread(() -> pingLoop(gen), "BuzClient-MediaPing");
		pinger.setDaemon(true);
		pinger.start();
	}

	public synchronized void stop() {
		if (!running) {
			return;
		}
		running = false;
		generation++;
		if (supervisor != null) {
			supervisor.interrupt();
		}
		if (pinger != null) {
			pinger.interrupt();
		}
		Process p = process;
		if (p != null) {
			p.destroy();
		}
		state.set(MediaState.CONNECTING);
	}

	private boolean alive(int gen) {
		return running && generation == gen;
	}

	/** Invia un comando alla sessione mostrata (o a {@code session} se non nullo). */
	public void command(String session, String action, Long value) {
		long id = reqIds.incrementAndGet();
		synchronized (pending) {
			pending.put(id, action);
		}
		if (!send(MediaModel.command(id, session, action, value))) {
			synchronized (pending) {
				pending.remove(id);
			}
			failureListener.accept(new Failure(action, "not_connected"));
		}
	}

	/** Segue una sessione precisa; {@code null} torna alla sessione corrente di Windows. */
	public void select(String session) {
		selected = session;
		send(MediaModel.select(session));
	}

	private boolean send(String line) {
		synchronized (writeLock) {
			if (stdin == null) {
				return false;
			}
			try {
				stdin.write(line);
				stdin.write('\n');
				stdin.flush();
				return true;
			} catch (IOException e) {
				return false;
			}
		}
	}

	private void pingLoop(int gen) {
		while (alive(gen)) {
			try {
				Thread.sleep(PING_MS);
			} catch (InterruptedException e) {
				return;
			}
			send(MediaModel.PING);
		}
	}

	private void superviseLoop(int gen) {
		long backoff = 1_000;
		while (alive(gen)) {
			long started = System.currentTimeMillis();
			try {
				Path exe = extract();
				runOnce(exe, gen);
			} catch (IOException | RuntimeException e) {
				LOG.warn("[BuzClient] Bridge musica: {}", e.getMessage());
			}
			if (!alive(gen)) {
				break;
			}
			state.set(MediaState.CONNECTING);
			if (System.currentTimeMillis() - started > STABLE_MS) {
				backoff = 1_000;
			}
			LOG.info("[BuzClient] Bridge musica terminato, riavvio fra {} s", backoff / 1000);
			try {
				Thread.sleep(backoff);
			} catch (InterruptedException e) {
				break;
			}
			backoff = nextBackoff(backoff);
		}
	}

	static long nextBackoff(long current) {
		return Math.min(current * 2, MAX_BACKOFF_MS);
	}

	private void runOnce(Path exe, int gen) throws IOException {
		ProcessBuilder pb = new ProcessBuilder(exe.toString());
		pb.redirectError(ProcessBuilder.Redirect.DISCARD);
		Process p = pb.start();
		process = p;
		MediaModel model = new MediaModel();
		BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8));
		synchronized (writeLock) {
			stdin = writer;
		}
		if (selected != null) {
			send(MediaModel.select(selected));
		}
		boolean announced = false;
		try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
			String line;
			while ((line = in.readLine()) != null && alive(gen)) {
				if (line.isBlank()) {
					continue;
				}
				MediaModel.CommandResult r;
				try {
					r = model.apply(line, System.currentTimeMillis());
				} catch (RuntimeException e) {
					LOG.debug("[BuzClient] Riga ignorata dal bridge: {}", e.getMessage());
					continue;
				}
				if (!announced && model.version() >= 0) {
					announced = true;
					LOG.info("[BuzClient] Bridge musica collegato (protocollo v{})", model.version());
				}
				if (r != null) {
					String action;
					synchronized (pending) {
						action = pending.remove(r.reqId());
					}
					if (!r.ok() && action != null) {
						failureListener.accept(new Failure(action, r.error()));
					}
				}
				if (alive(gen)) {
					state.set(model.snapshot());
				}
			}
		} finally {
			synchronized (writeLock) {
				if (stdin == writer) {
					stdin = null;
				}
			}
			p.destroy();
			if (process == p) {
				process = null;
			}
		}
	}

	/**
	 * Copia l'eseguibile dal jar se manca o è diverso, e ne verifica l'hash. Il nome del file contiene
	 * l'inizio dell'hash, così un bridge vecchio ancora in chiusura non blocca l'aggiornamento.
	 */
	private Path extract() throws IOException {
		String expected = readResourceText(RESOURCE_DIR + EXE + ".sha256");
		if (expected == null) {
			throw new IOException("bridge non incluso nel jar (build senza Rust?)");
		}
		expected = expected.trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
		Files.createDirectories(nativeDir);
		Path target = nativeDir.resolve("buz-media-bridge-" + expected.substring(0, 12) + ".exe");
		if (!Files.isRegularFile(target) || !expected.equals(sha256(target))) {
			Path tmp = nativeDir.resolve(EXE + ".tmp");
			try (InputStream in = MediaService.class.getResourceAsStream(RESOURCE_DIR + EXE)) {
				if (in == null) {
					throw new IOException("bridge non incluso nel jar");
				}
				Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
			}
			Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
			removeOldCopies(target);
		}
		String actual = sha256(target);
		if (!expected.equals(actual)) {
			throw new IOException("hash del bridge non valido (" + actual + "), non lo eseguo");
		}
		return target;
	}

	private void removeOldCopies(Path keep) {
		try (DirectoryStream<Path> ds = Files.newDirectoryStream(nativeDir, "buz-media-bridge-*.exe")) {
			for (Path p : ds) {
				if (!p.equals(keep)) {
					try {
						Files.deleteIfExists(p);
					} catch (IOException ignored) {
						// ancora in uso: verrà tolto al prossimo aggiornamento
					}
				}
			}
		} catch (IOException ignored) {
			// pulizia facoltativa
		}
	}

	private static String readResourceText(String path) throws IOException {
		try (InputStream in = MediaService.class.getResourceAsStream(path)) {
			return in == null ? null : new String(in.readAllBytes(), StandardCharsets.US_ASCII);
		}
	}

	static String sha256(Path file) throws IOException {
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			try (InputStream in = Files.newInputStream(file)) {
				byte[] buf = new byte[65536];
				int n;
				while ((n = in.read(buf)) > 0) {
					md.update(buf, 0, n);
				}
			}
			return HexFormat.of().formatHex(md.digest());
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
