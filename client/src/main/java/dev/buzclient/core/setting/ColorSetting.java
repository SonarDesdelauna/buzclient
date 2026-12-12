package dev.buzclient.core.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.Locale;

/** Colore ARGB, salvato in config come stringa esadecimale {@code #AARRGGBB}. */
public final class ColorSetting extends Setting<Integer> {
	public ColorSetting(String id, String nameKey, int defaultArgb) {
		super(id, nameKey, defaultArgb);
	}

	public int argb() {
		return value;
	}

	public static String toHex(int argb) {
		return String.format(Locale.ROOT, "#%08X", argb);
	}

	/** Accetta {@code #RRGGBB} (alpha = FF) o {@code #AARRGGBB}. Restituisce {@code null} se non valido. */
	public static Integer parseHex(String s) {
		if (s == null) {
			return null;
		}
		String h = s.startsWith("#") ? s.substring(1) : s;
		try {
			if (h.length() == 6) {
				return 0xFF000000 | Integer.parseUnsignedInt(h, 16);
			}
			if (h.length() == 8) {
				return Integer.parseUnsignedInt(h, 16);
			}
		} catch (NumberFormatException ignored) {
			// valore non valido: gestito sotto
		}
		return null;
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(toHex(value));
	}

	@Override
	public void fromJson(JsonElement json) {
		if (json != null && json.isJsonPrimitive()) {
			Integer parsed = parseHex(json.getAsString());
			if (parsed != null) {
				set(parsed);
			}
		}
	}
}
