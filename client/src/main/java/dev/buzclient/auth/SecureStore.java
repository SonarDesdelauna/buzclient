package dev.buzclient.auth;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Cifra i dati sensibili (token) prima di salvarli su disco.
 * <p>
 * Su Windows usa DPAPI ({@code CryptProtectData}) tramite JNA, già incluso in Minecraft: i dati sono legati
 * all'utente di Windows e non si possono decifrare copiandoli su un altro PC o un altro account.
 * Sugli altri sistemi i dati restano solo codificati: l'interfaccia lo segnala come meno sicuro.
 */
public final class SecureStore {
	private static final Logger LOG = LoggerFactory.getLogger("BuzClient/SecureStore");
	private static final String DPAPI_PREFIX = "dpapi:";
	private static final String PLAIN_PREFIX = "plain:";

	private SecureStore() {
	}

	public static boolean isStrong() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
	}

	public static String protect(String secret) {
		if (secret == null) {
			return null;
		}
		byte[] data = secret.getBytes(StandardCharsets.UTF_8);
		if (isStrong()) {
			try {
				byte[] enc = com.sun.jna.platform.win32.Crypt32Util.cryptProtectData(data);
				return DPAPI_PREFIX + Base64.getEncoder().encodeToString(enc);
			} catch (Throwable t) {
				LOG.error("[BuzClient] DPAPI non disponibile, token non salvato", t);
				return null;
			}
		}
		return PLAIN_PREFIX + Base64.getEncoder().encodeToString(data);
	}

	public static String unprotect(String stored) {
		if (stored == null) {
			return null;
		}
		try {
			if (stored.startsWith(DPAPI_PREFIX)) {
				byte[] enc = Base64.getDecoder().decode(stored.substring(DPAPI_PREFIX.length()));
				return new String(com.sun.jna.platform.win32.Crypt32Util.cryptUnprotectData(enc), StandardCharsets.UTF_8);
			}
			if (stored.startsWith(PLAIN_PREFIX)) {
				return new String(Base64.getDecoder().decode(stored.substring(PLAIN_PREFIX.length())), StandardCharsets.UTF_8);
			}
		} catch (Throwable t) {
			LOG.warn("[BuzClient] Impossibile decifrare un token salvato (creato su un altro PC o utente?)");
		}
		return null;
	}
}
