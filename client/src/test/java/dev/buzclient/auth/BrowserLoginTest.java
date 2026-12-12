package dev.buzclient.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

class BrowserLoginTest {
	private static CompletableFuture<HttpResponse<String>> ask(BrowserLogin login, String target) {
		return HttpClient.newHttpClient().sendAsync(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + login.port() + target)).build(),
				HttpResponse.BodyHandlers.ofString());
	}

	@Test
	void receivesTheCodeAndIgnoresStrangers() throws Exception {
		try (BrowserLogin login = new BrowserLogin()) {
			CompletableFuture<HttpResponse<String>> last = ask(login, "/favicon.ico").thenCompose(icon -> {
				assertEquals(404, icon.statusCode());
				return ask(login, "/?code=falso&state=altro");
			}).thenCompose(fake -> {
				assertEquals(404, fake.statusCode());
				return ask(login, "/?code=M.C5%21a%2Ab&state=" + login.state());
			});
			assertEquals("M.C5!a*b", login.await(last::isCompletedExceptionally));
			assertTrue(last.get().body().contains("Fatto!"));
		}
	}

	@Test
	void cancelAndRefusal() throws Exception {
		try (BrowserLogin login = new BrowserLogin()) {
			assertNull(login.await(() -> true));
			var answer = ask(login, "/?error=access_denied&state=" + login.state());
			var e = assertThrows(MicrosoftAuth.AuthException.class, () -> login.await(() -> false));
			assertEquals("buzclient.auth.error.declined", e.translationKey());
			answer.get();
		}
	}

	@Test
	void pageUsesPkceAndLocalAddress() throws Exception {
		// esempio dell'RFC 7636
		assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", BrowserLogin.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"));
		try (BrowserLogin login = new BrowserLogin()) {
			String url = login.page("https://example.com/authorize", "id", "A b").toString();
			assertTrue(url.contains("redirect_uri=http%3A%2F%2Flocalhost%3A" + login.port() + "&scope=A%20b&"));
			assertFalse(url.contains(login.verifier()));
		}
	}
}
