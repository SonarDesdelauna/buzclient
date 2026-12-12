package dev.buzclient.legacy;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.language.I18n;

/** Testi di BuzClient: senza la Fabric API la 1.8.9 non carica i file di lingua delle mod, quindi li legge da sé. */
public final class Lang {
	private static final Map<String, Map<String, String>> FILES = new HashMap<>();

	private Lang() {
	}

	public static String get(String key, Object... args) {
		MinecraftClient mc = MinecraftClient.getInstance();
		String code = mc != null && mc.options != null && mc.options.language.toLowerCase(Locale.ROOT).startsWith("it") ? "it_IT" : "en_US";
		String text = FILES.computeIfAbsent(code, Lang::read).get(key);
		if (text == null) {
			return key.startsWith("buzclient.") ? key : I18n.translate(key, args);
		}
		return args.length == 0 ? text : String.format(text, args);
	}

	private static Map<String, String> read(String code) {
		Map<String, String> out = new HashMap<>();
		try (InputStream in = Lang.class.getResourceAsStream("/assets/buzclient/lang/" + code + ".lang")) {
			if (in != null) {
				BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
				for (String line; (line = r.readLine()) != null; ) {
					int eq = line.indexOf('=');
					if (eq > 0 && !line.startsWith("#")) {
						out.put(line.substring(0, eq), line.substring(eq + 1));
					}
				}
			}
		} catch (Exception e) {
			BuzLegacy.LOG.warn("[BuzClient] File di lingua {} illeggibile", code, e);
		}
		return out;
	}
}
