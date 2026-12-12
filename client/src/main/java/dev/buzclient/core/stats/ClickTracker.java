package dev.buzclient.core.stats;

import java.util.ArrayDeque;
import java.util.Deque;

/** Conta i clic del mouse in una finestra mobile di 1 secondo (CPS), separati per tasto sinistro e destro. */
public final class ClickTracker {
	public static final int LEFT = 0;
	public static final int RIGHT = 1;
	private static final long WINDOW_MS = 1000;

	@SuppressWarnings("unchecked")
	private final Deque<Long>[] clicks = new Deque[] {new ArrayDeque<Long>(), new ArrayDeque<Long>()};

	/** Registra un clic. I tasti diversi da sinistro/destro vengono ignorati. */
	public void click(int button, long nowMs) {
		if (button == LEFT || button == RIGHT) {
			Deque<Long> q = clicks[button];
			q.addLast(nowMs);
			prune(q, nowMs);
		}
	}

	/** Clic dell'ultimo secondo per il tasto indicato. */
	public int cps(int button, long nowMs) {
		if (button != LEFT && button != RIGHT) {
			return 0;
		}
		Deque<Long> q = clicks[button];
		prune(q, nowMs);
		return q.size();
	}

	private static void prune(Deque<Long> q, long nowMs) {
		while (!q.isEmpty() && nowMs - q.peekFirst() >= WINDOW_MS) {
			q.pollFirst();
		}
	}
}
