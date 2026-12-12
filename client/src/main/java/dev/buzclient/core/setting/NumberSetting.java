package dev.buzclient.core.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** Slider numerico con minimo, massimo e passo. */
public final class NumberSetting extends Setting<Double> {
	private final double min;
	private final double max;
	private final double step;

	public NumberSetting(String id, String nameKey, double defaultValue, double min, double max, double step) {
		super(id, nameKey, defaultValue);
		if (min > max || step < 0) {
			throw new IllegalArgumentException("range non valido per " + id);
		}
		this.min = min;
		this.max = max;
		this.step = step;
	}

	public double min() {
		return min;
	}

	public double max() {
		return max;
	}

	public double step() {
		return step;
	}

	public float getFloat() {
		return value.floatValue();
	}

	@Override
	protected Double sanitize(Double v) {
		if (v == null || v.isNaN()) {
			return defaultValue();
		}
		double d = Math.clamp(v, min, max);
		if (step > 0) {
			d = min + Math.round((d - min) / step) * step;
			d = Math.clamp(d, min, max);
			// evita 0.30000000000000004 nella config
			d = Math.round(d * 1e6) / 1e6;
		}
		return d;
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(value);
	}

	@Override
	public void fromJson(JsonElement json) {
		if (json != null && json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber()) {
			set(json.getAsDouble());
		}
	}
}
