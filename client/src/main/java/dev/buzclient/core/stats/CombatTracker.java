package dev.buzclient.core.stats;

/**
 * Combo e distanza dell'ultimo colpo, calcolate solo lato client e solo per mostrarle.
 * <p>
 * Un attacco diventa un colpo "confermato" quando, entro poco tempo, il bersaglio mostra l'animazione
 * di danno: così i colpi a vuoto o bloccati dal server non contano. La combo si azzera quando il giocatore
 * subisce danno o dopo un periodo senza colpi. Non modifica in alcun modo la reach o i pacchetti.
 */
public final class CombatTracker {
	/** Tempo massimo fra l'attacco e l'animazione di danno del bersaglio. */
	static final long CONFIRM_MS = 400;

	private final long comboTimeoutMs;
	private int pendingTarget = -1;
	private long pendingTime;
	private double pendingDistance;
	private int combo;
	private long lastHit = Long.MIN_VALUE / 2;
	private double lastReach = -1;

	public CombatTracker(long comboTimeoutMs) {
		this.comboTimeoutMs = comboTimeoutMs;
	}

	/** Il giocatore ha attaccato {@code targetId} da {@code distance} blocchi. */
	public void onAttack(int targetId, double distance, long nowMs) {
		pendingTarget = targetId;
		pendingTime = nowMs;
		pendingDistance = distance;
	}

	/** Id del bersaglio in attesa di conferma, o -1. Scade da solo dopo {@link #CONFIRM_MS}. */
	public int pendingTarget(long nowMs) {
		if (pendingTarget != -1 && nowMs - pendingTime > CONFIRM_MS) {
			pendingTarget = -1;
		}
		return pendingTarget;
	}

	/** Il bersaglio {@code targetId} mostra l'animazione di danno. */
	public void onTargetHurt(int targetId, long nowMs) {
		if (targetId != pendingTarget(nowMs)) {
			return;
		}
		combo = nowMs - lastHit <= comboTimeoutMs ? combo + 1 : 1;
		lastHit = nowMs;
		lastReach = pendingDistance;
		pendingTarget = -1;
	}

	/** Il giocatore ha subito danno: la combo si interrompe. */
	public void onSelfHurt() {
		combo = 0;
	}

	public int combo(long nowMs) {
		return nowMs - lastHit > comboTimeoutMs ? 0 : combo;
	}

	/** Distanza dell'ultimo colpo confermato, o -1 se è più vecchio di {@code maxAgeMs}. */
	public double reach(long nowMs, long maxAgeMs) {
		return lastReach < 0 || nowMs - lastHit > maxAgeMs ? -1 : lastReach;
	}

	public void reset() {
		pendingTarget = -1;
		combo = 0;
		lastReach = -1;
		lastHit = Long.MIN_VALUE / 2;
	}
}
