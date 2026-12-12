package dev.buzclient.core.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** Tasto della tastiera (codice di InputConstants), o {@link #NONE}. */
public final class KeySetting extends Setting<Integer> {
	public static final int NONE = -1;

	public KeySetting(String id, String nameKey, int defaultKey) {
		super(id, nameKey, defaultKey);
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(value);
	}

	@Override
	public void fromJson(JsonElement json) {
		if (json != null && json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber()) {
			set(json.getAsInt());
		}
	}
}
