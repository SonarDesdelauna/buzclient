package dev.buzclient.legacy;

import java.util.ArrayDeque;

/** Clic al secondo: tiene i momenti dei clic dell'ultimo secondo. */
public final class Clicks {
	private static final ArrayDeque<Long> LEFT = new ArrayDeque<>();
	private static final ArrayDeque<Long> RIGHT = new ArrayDeque<>();

	private Clicks() {
	}

	/** Codici dei tasti del mouse nella 1.8.9: -100 sinistro, -99 destro. */
	public static void pressed(int code) {
		if (code == -100) {
			LEFT.addLast(System.currentTimeMillis());
		} else if (code == -99) {
			RIGHT.addLast(System.currentTimeMillis());
		}
	}

	public static int left() {
		return count(LEFT);
	}

	public static int right() {
		return count(RIGHT);
	}

	private static int count(ArrayDeque<Long> q) {
		long limit = System.currentTimeMillis() - 1000;
		while (!q.isEmpty() && q.peekFirst() < limit) {
			q.pollFirst();
		}
		return q.size();
	}
}
