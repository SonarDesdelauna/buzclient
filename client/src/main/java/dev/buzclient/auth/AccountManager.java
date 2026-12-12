package dev.buzclient.auth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Account Microsoft salvati da BuzClient.
 * <ul>
 *   <li>File {@code config/buzclient/accounts.json}; i token sono cifrati con DPAPI (vedi {@link SecureStore}).</li>
 *   <li>Ogni account resta collegato per <b>30 giorni</b> dal login: poi viene rimosso e bisogna rifare l'accesso.
 *       Nel frattempo i token si rinnovano da soli senza chiedere nulla.</li>
 *   <li>Il client ID dell'app Azure è incorporato e si può sostituire in {@code config/buzclient/auth.json}.</li>
 * </ul>
 */
public final class AccountManager {
	private static final Logger LOG = LoggerFactory.getLogger("BuzClient/Accounts");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private final Path file;
	private final Path authConfig;
	private final Executor mainThread;
	private final List<Account> accounts = new ArrayList<>();
	private final List<String> expiredNames = new ArrayList<>();
	private UUID active;
	/** App "BuzClient" registrata su Microsoft Entra. Non è un segreto; {@code auth.json} può sostituirlo. */
	private static final String DEFAULT_CLIENT_ID = "f2635b45-26f9-4ac7-9e21-8e60245f0f9b";

	private String clientId = DEFAULT_CLIENT_ID;
	private volatile String status = "";
	private volatile boolean warning;
	private volatile boolean busy;

	public AccountManager(Path dir, Executor mainThread) {
		this.file = dir.resolve("accounts.json");
		this.authConfig = dir.resolve("auth.json");
		this.mainThread = mainThread;
	}

	// ------------------------------------------------------------------ persistenza

	public synchronized void load() {
		loadClientId();
		accounts.clear();
		expiredNames.clear();
		active = null;
		if (Files.exists(file)) {
			try {
				JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
				if (root.has("active") && !root.get("active").isJsonNull()) {
					active = UUID.fromString(root.get("active").getAsString());
				}
				for (var el : root.getAsJsonArray("accounts")) {
					JsonObject o = el.getAsJsonObject();
					Account a = new Account(UUID.fromString(o.get("uuid").getAsString()), o.get("name").getAsString(),
							SecureStore.unprotect(o.get("refresh").getAsString()),
							o.has("mc") ? SecureStore.unprotect(o.get("mc").getAsString()) : null,
							Instant.ofEpochMilli(o.get("mcExpires").getAsLong()),
							Instant.ofEpochMilli(o.get("loginAt").getAsLong()));
					accounts.add(a);
				}
			} catch (IOException | RuntimeException e) {
				LOG.error("[BuzClient] accounts.json illeggibile, lo ignoro", e);
			}
		}
		purgeExpired(Instant.now());
	}

	/** Rimuove gli account oltre i 30 giorni o con token non decifrabili. Restituisce quanti ne ha rimossi. */
	synchronized int purgeExpired(Instant now) {
		int before = accounts.size();
		accounts.removeIf(a -> {
			boolean gone = a.sessionExpired(now) || a.refreshToken() == null;
			if (gone) {
				expiredNames.add(a.name());
				LOG.info("[BuzClient] Sessione di {} scaduta: serve un nuovo login", a.name());
			}
			return gone;
		});
		if (active != null && accounts.stream().noneMatch(a -> a.uuid().equals(active))) {
			active = null;
		}
		if (accounts.size() != before) {
			save();
		}
		return before - accounts.size();
	}

	private void loadClientId() {
		try {
			if (!Files.exists(authConfig)) {
				JsonObject o = new JsonObject();
				o.addProperty("_info", "Inserisci il client ID della tua app Azure approvata per l'API Minecraft. Vedi docs/ACCOUNT.md");
				o.addProperty("clientId", "");
				Files.createDirectories(authConfig.getParent());
				Files.writeString(authConfig, GSON.toJson(o), StandardCharsets.UTF_8);
			}
			JsonObject o = JsonParser.parseString(Files.readString(authConfig, StandardCharsets.UTF_8)).getAsJsonObject();
			String own = o.has("clientId") ? o.get("clientId").getAsString().trim() : "";
			clientId = own.isEmpty() ? DEFAULT_CLIENT_ID : own;
		} catch (IOException | RuntimeException e) {
			LOG.warn("[BuzClient] auth.json illeggibile", e);
			clientId = DEFAULT_CLIENT_ID;
		}
	}

	public synchronized void save() {
		JsonObject root = new JsonObject();
		root.addProperty("version", 1);
		root.addProperty("active", active == null ? null : active.toString());
		JsonArray list = new JsonArray();
		for (Account a : accounts) {
			JsonObject o = new JsonObject();
			o.addProperty("uuid", a.uuid().toString());
			o.addProperty("name", a.name());
			o.addProperty("refresh", SecureStore.protect(a.refreshToken()));
			if (a.minecraftToken() != null) {
				o.addProperty("mc", SecureStore.protect(a.minecraftToken()));
			}
			o.addProperty("mcExpires", a.minecraftExpires().toEpochMilli());
			o.addProperty("loginAt", a.loginAt().toEpochMilli());
			list.add(o);
		}
		root.add("accounts", list);
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling("accounts.json.tmp");
			Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			LOG.error("[BuzClient] Impossibile salvare gli account", e);
		}
	}

	// ------------------------------------------------------------------ stato

	public synchronized List<Account> accounts() {
		return List.copyOf(accounts);
	}

	public synchronized UUID activeId() {
		return active;
	}

	public boolean hasClientId() {
		return !clientId.isEmpty();
	}

	public boolean busy() {
		return busy;
	}

	/** Riga sotto il nome nella schermata principale. */
	public String statusLine() {
		if (!status.isEmpty()) {
			return status;
		}
		synchronized (this) {
			if (!expiredNames.isEmpty()) {
				return Component.translatable("buzclient.account.expired", expiredNames.getFirst()).getString();
			}
			for (Account a : accounts) {
				if (a.uuid().equals(active)) {
					return Component.translatable("buzclient.account.days_left", a.daysLeft(Instant.now())).getString();
				}
			}
		}
		return Component.translatable("buzclient.account.launcher").getString();
	}

	public boolean isWarning() {
		synchronized (this) {
			return warning || !expiredNames.isEmpty();
		}
	}

	private void setStatus(String key, boolean warn, Object... args) {
		status = key == null ? "" : Component.translatable(key, args).getString();
		warning = warn;
	}

	// ------------------------------------------------------------------ azioni

	/** All'avvio: se c'è un account attivo salvato lo rinnova (se serve) e lo applica. */
	public void restoreActiveOnStartup() {
		Account a;
		synchronized (this) {
			a = accounts.stream().filter(x -> x.uuid().equals(active)).findFirst().orElse(null);
		}
		if (a != null) {
			activate(a, err -> { });
		}
	}

	/** Rinnova i token se necessario e applica l'account alla sessione di gioco. */
	public void activate(Account account, Consumer<String> onError) {
		if (!hasClientId()) {
			onError.accept("buzclient.auth.error.no_client_id");
			return;
		}
		busy = true;
		setStatus("buzclient.account.connecting", false);
		AtomicBoolean offline = new AtomicBoolean();
		CompletableFuture.supplyAsync(() -> {
			try {
				return ensureFresh(account);
			} catch (MicrosoftAuth.AuthException e) {
				if (canPlayOffline(account, e, Instant.now())) {
					offline.set(true);
					return account;
				}
				throw new RuntimeException(e);
			}
		}).whenCompleteAsync((fresh, err) -> {
			busy = false;
			if (err != null) {
				Throwable cause = err.getCause() != null && err.getCause().getCause() instanceof MicrosoftAuth.AuthException ae ? ae : err;
				String key = cause instanceof MicrosoftAuth.AuthException ae ? ae.translationKey() : "buzclient.auth.error.generic";
				LOG.warn("[BuzClient] Attivazione account fallita: {}", cause.getMessage());
				setStatus(key, true);
				onError.accept(key);
				return;
			}
			try {
				SessionSwitcher.apply(fresh.name(), fresh.uuid(), fresh.minecraftToken());
				synchronized (this) {
					active = fresh.uuid();
					save();
				}
				setStatus(offline.get() ? "buzclient.account.offline" : null, false);
			} catch (RuntimeException e) {
				setStatus("buzclient.auth.error.in_world", true);
				onError.accept("buzclient.auth.error.in_world");
			}
		}, mainThread);
	}

	/** Senza internet si usa l'account salvato (ci arriva solo chi ha fatto l'accesso e possiede il gioco), entro i 30 giorni. */
	static boolean canPlayOffline(Account a, MicrosoftAuth.AuthException e, Instant now) {
		return "buzclient.auth.error.network".equals(e.translationKey()) && a.minecraftToken() != null && !a.sessionExpired(now);
	}

	private Account ensureFresh(Account a) throws MicrosoftAuth.AuthException {
		if (a.minecraftTokenValid(Instant.now())) {
			return a;
		}
		MicrosoftAuth auth = new MicrosoftAuth(clientId);
		MicrosoftAuth.MsTokens ms = auth.refresh(a.refreshToken());
		MicrosoftAuth.McSession s = auth.toMinecraft(ms);
		Account fresh = a.withTokens(s.refreshToken(), s.accessToken(), s.expiresAt(), s.name());
		synchronized (this) {
			accounts.replaceAll(x -> x.uuid().equals(a.uuid()) ? fresh : x);
			save();
		}
		return fresh;
	}

	/** Login completato nel browser: salva l'account (inizia il periodo di 30 giorni) e lo attiva. */
	public void addFromLogin(MicrosoftAuth.McSession s, Consumer<String> onError) {
		Account a = new Account(s.uuid(), s.name(), s.refreshToken(), s.accessToken(), s.expiresAt(), Instant.now());
		synchronized (this) {
			accounts.removeIf(x -> x.uuid().equals(a.uuid()));
			accounts.add(a);
			expiredNames.remove(a.name());
			save();
		}
		activate(a, onError);
	}

	public synchronized void remove(Account a) {
		accounts.removeIf(x -> x.uuid().equals(a.uuid()));
		if (a.uuid().equals(active)) {
			active = null;
		}
		save();
	}

	private net.minecraft.client.User launcherUser;

	/** Memorizza la sessione con cui il launcher ha avviato il gioco, per poterci tornare. */
	public void captureLauncherSession(net.minecraft.client.User user) {
		if (launcherUser == null) {
			launcherUser = user;
		}
	}

	public String launcherName() {
		return launcherUser == null ? "?" : launcherUser.getName();
	}

	/** Torna all'account con cui il launcher ha avviato il gioco. */
	public void useLauncherAccount() {
		if (launcherUser == null) {
			return;
		}
		SessionSwitcher.apply(launcherUser.getName(), launcherUser.getProfileId(), launcherUser.getAccessToken());
		synchronized (this) {
			active = null;
			save();
		}
		setStatus(null, false);
	}

	public synchronized void dismissExpiredNotice() {
		expiredNames.clear();
	}

	public MicrosoftAuth newAuth() {
		return new MicrosoftAuth(clientId);
	}
}
