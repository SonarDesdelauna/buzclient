package dev.buzclient.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Account Microsoft salvato.
 *
 * @param uuid             UUID del profilo Minecraft
 * @param name             nome del giocatore
 * @param refreshToken     refresh token Microsoft (cifrato su disco)
 * @param minecraftToken   token di accesso ai servizi Minecraft
 * @param minecraftExpires scadenza del token Minecraft
 * @param loginAt          momento del login con email/password: dopo {@link #SESSION_LENGTH} serve un nuovo login
 */
public record Account(UUID uuid, String name, String refreshToken, String minecraftToken, Instant minecraftExpires, Instant loginAt) {
	/** Dopo 30 giorni dal login l'account viene scollegato e bisogna rifare l'accesso. */
	public static final Duration SESSION_LENGTH = Duration.ofDays(30);

	public Instant sessionExpires() {
		return loginAt.plus(SESSION_LENGTH);
	}

	public boolean sessionExpired(Instant now) {
		return !now.isBefore(sessionExpires());
	}

	/** Il token Minecraft dura ~24 ore: lo rinnoviamo se manca meno di 10 minuti. */
	public boolean minecraftTokenValid(Instant now) {
		return minecraftToken != null && now.isBefore(minecraftExpires.minus(Duration.ofMinutes(10)));
	}

	public long daysLeft(Instant now) {
		return Math.max(0, Duration.between(now, sessionExpires()).toDays());
	}

	/** Copia con token aggiornati: la data di login resta la stessa, quindi il limite dei 30 giorni non si sposta. */
	public Account withTokens(String newRefresh, String newMcToken, Instant newExpiry, String newName) {
		return new Account(uuid, newName, newRefresh, newMcToken, newExpiry, loginAt);
	}
}
