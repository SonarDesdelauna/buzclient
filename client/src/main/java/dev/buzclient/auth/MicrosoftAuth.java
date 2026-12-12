package dev.buzclient.auth;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Login con account Microsoft nel browser:
 * <ol>
 *   <li>il client apre la pagina di accesso di Microsoft, dove l'utente entra con le proprie credenziali
 *       (BuzClient non vede mai email né password);</li>
 *   <li>la pagina riporta al client un codice usa e getta (vedi {@link BrowserLogin});</li>
 *   <li>il client lo cambia con i token Microsoft, e questi con Xbox Live → XSTS → servizi Minecraft;</li>
 *   <li>infine legge il profilo Minecraft (UUID e nome).</li>
 * </ol>
 * Serve il "client ID" di un'applicazione registrata su Azure e approvata da Mojang per l'API Minecraft.
 */
public final class MicrosoftAuth {
	private static final String OAUTH = "https://login.microsoftonline.com/consumers/oauth2/v2.0";
	private static final String SCOPE = "XboxLive.signin offline_access";
	private static final Duration TIMEOUT = Duration.ofSeconds(20);

	private final String clientId;
	private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

	public MicrosoftAuth(String clientId) {
		this.clientId = clientId;
	}

	/** Errore mostrabile all'utente (messaggio già tradotto tramite chiave). */
	public static final class AuthException extends Exception {
		private final String translationKey;

		public AuthException(String translationKey, String detail) {
			super(detail);
			this.translationKey = translationKey;
		}

		public String translationKey() {
			return translationKey;
		}
	}

	/** Token Microsoft ottenuti dal login o dal rinnovo. */
	public record MsTokens(String accessToken, String refreshToken) {
	}

	/** Risultato finale: sessione Minecraft pronta all'uso. */
	public record McSession(UUID uuid, String name, String accessToken, Instant expiresAt, String refreshToken) {
	}

	// ------------------------------------------------------------------ passo 1-2: Microsoft

	/**
	 * Accesso completo nel browser. {@code open} riceve la pagina da aprire.
	 * Restituisce {@code null} se l'utente ha annullato dal gioco.
	 */
	public MsTokens login(Consumer<URI> open, BooleanSupplier cancelled) throws AuthException {
		try (BrowserLogin login = new BrowserLogin()) {
			open.accept(login.page(OAUTH + "/authorize", clientId, SCOPE));
			String code = login.await(cancelled);
			if (code == null) {
				return null;
			}
			JsonObject o = postForm(OAUTH + "/token", Map.of(
					"grant_type", "authorization_code",
					"client_id", clientId,
					"code", code,
					"redirect_uri", login.redirect(),
					"code_verifier", login.verifier(),
					"scope", SCOPE));
			if (!o.has("access_token") || !o.has("refresh_token")) {
				throw new AuthException("buzclient.auth.error.generic", o.has("error") ? o.get("error").getAsString() : "risposta senza token");
			}
			return new MsTokens(o.get("access_token").getAsString(), o.get("refresh_token").getAsString());
		} catch (IOException e) {
			throw new AuthException("buzclient.auth.error.generic", e.toString());
		}
	}

	public MsTokens refresh(String refreshToken) throws AuthException {
		JsonObject o = postForm(OAUTH + "/token", Map.of(
				"grant_type", "refresh_token",
				"client_id", clientId,
				"refresh_token", refreshToken,
				"scope", SCOPE));
		if (!o.has("access_token")) {
			throw new AuthException("buzclient.auth.error.relogin", o.toString());
		}
		return new MsTokens(o.get("access_token").getAsString(),
				o.has("refresh_token") ? o.get("refresh_token").getAsString() : refreshToken);
	}

	// ------------------------------------------------------------------ passo 3-6: Xbox e Minecraft

	public McSession toMinecraft(MsTokens ms) throws AuthException {
		// Xbox Live
		JsonObject xblReq = new JsonObject();
		JsonObject props = new JsonObject();
		props.addProperty("AuthMethod", "RPS");
		props.addProperty("SiteName", "user.auth.xboxlive.com");
		props.addProperty("RpsTicket", "d=" + ms.accessToken());
		xblReq.add("Properties", props);
		xblReq.addProperty("RelyingParty", "http://auth.xboxlive.com");
		xblReq.addProperty("TokenType", "JWT");
		JsonObject xbl = postJson("https://user.auth.xboxlive.com/user/authenticate", xblReq, null);
		if (!xbl.has("Token")) {
			throw new AuthException("buzclient.auth.error.xbox", xbl.toString());
		}
		String xblToken = xbl.get("Token").getAsString();
		String uhs = xbl.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject().get("uhs").getAsString();

		// XSTS
		JsonObject xstsReq = new JsonObject();
		JsonObject xprops = new JsonObject();
		xprops.addProperty("SandboxId", "RETAIL");
		JsonArray tokens = new JsonArray();
		tokens.add(xblToken);
		xprops.add("UserTokens", tokens);
		xstsReq.add("Properties", xprops);
		xstsReq.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
		xstsReq.addProperty("TokenType", "JWT");
		JsonObject xsts = postJson("https://xsts.auth.xboxlive.com/xsts/authorize", xstsReq, null);
		if (!xsts.has("Token")) {
			long xerr = xsts.has("XErr") ? xsts.get("XErr").getAsLong() : 0;
			if (xerr == 2148916233L) {
				throw new AuthException("buzclient.auth.error.no_xbox", String.valueOf(xerr));
			}
			if (xerr == 2148916238L) {
				throw new AuthException("buzclient.auth.error.child", String.valueOf(xerr));
			}
			throw new AuthException("buzclient.auth.error.xbox", xsts.toString());
		}

		// servizi Minecraft
		JsonObject mcReq = new JsonObject();
		mcReq.addProperty("identityToken", "XBL3.0 x=" + uhs + ";" + xsts.get("Token").getAsString());
		JsonObject mc = postJson("https://api.minecraftservices.com/authentication/login_with_xbox", mcReq, null);
		if (!mc.has("access_token")) {
			// 403 "Invalid app registration": il client ID non è stato approvato da Mojang
			throw new AuthException("buzclient.auth.error.app_not_approved", mc.toString());
		}
		String mcToken = mc.get("access_token").getAsString();
		Instant expires = Instant.now().plusSeconds(mc.get("expires_in").getAsLong());

		// profilo
		HttpResponse<String> profileResp = send(HttpRequest.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile"))
				.timeout(TIMEOUT).header("Authorization", "Bearer " + mcToken).GET().build());
		if (profileResp.statusCode() == 404) {
			throw new AuthException("buzclient.auth.error.no_game", "404");
		}
		JsonObject profile = parse(profileResp.body());
		if (!profile.has("id")) {
			throw new AuthException("buzclient.auth.error.generic", profileResp.body());
		}
		return new McSession(parseUndashed(profile.get("id").getAsString()), profile.get("name").getAsString(),
				mcToken, expires, ms.refreshToken());
	}

	static UUID parseUndashed(String id) {
		String s = id.replace("-", "");
		if (s.length() != 32) {
			throw new IllegalArgumentException("UUID non valido: " + id);
		}
		return UUID.fromString(s.substring(0, 8) + "-" + s.substring(8, 12) + "-" + s.substring(12, 16) + "-"
				+ s.substring(16, 20) + "-" + s.substring(20));
	}

	// ------------------------------------------------------------------ HTTP

	private JsonObject postForm(String url, Map<String, String> form) throws AuthException {
		String body = form.entrySet().stream()
				.map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
				.collect(Collectors.joining("&"));
		return parse(send(HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT)
				.header("Content-Type", "application/x-www-form-urlencoded")
				.POST(HttpRequest.BodyPublishers.ofString(body)).build()).body());
	}

	private JsonObject postJson(String url, JsonObject json, String bearer) throws AuthException {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT)
				.header("Content-Type", "application/json").header("Accept", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json.toString()));
		if (bearer != null) {
			b.header("Authorization", "Bearer " + bearer);
		}
		return parse(send(b.build()).body());
	}

	private HttpResponse<String> send(HttpRequest req) throws AuthException {
		try {
			return http.send(req, HttpResponse.BodyHandlers.ofString());
		} catch (IOException e) {
			throw new AuthException("buzclient.auth.error.network", e.toString());
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new AuthException("buzclient.auth.error.network", "interrotto");
		}
	}

	private static JsonObject parse(String body) {
		try {
			var el = JsonParser.parseString(body == null || body.isBlank() ? "{}" : body);
			return el.isJsonObject() ? el.getAsJsonObject() : new JsonObject();
		} catch (RuntimeException e) {
			return new JsonObject();
		}
	}
}
