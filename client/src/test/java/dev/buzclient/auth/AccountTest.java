package dev.buzclient.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AccountTest {
	private static final Instant T0 = Instant.parse("2026-11-01T10:00:00Z");

	private static Account account(Instant loginAt) {
		return new Account(UUID.randomUUID(), "Steve", "refresh", "mc", loginAt.plus(Duration.ofHours(24)), loginAt);
	}

	@Test
	void sessionLastsExactlyThirtyDays() {
		Account a = account(T0);
		assertFalse(a.sessionExpired(T0.plus(Duration.ofDays(29))));
		assertFalse(a.sessionExpired(T0.plus(Duration.ofDays(30)).minusSeconds(1)));
		assertTrue(a.sessionExpired(T0.plus(Duration.ofDays(30))));
		assertEquals(30, a.daysLeft(T0));
		assertEquals(0, a.daysLeft(T0.plus(Duration.ofDays(40))));
	}

	@Test
	void refreshingTokensDoesNotExtendTheThirtyDays() {
		Account a = account(T0);
		Account refreshed = a.withTokens("r2", "mc2", T0.plus(Duration.ofDays(20)), "Alex");
		assertEquals(T0, refreshed.loginAt());
		assertEquals(a.sessionExpires(), refreshed.sessionExpires());
		assertEquals("Alex", refreshed.name());
	}

	@Test
	void minecraftTokenNeedsRenewalTenMinutesBeforeExpiry() {
		Account a = account(T0);
		assertTrue(a.minecraftTokenValid(T0.plus(Duration.ofHours(23))));
		assertFalse(a.minecraftTokenValid(T0.plus(Duration.ofHours(24)).minus(Duration.ofMinutes(5))));
	}

	@Test
	void expiredAccountsArePurgedOnLoad(@TempDir Path dir) throws Exception {
		AccountManager am = new AccountManager(dir, Runnable::run);
		am.load();
		// simulazione: un account vecchio di 31 giorni e uno di ieri
		Files.writeString(dir.resolve("accounts.json"), """
				{"version":1,"active":"00000000-0000-0000-0000-000000000001","accounts":[
				{"uuid":"00000000-0000-0000-0000-000000000001","name":"Old","refresh":"plain:cg==","mcExpires":0,"loginAt":%d},
				{"uuid":"00000000-0000-0000-0000-000000000002","name":"New","refresh":"plain:cg==","mcExpires":0,"loginAt":%d}]}
				""".formatted(Instant.now().minus(Duration.ofDays(31)).toEpochMilli(), Instant.now().minus(Duration.ofDays(1)).toEpochMilli()));
		am.load();
		assertEquals(1, am.accounts().size());
		assertEquals("New", am.accounts().getFirst().name());
		assertNull(am.activeId(), "l'account attivo scaduto non deve restare attivo");
	}

	@Test
	void secureStoreRoundTrip() {
		String secret = "token-segreto-123";
		String stored = SecureStore.protect(secret);
		assertFalse(stored.contains(secret));
		assertEquals(secret, SecureStore.unprotect(stored));
		assertNull(SecureStore.unprotect("dpapi:AAAA"));
	}

	@Test
	void savedAccountPlaysOfflineUntilTheSessionEnds() {
		Account a = account(T0);
		var network = new MicrosoftAuth.AuthException("buzclient.auth.error.network", "");
		assertTrue(AccountManager.canPlayOffline(a, network, T0.plus(Duration.ofDays(5))));
		assertFalse(AccountManager.canPlayOffline(a, network, T0.plus(Duration.ofDays(30))));
		assertFalse(AccountManager.canPlayOffline(a, new MicrosoftAuth.AuthException("buzclient.auth.error.no_game", ""), T0));
		assertFalse(AccountManager.canPlayOffline(a.withTokens("r", null, T0, "Steve"), network, T0));
	}

	@Test
	void parsesUndashedUuid() {
		assertEquals(UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5"), MicrosoftAuth.parseUndashed("069a79f444e94726a5befca90e38aaf5"));
		assertThrows(IllegalArgumentException.class, () -> MicrosoftAuth.parseUndashed("abc"));
	}
}
