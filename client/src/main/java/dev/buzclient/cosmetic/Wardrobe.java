package dev.buzclient.cosmetic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Collezione del giocatore: cosmetici indossati e ruota dei balletti. È unica per tutti i profili. Tutti i cosmetici e i
 * balletti sono gratis e sempre disponibili.
 */
public final class Wardrobe {
	private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger("BuzClient");
	public static final int WHEEL = 8;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final List<String> FIRST_WHEEL = List.of("wave", "clap", "cheer", "jingle", "chicken", "snow_angel");

	private static final class Data {
		Map<String, String> worn = new java.util.TreeMap<>();
		List<String> wheel = new ArrayList<>(FIRST_WHEEL);
	}

	private final Path file;
	private final Map<Cosmetic.Slot, Cosmetic> worn = new EnumMap<>(Cosmetic.Slot.class);
	private final Emote[] wheel = new Emote[WHEEL];
	private List<Cosmetic> wornList = List.of();

	public Wardrobe(Path dir) {
		this.file = dir.resolve("cosmetics.json");
	}

	public static String key(Collectible item) {
		return (item instanceof Emote ? "emote:" : "cosmetic:") + item.id();
	}

	/** Oggetto con la chiave data, oppure null. */
	public static Collectible byKey(String key) {
		return key.startsWith("emote:") ? Emotes.get(key.substring(6)) : key.startsWith("cosmetic:") ? Cosmetics.get(key.substring(9)) : null;
	}

	public void load() {
		Data d = new Data();
		if (Files.exists(file)) {
			try {
				Data read = GSON.fromJson(Files.readString(file), Data.class);
				d = read == null ? d : read;
			} catch (IOException | RuntimeException e) {
				LOG.warn("[BuzClient] {} illeggibile, ne tengo una copia e riparto da zero", file, e);
				try {
					Files.copy(file, file.resolveSibling("cosmetics.json.bak"), StandardCopyOption.REPLACE_EXISTING);
				} catch (IOException ignored) {
					// la copia è solo una cortesia
				}
			}
		}
		if (d.worn != null) {
			for (String id : d.worn.values()) {
				Cosmetic c = Cosmetics.get(id);
				if (c != null && isUnlocked(c)) {
					worn.put(c.slot(), c);
				}
			}
		}
		if (d.wheel != null) {
			for (int i = 0; i < Math.min(WHEEL, d.wheel.size()); i++) {
				Emote e = Emotes.get(d.wheel.get(i));
				wheel[i] = e != null && isUnlocked(e) ? e : null;
			}
		}
		wornList = List.copyOf(worn.values());
	}

	private void save() {
		Data d = new Data();
		worn.forEach((slot, c) -> d.worn.put(slot.name(), c.id()));
		d.wheel = Arrays.stream(wheel).map(e -> e == null ? "" : e.id()).toList();
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling("cosmetics.json.tmp");
			Files.writeString(tmp, GSON.toJson(d));
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			LOG.error("[BuzClient] Impossibile salvare {}", file, e);
		}
	}

	// ------------------------------------------------------------------ sblocchi

	/** Tutto è gratis: ogni cosmetico e balletto si può usare. */
	public boolean isUnlocked(Collectible item) {
		return true;
	}

	// ------------------------------------------------------------------ cosmetici

	public List<Cosmetic> worn() {
		return wornList;
	}

	public boolean isWorn(Cosmetic c) {
		return worn.get(c.slot()) == c;
	}

	/** Indossa il cosmetico o lo toglie se è già indossato. */
	public void toggle(Cosmetic c) {
		if (!isUnlocked(c)) {
			return;
		}
		if (isWorn(c)) {
			worn.remove(c.slot());
		} else {
			worn.put(c.slot(), c);
		}
		wornList = List.copyOf(worn.values());
		save();
	}

	/** Come {@link #worn()}, ma con {@code tried} al posto di quello dello stesso tipo. */
	public List<Cosmetic> wornWith(Cosmetic tried) {
		List<Cosmetic> list = new ArrayList<>(wornList);
		list.removeIf(c -> c.slot() == tried.slot());
		list.add(tried);
		return list;
	}

	// ------------------------------------------------------------------ ruota dei balletti

	public Emote wheel(int i) {
		return wheel[i];
	}

	public boolean inWheel(Emote e) {
		return Arrays.asList(wheel).contains(e);
	}

	public boolean wheelFull() {
		return Arrays.stream(wheel).allMatch(Objects::nonNull);
	}

	/** Aggiunge il balletto nel primo posto libero, o lo toglie; false se non c'è posto. */
	public boolean toggle(Emote e) {
		int at = Arrays.asList(wheel).indexOf(e);
		if (at < 0) {
			at = Arrays.asList(wheel).indexOf(null);
			if (at < 0 || !isUnlocked(e)) {
				return false;
			}
			wheel[at] = e;
		} else {
			wheel[at] = null;
		}
		save();
		return true;
	}

	/** Mette in ruota un regalo appena ricevuto: se è piena prende l'ultimo posto. */
	public void putInWheel(Emote e) {
		if (isUnlocked(e) && !inWheel(e) && !toggle(e)) {
			wheel[WHEEL - 1] = e;
			save();
		}
	}
}
