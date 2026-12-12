package dev.buzclient.cosmetic;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Il server Sync accetta solo cosmetici ed emote che esistono: l'elenco sta in sync/src/catalog.json.
 * Con BUZ_WRITE_CATALOG=1 il test lo riscrive; altrimenti controlla che sia aggiornato.
 */
class SyncCatalogTest {
	@Test
	void serverCatalogMatchesTheClient() throws Exception {
		String cosmetics = Cosmetics.all().stream()
				.map(c -> "\n    \"" + c.id() + "\": \"" + c.slot().name().toLowerCase(java.util.Locale.ROOT) + "\"")
				.collect(Collectors.joining(","));
		String emotes = Emotes.all().stream().map(e -> "\n    \"" + e.id() + "\"").collect(Collectors.joining(","));
		String json = "{\n  \"cosmetics\": {" + cosmetics + "\n  },\n  \"emotes\": [" + emotes + "\n  ]\n}\n";
		Path file = root().resolve("sync/src/catalog.json");
		if (System.getenv("BUZ_WRITE_CATALOG") != null) {
			Files.write(file, json.getBytes(StandardCharsets.UTF_8));
		}
		assertEquals(json, new String(Files.readAllBytes(file), StandardCharsets.UTF_8),
				"sync/src/catalog.json è vecchio: rilancia i test con BUZ_WRITE_CATALOG=1");
	}

	private static Path root() {
		Path p = Paths.get("").toAbsolutePath();
		while (p != null && !Files.exists(p.resolve("sync"))) {
			p = p.getParent();
		}
		return p;
	}
}
