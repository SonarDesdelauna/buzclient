package dev.buzclient.core.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.buzclient.core.hud.HudModule;
import dev.buzclient.core.module.Module;
import dev.buzclient.core.module.ModuleManager;
import dev.buzclient.core.setting.Setting;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Salva e carica lo stato dei moduli in profili JSON ({@code config/buzclient/profile_<nome>.json}).
 * <ul>
 *   <li>Salvataggio automatico con debounce: 1 s dopo l'ultima modifica, più un salvataggio alla chiusura.</li>
 *   <li>Scrittura atomica (file temporaneo + rename): un crash durante il salvataggio non corrompe la config.</li>
 *   <li>Campo {@code configVersion} con migrazioni per le versioni future.</li>
 *   <li>Import/export di un profilo come stringa base64 da condividere.</li>
 * </ul>
 */
public final class ConfigManager {
	public static final int CONFIG_VERSION = 1;
	public static final String DEFAULT_PROFILE = "default";
	private static final Pattern PROFILE_NAME = Pattern.compile("[A-Za-z0-9_-]{1,32}");
	private static final String EXPORT_PREFIX = "BUZ1:";
	private static final Logger LOG = LoggerFactory.getLogger("BuzClient/Config");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	private final Path dir;
	private final ModuleManager modules;
	private final long debounceMs;
	private final ScheduledExecutorService scheduler;
	private ScheduledFuture<?> pendingSave;
	private String activeProfile = DEFAULT_PROFILE;

	public ConfigManager(Path dir, ModuleManager modules) {
		this(dir, modules, 1000);
	}

	ConfigManager(Path dir, ModuleManager modules, long debounceMs) {
		this.dir = dir;
		this.modules = modules;
		this.debounceMs = debounceMs;
		this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
			Thread t = new Thread(r, "BuzClient-Config");
			t.setDaemon(true);
			return t;
		});
	}

	public String activeProfile() {
		return activeProfile;
	}

	public Path profilePath(String profile) {
		return dir.resolve("profile_" + profile + ".json");
	}

	public static boolean isValidProfileName(String name) {
		return name != null && PROFILE_NAME.matcher(name).matches();
	}

	/** Elenco dei profili presenti su disco (almeno il profilo attivo). */
	public List<String> listProfiles() {
		List<String> out = new ArrayList<>();
		if (Files.isDirectory(dir)) {
			try (Stream<Path> files = Files.list(dir)) {
				files.map(p -> p.getFileName().toString())
						.filter(n -> n.startsWith("profile_") && n.endsWith(".json"))
						.map(n -> n.substring("profile_".length(), n.length() - ".json".length()))
						.filter(ConfigManager::isValidProfileName)
						.sorted()
						.forEach(out::add);
			} catch (IOException e) {
				LOG.warn("[BuzClient] Impossibile elencare i profili", e);
			}
		}
		if (!out.contains(activeProfile)) {
			out.add(activeProfile);
		}
		return out;
	}

	// ------------------------------------------------------------------ caricamento

	/** Carica il profilo indicato. Se non esiste, applica i valori di default e lo crea. */
	public void load(String profile) {
		if (!isValidProfileName(profile)) {
			throw new IllegalArgumentException("nome profilo non valido: " + profile);
		}
		activeProfile = profile;
		Path file = profilePath(profile);
		applyDefaults();
		if (!Files.exists(file)) {
			LOG.info("[BuzClient] Profilo '{}' non trovato: creo i valori di default", profile);
			saveNow();
			return;
		}
		try {
			JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
			apply(migrate(root));
			LOG.info("[BuzClient] Profilo '{}' caricato", profile);
		} catch (IOException | RuntimeException e) {
			Path backup = file.resolveSibling(file.getFileName() + ".corrupt");
			LOG.error("[BuzClient] Config danneggiata, salvo una copia in {} e uso i default", backup, e);
			try {
				Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
				// nulla da fare: il default è già applicato
			}
			saveNow();
		}
	}

	/** Cambia profilo salvando prima quello corrente. */
	public void switchProfile(String profile) {
		saveNow();
		load(profile);
	}

	/**
	 * Elimina un profilo dal disco. Il profilo predefinito non si può eliminare; se si elimina quello attivo
	 * si torna al predefinito.
	 */
	public void deleteProfile(String profile) {
		if (!isValidProfileName(profile) || DEFAULT_PROFILE.equals(profile)) {
			throw new IllegalArgumentException("impossibile eliminare il profilo: " + profile);
		}
		if (profile.equals(activeProfile)) {
			load(DEFAULT_PROFILE);
		}
		try {
			Files.deleteIfExists(profilePath(profile));
		} catch (IOException e) {
			LOG.error("[BuzClient] Impossibile eliminare il profilo {}", profile, e);
		}
	}

	/** Salva lo stato attuale in un nuovo profilo e lo rende attivo (copia del profilo corrente). */
	public void saveAsNewProfile(String profile) {
		if (!isValidProfileName(profile)) {
			throw new IllegalArgumentException("nome profilo non valido: " + profile);
		}
		saveNow();
		activeProfile = profile;
		saveNow();
	}

	/** Primo nome libero del tipo "profilo2", "profilo3"... */
	public String nextProfileName(String base) {
		List<String> existing = listProfiles();
		for (int i = 2; ; i++) {
			String candidate = base + i;
			if (!existing.contains(candidate)) {
				return candidate;
			}
		}
	}

	private void applyDefaults() {
		for (Module m : modules.all()) {
			m.setEnabled(m.isEnabledByDefault());
			m.setToggleKey(Module.NO_KEY);
			for (Setting<?> s : m.settings()) {
				s.reset();
			}
		}
	}

	/** Aggiorna il JSON alle strutture della versione corrente. */
	static JsonObject migrate(JsonObject root) {
		int version = root.has("configVersion") ? root.get("configVersion").getAsInt() : 0;
		if (version > CONFIG_VERSION) {
			LOG.warn("[BuzClient] Config creata da una versione più recente ({}): campi sconosciuti ignorati", version);
		}
		// v0 -> v1: le prime build salvavano i moduli direttamente nella radice
		if (version < 1 && !root.has("modules")) {
			JsonObject wrapped = new JsonObject();
			wrapped.add("modules", root.deepCopy());
			root = wrapped;
		}
		root.addProperty("configVersion", CONFIG_VERSION);
		return root;
	}

	private void apply(JsonObject root) {
		JsonObject mods = root.has("modules") && root.get("modules").isJsonObject() ? root.getAsJsonObject("modules") : new JsonObject();
		for (Module m : modules.all()) {
			JsonElement el = mods.get(m.id());
			if (el == null || !el.isJsonObject()) {
				continue;
			}
			JsonObject o = el.getAsJsonObject();
			if (o.has("enabled") && o.get("enabled").isJsonPrimitive()) {
				m.setEnabled(o.get("enabled").getAsBoolean());
			}
			if (o.has("key") && o.get("key").isJsonPrimitive()) {
				m.setToggleKey(o.get("key").getAsInt());
			}
			if (o.has("settings") && o.get("settings").isJsonObject()) {
				JsonObject settings = o.getAsJsonObject("settings");
				for (Setting<?> s : m.settings()) {
					s.fromJson(settings.get(s.id()));
				}
			}
			if (m instanceof HudModule hud && o.has("position") && o.get("position").isJsonObject()) {
				hud.position().fromJson(o.getAsJsonObject("position"));
			}
		}
	}

	// ------------------------------------------------------------------ salvataggio

	public JsonObject toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("configVersion", CONFIG_VERSION);
		JsonObject mods = new JsonObject();
		for (Module m : modules.all()) {
			JsonObject o = new JsonObject();
			o.addProperty("enabled", m.isEnabled());
			o.addProperty("key", m.toggleKey());
			JsonObject settings = new JsonObject();
			for (Setting<?> s : m.settings()) {
				settings.add(s.id(), s.toJson());
			}
			o.add("settings", settings);
			if (m instanceof HudModule hud) {
				o.add("position", hud.position().toJson());
			}
			mods.add(m.id(), o);
		}
		root.add("modules", mods);
		return root;
	}

	/** Programma un salvataggio fra {@code debounceMs}; chiamate ravvicinate ne producono uno solo. */
	public synchronized void scheduleSave() {
		if (pendingSave != null) {
			pendingSave.cancel(false);
		}
		pendingSave = scheduler.schedule(this::saveNow, debounceMs, TimeUnit.MILLISECONDS);
	}

	/** Salva subito il profilo attivo con scrittura atomica. */
	public synchronized void saveNow() {
		if (pendingSave != null) {
			pendingSave.cancel(false);
			pendingSave = null;
		}
		String json = GSON.toJson(toJson());
		Path file = profilePath(activeProfile);
		try {
			Files.createDirectories(dir);
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, json, StandardCharsets.UTF_8);
			try {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			LOG.error("[BuzClient] Impossibile salvare la config in {}", file, e);
		}
	}

	/** Salva e ferma il thread di salvataggio (alla chiusura del gioco). */
	public void shutdown() {
		saveNow();
		scheduler.shutdown();
	}

	// ------------------------------------------------------------------ condivisione

	/** Esporta il profilo corrente come stringa compatta da incollare in chat o su Discord. */
	public String exportProfile() {
		String json = new Gson().toJson(toJson());
		return EXPORT_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
	}

	/** Importa una stringa creata da {@link #exportProfile()} nel profilo corrente. */
	public void importProfile(String data) {
		if (data == null || !data.startsWith(EXPORT_PREFIX)) {
			throw new IllegalArgumentException("stringa profilo non valida");
		}
		String json = new String(Base64.getUrlDecoder().decode(data.substring(EXPORT_PREFIX.length()).trim()), StandardCharsets.UTF_8);
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		applyDefaults();
		apply(migrate(root));
		saveNow();
	}
}
