package dev.buzclient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.NarratorStatus;
import net.minecraft.sounds.SoundSource;

/**
 * Impostazioni di Minecraft applicate <b>una sola volta</b>, al primo avvio con BuzClient:
 * narratore spento, musica a 0%, niente schermata di benvenuto sull'accessibilità.
 * Dopo, se l'utente le cambia, le sue scelte vengono rispettate.
 */
public final class FirstRunDefaults {
	private static final String MARKER = ".defaults-applied";

	private FirstRunDefaults() {
	}

	public static void apply(Minecraft mc, Path configDir) {
		Path marker = configDir.resolve(MARKER);
		if (Files.exists(marker)) {
			return;
		}
		mc.options.narrator().set(NarratorStatus.OFF);
		mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0.0);
		mc.options.onboardAccessibility = false;
		mc.options.save();
		try {
			Files.createDirectories(configDir);
			Files.writeString(marker, "Impostazioni iniziali di BuzClient applicate (narratore OFF, musica 0%).\n");
		} catch (IOException e) {
			BuzClient.LOG.warn("[BuzClient] Impossibile salvare il marcatore del primo avvio", e);
		}
		BuzClient.LOG.info("[BuzClient] Primo avvio: narratore disattivato e musica a 0%");
	}
}
