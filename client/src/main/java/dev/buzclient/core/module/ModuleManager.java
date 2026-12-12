package dev.buzclient.core.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/** Registro di tutti i moduli. L'ordine di registrazione è l'ordine mostrato nella GUI. */
public final class ModuleManager {
	private final Map<String, Module> modules = new LinkedHashMap<>();
	private Runnable changeListener = () -> { };

	public <M extends Module> M register(M module) {
		if (modules.putIfAbsent(module.id(), module) != null) {
			throw new IllegalStateException("modulo duplicato: " + module.id());
		}
		module.setChangeListener(() -> changeListener.run());
		return module;
	}

	/** Chiamato a ogni modifica di stato/impostazioni di un modulo (usato per il salvataggio automatico). */
	public void setChangeListener(Runnable listener) {
		this.changeListener = listener;
	}

	public Module get(String id) {
		return modules.get(id);
	}

	public List<Module> all() {
		return Collections.unmodifiableList(new ArrayList<>(modules.values()));
	}

	public List<Module> byCategory(Category category) {
		return modules.values().stream().filter(m -> m.category() == category).toList();
	}

	public <T> List<T> ofType(Class<T> type) {
		return modules.values().stream().filter(type::isInstance).map(type::cast).toList();
	}

	public int size() {
		return modules.size();
	}

	public long enabledCount() {
		return modules.values().stream().filter(Module::isEnabled).count();
	}

	/**
	 * Ricerca per nome: {@code nameResolver} traduce la chiave del nome nella lingua corrente.
	 * Corrispondenza per sottostringa, senza distinzione fra maiuscole e minuscole.
	 */
	public List<Module> search(String query, Function<String, String> nameResolver) {
		String q = query.toLowerCase(Locale.ROOT).trim();
		if (q.isEmpty()) {
			return all();
		}
		return modules.values().stream()
				.filter(m -> m.id().contains(q) || nameResolver.apply(m.nameKey()).toLowerCase(Locale.ROOT).contains(q))
				.toList();
	}
}
