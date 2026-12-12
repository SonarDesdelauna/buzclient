package dev.buzclient.auth;

import com.mojang.authlib.exceptions.AuthenticationException;
import com.mojang.authlib.minecraft.UserApiService;
//? if >=26.1
import com.mojang.authlib.services.MinecraftServicesDiscoveryService;
import dev.buzclient.mixin.MinecraftAccessor;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sostituisce la sessione del gioco (utente, servizi, chiavi per la firma della chat) con un altro account,
 * replicando ciò che Minecraft fa all'avvio. Va usato solo fuori dai mondi (schermata principale).
 */
public final class SessionSwitcher {
	private static final Logger LOG = LoggerFactory.getLogger("BuzClient/Session");

	private SessionSwitcher() {
	}

	public static void apply(String name, UUID uuid, String accessToken) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) {
			throw new IllegalStateException("non si può cambiare account dentro un mondo");
		}
		MinecraftAccessor acc = (MinecraftAccessor) mc;
		User user = new User(name, uuid, accessToken, Optional.empty(), Optional.empty());
		UserApiService api;
		try {
			//? if >=26.1 {
			api = MinecraftServicesDiscoveryService.create(mc.getProxy(), true).createUserApiService(accessToken);
			//?} else
			/*api = new com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService(mc.getProxy()).createUserApiService(accessToken);*/
		} catch (RuntimeException e) {
			LOG.warn("[BuzClient] Servizi utente non disponibili, uso la modalità offline per chat/report", e);
			api = UserApiService.OFFLINE;
		}
		final UserApiService service = api;
		acc.buzclient$setUser(user);
		acc.buzclient$setUserApiService(service);
		acc.buzclient$setUserPropertiesFuture(CompletableFuture.supplyAsync(() -> {
			try {
				return service.fetchProperties();
			} catch (AuthenticationException e) {
				return UserApiService.OFFLINE_PROPERTIES;
			}
		}));
		acc.buzclient$setProfileFuture(CompletableFuture.supplyAsync(() -> mc.services().sessionService().fetchProfile(uuid, true)));
		acc.buzclient$setProfileKeyPairManager(ProfileKeyPairManager.create(service, user, mc.gameDirectory.toPath()));
		acc.buzclient$setReportingContext(ReportingContext.create(ReportEnvironment.local(), service));
		LOG.info("[BuzClient] Account attivo: {}", name);
	}
}
