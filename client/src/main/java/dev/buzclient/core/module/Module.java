package dev.buzclient.core.module;

import dev.buzclient.core.setting.Setting;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Classe base di ogni funzione di BuzClient.
 * <p>
 * L'{@code id} è stabile (minuscolo, {@code a-z0-9_}) ed è la chiave nella config: non va mai rinominato
 * dopo un rilascio. Le sottoclassi dichiarano le impostazioni nel costruttore con {@link #add(Setting)}.
 */
public abstract class Module {
	private static final Pattern ID = Pattern.compile("[a-z0-9_]+");
	public static final int NO_KEY = -1;

	private final String id;
	private final Category category;
	private final boolean enabledByDefault;
	private final List<Setting<?>> settings = new ArrayList<>();
	private boolean enabled;
	private int toggleKey = NO_KEY;
	private Runnable changeListener = () -> { };

	protected Module(String id, Category category, boolean enabledByDefault) {
		if (!ID.matcher(id).matches()) {
			throw new IllegalArgumentException("id modulo non valido: " + id);
		}
		this.id = id;
		this.category = category;
		this.enabledByDefault = enabledByDefault;
	}

	public final String id() {
		return id;
	}

	public final Category category() {
		return category;
	}

	public final String nameKey() {
		return "buzclient.module." + id;
	}

	public final String descriptionKey() {
		return nameKey() + ".desc";
	}

	public final boolean isEnabled() {
		return enabled;
	}

	public final boolean isEnabledByDefault() {
		return enabledByDefault;
	}

	/** Attiva o disattiva il modulo chiamando {@link #onEnable()} / {@link #onDisable()} solo se lo stato cambia. */
	public final void setEnabled(boolean value) {
		if (value == enabled) {
			return;
		}
		enabled = value;
		if (value) {
			onEnable();
		} else {
			onDisable();
		}
		changeListener.run();
	}

	public final void toggle() {
		setEnabled(!enabled);
	}

	/** Codice tasto (InputConstants) per attivare/disattivare il modulo, o {@link #NO_KEY}. */
	public final int toggleKey() {
		return toggleKey;
	}

	public final void setToggleKey(int key) {
		if (key != toggleKey) {
			toggleKey = key;
			changeListener.run();
		}
	}

	public final List<Setting<?>> settings() {
		return Collections.unmodifiableList(settings);
	}

	public final Setting<?> setting(String settingId) {
		for (Setting<?> s : settings) {
			if (s.id().equals(settingId)) {
				return s;
			}
		}
		return null;
	}

	protected final <S extends Setting<?>> S add(S setting) {
		if (setting(setting.id()) != null) {
			throw new IllegalStateException("impostazione duplicata " + setting.id() + " in " + id);
		}
		settings.add(setting);
		setting.onChange(v -> changeListener.run());
		return setting;
	}

	/** Segnala una modifica non coperta da un {@link Setting} (es. posizione HUD), così la config viene salvata. */
	public final void markChanged() {
		changeListener.run();
	}

	/** Usato dal {@link ModuleManager} per sapere quando salvare la config. */
	final void setChangeListener(Runnable listener) {
		this.changeListener = listener;
	}

	protected void onEnable() {
	}

	protected void onDisable() {
	}
}
