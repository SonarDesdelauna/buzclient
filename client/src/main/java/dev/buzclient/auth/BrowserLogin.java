package dev.buzclient.auth;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Accesso nel browser: si apre la pagina di Microsoft e la risposta torna su una porta raggiungibile solo da questo PC
 * (come nel launcher, {@code installer/src/auth.rs}). PKCE e {@code state} la rendono inutile a chi non ha iniziato l'accesso.
 */
final class BrowserLogin implements AutoCloseable {
	static final Duration TIMEOUT = Duration.ofMinutes(15);
	private static final int MAX_REQUEST = 64 * 1024;

	private final ServerSocket server;
	private final String verifier = random();
	private final String state = random();

	BrowserLogin() throws IOException {
		server = new ServerSocket(0, 8, InetAddress.getByAddress(new byte[] {127, 0, 0, 1}));
		server.setSoTimeout(200);
	}

	private static String random() {
		byte[] b = new byte[32];
		new SecureRandom().nextBytes(b);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
	}

	int port() {
		return server.getLocalPort();
	}

	String redirect() {
		return "http://localhost:" + port();
	}

	String verifier() {
		return verifier;
	}

	String state() {
		return state;
	}

	static String challenge(String verifier) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	URI page(String authorizeUrl, String clientId, String scope) {
		return URI.create(authorizeUrl + "?client_id=" + encode(clientId) + "&response_type=code&redirect_uri=" + encode(redirect())
				+ "&scope=" + encode(scope) + "&state=" + state + "&code_challenge=" + challenge(verifier)
				+ "&code_challenge_method=S256&prompt=select_account");
	}

	private static String encode(String s) {
		return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
	}

	/** Codice da scambiare con i token, o {@code null} se l'utente ha annullato dal gioco. */
	String await(BooleanSupplier cancelled) throws IOException, MicrosoftAuth.AuthException {
		Instant end = Instant.now().plus(TIMEOUT);
		while (Instant.now().isBefore(end)) {
			if (cancelled.getAsBoolean()) {
				return null;
			}
			Socket accepted;
			try {
				accepted = server.accept();
			} catch (SocketTimeoutException e) {
				continue;
			}
			Map<String, String> answer = Map.of();
			try (Socket s = accepted) {
				s.setSoTimeout(2000);
				answer = parse(readTarget(s));
				// richieste estranee (icona del sito, altri programmi) non hanno il nostro state
				if (!state.equals(answer.get("state"))) {
					answer = Map.of();
				}
				reply(s, answer);
			} catch (IOException e) {
				// una connessione interrotta non ferma l'accesso; se il codice era già arrivato vale lo stesso
			}
			if (answer.containsKey("code")) {
				return answer.get("code");
			}
			if (answer.containsKey("error")) {
				String error = answer.get("error");
				throw new MicrosoftAuth.AuthException("access_denied".equals(error) ? "buzclient.auth.error.declined" : "buzclient.auth.error.generic", error);
			}
		}
		throw new MicrosoftAuth.AuthException("buzclient.auth.error.expired", "timeout");
	}

	private static String readTarget(Socket s) throws IOException {
		ByteArrayOutputStream data = new ByteArrayOutputStream();
		byte[] buf = new byte[4096];
		String text = "";
		int n;
		while (!text.contains("\r\n\r\n") && data.size() < MAX_REQUEST && (n = s.getInputStream().read(buf)) > 0) {
			data.write(buf, 0, n);
			text = data.toString(StandardCharsets.ISO_8859_1);
		}
		String[] parts = text.split(" ", 3);
		return parts.length == 3 && parts[0].equals("GET") ? parts[1] : "";
	}

	static Map<String, String> parse(String target) {
		Map<String, String> out = new HashMap<>();
		if (target.startsWith("/?")) {
			for (String pair : target.substring(2).split("&")) {
				int i = pair.indexOf('=');
				if (i > 0) {
					try {
						out.putIfAbsent(pair.substring(0, i), URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8));
					} catch (IllegalArgumentException e) {
						return Map.of();
					}
				}
			}
		}
		return out;
	}

	private static void reply(Socket s, Map<String, String> answer) throws IOException {
		boolean ours = !answer.isEmpty();
		String text = !ours ? "" : answer.containsKey("code")
				? "<h1>Fatto! / Done!</h1><p>Puoi chiudere questa pagina e tornare al gioco.<br>You can close this page and go back to the game.</p>"
				: "<h1>Accesso annullato / Sign-in cancelled</h1><p>Torna al gioco per riprovare.<br>Go back to the game to try again.</p>";
		byte[] body = ("<!doctype html><meta charset=utf-8><title>BuzClient</title><style>body{background:#14161e;color:#fff;"
				+ "font-family:sans-serif;text-align:center;padding-top:20vh}h1{color:#ffb020}</style>" + text).getBytes(StandardCharsets.UTF_8);
		String head = "HTTP/1.1 " + (ours ? "200 OK" : "404 Not Found") + "\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "
				+ body.length + "\r\nConnection: close\r\n\r\n";
		s.getOutputStream().write(head.getBytes(StandardCharsets.US_ASCII));
		s.getOutputStream().write(body);
		s.getOutputStream().flush();
	}

	@Override
	public void close() throws IOException {
		server.close();
	}
}
