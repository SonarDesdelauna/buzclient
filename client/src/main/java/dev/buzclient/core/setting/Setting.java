package dev.buzclient.core.setting;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Impostazione configurabile di un modulo. L'{@code id} è stabile e viene usato come chiave nella config,
 * la {@code nameKey} è la chiave di traduzione mostrata nella GUI.
 */
public abstract class Setting<T> {
	private final String id;
	private final String nameKey;
	private T defaultValue;
	private final List<Consumer<T>> listeners = new ArrayList<>();
	protected T value;

	protected Setting(String id, String nameKey, T defaultValue) {
		this.id = id;
		this.nameKey = nameKey;
		this.defaultValue = defaultValue;
		this.value = defaultValue;
	}

	public String id() {
		return id;
	}

	public String nameKey() {
		return nameKey;
	}

	public T get() {
		return value;
	}

	public T defaultValue() {
		return defaultValue;
	}

	/** Imposta il valore (normalizzato da {@link #sanitize}) e notifica i listener se è cambiato. */
	public void set(T newValue) {
		T clean = sanitize(newValue);
		if (!clean.equals(value)) {
			value = clean;
			for (Consumer<T> l : listeners) {
				l.accept(clean);
			}
		}
	}

	/**
	 * Cambia il valore predefinito. Solo per i costruttori dei moduli (prima che la config venga caricata),
	 * per esempio quando un modulo HUD vuole uno sfondo diverso da quello comune.
	 */
	public void changeDefault(T newDefault) {
		defaultValue = sanitize(newDefault);
		value = defaultValue;
	}

	public void reset() {
		set(defaultValue);
	}

	public Setting<T> onChange(Consumer<T> listener) {
		listeners.add(listener);
		return this;
	}

	/** Riporta un valore nel dominio valido (es. clamp di uno slider). */
	protected T sanitize(T v) {
		return v == null ? defaultValue : v;
	}

	public abstract JsonElement toJson();

	/** Carica il valore dal JSON; valori non validi lasciano il default. */
	public abstract void fromJson(JsonElement json);
}
