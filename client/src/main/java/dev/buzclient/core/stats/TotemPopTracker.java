package dev.buzclient.core.stats;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Conta i totem consumati da ogni giocatore, letti dagli eventi entità che il server invia a tutti
 * (lo stesso pacchetto che mostra l'animazione del totem). Il conteggio si azzera alla morte o al cambio mondo.
 */
public final class TotemPopTracker {
	public static final byte EVENT_TOTEM = 35;
	public static final byte EVENT_DEATH = 3;

	public record Pops(String name, int count, long lastMs) {
	}

	private static final Map<UUID, Pops> POPS = new LinkedHashMap<>();

	private TotemPopTracker() {
	}

	public static synchronized void onEntityEvent(UUID id, String name, byte event, long now) {
		if (event == EVENT_TOTEM) {
			Pops old = POPS.get(id);
			POPS.put(id, new Pops(name, old == null ? 1 : old.count() + 1, now));
		} else if (event == EVENT_DEATH) {
			POPS.remove(id);
		}
	}

	public static synchronized int pops(UUID id) {
		Pops p = POPS.get(id);
		return p == null ? 0 : p.count();
	}

	public static synchronized Map<UUID, Pops> snapshot() {
		return new LinkedHashMap<>(POPS);
	}

	public static synchronized void clear() {
		POPS.clear();
	}
}
