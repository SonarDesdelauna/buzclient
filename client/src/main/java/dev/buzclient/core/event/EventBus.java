package dev.buzclient.core.event;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Event bus minimale e senza reflection: gli handler si registrano con una lambda per tipo di evento.
 * <p>
 * Le liste sono copy-on-write: la pubblicazione (frequente, anche ogni frame) non alloca né blocca,
 * la registrazione (rara) copia la lista. Un handler che lancia eccezione viene loggato e non
 * interrompe gli altri handler.
 */
public final class EventBus {
	private static final Logger LOG = LoggerFactory.getLogger("BuzClient/EventBus");

	private final Map<Class<? extends Event>, List<Listener<?>>> listeners = new ConcurrentHashMap<>();

	/** Registra un handler. Restituisce un handle per deregistrarlo. */
	public <E extends Event> Subscription subscribe(Class<E> type, Consumer<E> handler) {
		return subscribe(type, 0, handler);
	}

	/**
	 * Registra un handler con priorità: valori più alti vengono chiamati prima.
	 * A parità di priorità vale l'ordine di registrazione.
	 */
	public <E extends Event> Subscription subscribe(Class<E> type, int priority, Consumer<E> handler) {
		Listener<E> listener = new Listener<>(priority, handler);
		List<Listener<?>> list = listeners.computeIfAbsent(type, k -> new CopyOnWriteArrayList<>());
		synchronized (list) {
			int idx = 0;
			while (idx < list.size() && list.get(idx).priority >= priority) {
				idx++;
			}
			list.add(idx, listener);
		}
		return () -> list.remove(listener);
	}

	/** Pubblica un evento a tutti gli handler registrati per il suo tipo esatto. */
	@SuppressWarnings("unchecked")
	public <E extends Event> E post(E event) {
		List<Listener<?>> list = listeners.get(event.getClass());
		if (list == null) {
			return event;
		}
		for (Listener<?> l : list) {
			try {
				((Listener<E>) l).handler.accept(event);
			} catch (Throwable t) {
				LOG.error("[BuzClient] Errore in un handler di {}", event.getClass().getSimpleName(), t);
			}
		}
		return event;
	}

	/** Numero di handler registrati per un tipo (usato nei test). */
	public int listenerCount(Class<? extends Event> type) {
		List<Listener<?>> list = listeners.get(type);
		return list == null ? 0 : list.size();
	}

	/** Handle restituito da {@link #subscribe}. */
	@FunctionalInterface
	public interface Subscription {
		void unsubscribe();
	}

	private record Listener<E>(int priority, Consumer<E> handler) {
	}
}
