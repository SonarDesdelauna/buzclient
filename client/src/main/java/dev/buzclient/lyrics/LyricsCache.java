package dev.buzclient.lyrics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Cache su disco dei testi ({@code config/buzclient/lyrics-cache/}): un file JSON per brano, chiave = hash di
 * artista + titolo + durata normalizzati.
 * <ul>
 *   <li>LRU con limite di spazio (50 MB): ogni lettura aggiorna la data del file, i più vecchi vengono tolti;</li>
 *   <li>anche "non trovato" viene salvato, ma vale solo 7 giorni;</li>
 *   <li>gli offset per brano ({@code [}/{@code ]}) stanno in {@code offsets.json}.</li>
 * </ul>
 * Thread-safe: tutti i metodi pubblici sono sincronizzati.
 */
public final class LyricsCache {
	public static final long MAX_BYTES = 50L * 1024 * 1024;
	public static final long NOT_FOUND_TTL_MS = 7L * 24 * 3600 * 1000;
	/** 12 dicembre 2026, 15:38 UTC: risultati deboli salvati prima vanno cercati di nuovo. */
	static final long SEARCH_V2_MS = 1_797_089_900_000L;
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

	/** Dati salvati: {@code synced} è il testo LRC originale, {@code plain} quello semplice. */
	public record Entry(String kind, String synced, String plain, String source, long savedAt) {
		public Lyrics toLyrics() {
			return switch (kind) {
				case "SYNCED" -> LrcParser.parse(synced, source);
				case "PLAIN" -> LrcParser.plain(plain, source);
				case "INSTRUMENTAL" -> Lyrics.INSTRUMENTAL;
				default -> Lyrics.NOT_FOUND;
			};
		}
	}

	private final Path dir;
	private final long maxBytes;
	private Map<String, Long> offsets;

	public LyricsCache(Path dir) {
		this(dir, MAX_BYTES);
	}

	LyricsCache(Path dir, long maxBytes) {
		this.dir = dir;
		this.maxBytes = maxBytes;
	}

	/** Chiave stabile per un brano: indipendente da maiuscole, accenti, parentesi e piccole differenze di durata. */
	public static String key(String artist, String title, long durationMs) {
		String s = LyricsMatcher.normalize(artist) + "|" + LyricsMatcher.normalize(title) + "|" + Math.round(durationMs / 2000.0);
		try {
			byte[] h = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(h, 0, 12);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private Path file(String key) {
		return dir.resolve(key + ".json");
	}

	/** Voce valida, o {@code null} se assente, illeggibile o "non trovato" scaduto. */
	public synchronized Entry get(String key, long nowMs) {
		Path f = file(key);
		if (!Files.isRegularFile(f)) {
			return null;
		}
		try {
			Entry e = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Entry.class);
			if (e == null || e.kind() == null) {
				return null;
			}
			boolean weak = "NOT_FOUND".equals(e.kind()) || "PLAIN".equals(e.kind());
			// testi non trovati o senza tempi: si riprova dopo una settimana, e subito se salvati con la ricerca vecchia
			// (prima della 0.1.27 non riprovava con il solo primo artista né cercava il sincronizzato dopo /get)
			if (weak && (nowMs - e.savedAt() > NOT_FOUND_TTL_MS || e.savedAt() < SEARCH_V2_MS)) {
				Files.deleteIfExists(f);
				return null;
			}
			Files.setLastModifiedTime(f, FileTime.fromMillis(Math.max(nowMs, System.currentTimeMillis())));
			return e;
		} catch (IOException | RuntimeException ex) {
			return null;
		}
	}

	public synchronized void put(String key, Entry entry) {
		try {
			Files.createDirectories(dir);
			Path tmp = dir.resolve(key + ".tmp");
			Files.writeString(tmp, GSON.toJson(entry), StandardCharsets.UTF_8);
			Files.move(tmp, file(key), StandardCopyOption.REPLACE_EXISTING);
			trim();
		} catch (IOException ignored) {
			// cache facoltativa: un errore di scrittura non deve fermare il widget
		}
	}

	public synchronized void remove(String key) {
		try {
			Files.deleteIfExists(file(key));
		} catch (IOException ignored) {
			// già rimosso o in uso
		}
	}

	/** Toglie i file usati meno di recente finché la cartella non sta sotto il limite. */
	private void trim() throws IOException {
		List<Path> files = new ArrayList<>();
		long total = 0;
		try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.json")) {
			for (Path p : ds) {
				if (p.getFileName().toString().equals("offsets.json")) {
					continue;
				}
				files.add(p);
				total += Files.size(p);
			}
		}
		if (total <= maxBytes) {
			return;
		}
		files.sort(Comparator.comparingLong(p -> {
			try {
				return Files.getLastModifiedTime(p).toMillis();
			} catch (IOException e) {
				return 0L;
			}
		}));
		for (Path p : files) {
			if (total <= maxBytes) {
				break;
			}
			long size = Files.size(p);
			Files.deleteIfExists(p);
			total -= size;
		}
	}

	// ---------------------------------------------------------------- offset per brano

	public synchronized long offset(String key) {
		return loadOffsets().getOrDefault(key, 0L);
	}

	public synchronized void setOffset(String key, long ms) {
		Map<String, Long> map = loadOffsets();
		if (ms == 0) {
			map.remove(key);
		} else {
			map.put(key, ms);
		}
		try {
			Files.createDirectories(dir);
			Files.writeString(dir.resolve("offsets.json"), GSON.toJson(map), StandardCharsets.UTF_8);
		} catch (IOException ignored) {
			// resta valido in memoria fino alla chiusura
		}
	}

	private Map<String, Long> loadOffsets() {
		if (offsets != null) {
			return offsets;
		}
		offsets = new HashMap<>();
		Path f = dir.resolve("offsets.json");
		if (Files.isRegularFile(f)) {
			try {
				JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
				Map<String, Long> m = GSON.fromJson(o, new TypeToken<Map<String, Long>>() { }.getType());
				if (m != null) {
					offsets.putAll(m);
				}
			} catch (IOException | RuntimeException ignored) {
				// file rovinato: si riparte da zero
			}
		}
		return offsets;
	}

	/** Nome di file sicuro per i testi locali: {@code <Artista> - <Titolo>.lrc}. */
	public static String localFileName(String artist, String title) {
		String name = (artist == null || artist.isBlank() ? "" : artist.strip() + " - ") + (title == null ? "" : title.strip());
		return name.replaceAll("[\\\\/:*?\"<>|]", "_") + ".lrc";
	}
}
