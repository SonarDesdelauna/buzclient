package dev.buzclient.core.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.List;

/** Scelta fra un insieme fisso di opzioni (stringhe stabili, tradotte nella GUI). */
public final class ModeSetting extends Setting<String> {
	private final List<String> modes;

	public ModeSetting(String id, String nameKey, String defaultMode, List<String> modes) {
		super(id, nameKey, defaultMode);
		if (!modes.contains(defaultMode)) {
			throw new IllegalArgumentException("il default deve essere fra le modalità: " + id);
		}
		this.modes = List.copyOf(modes);
	}

	public List<String> modes() {
		return modes;
	}

	public void cycle() {
		int i = modes.indexOf(value);
		set(modes.get((i + 1) % modes.size()));
	}

	@Override
	protected String sanitize(String v) {
		return v != null && modes.contains(v) ? v : defaultValue();
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(value);
	}

	@Override
	public void fromJson(JsonElement json) {
		if (json != null && json.isJsonPrimitive() && modes.contains(json.getAsString())) {
			set(json.getAsString());
		}
	}
}
