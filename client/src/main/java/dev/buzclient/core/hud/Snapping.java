package dev.buzclient.core.hud;

import java.util.List;

/**
 * Calcolo dell'aggancio ("snap") di un elemento trascinato alle linee guida: bordi e centro dello schermo
 * e bordi/centri degli altri elementi. Logica pura, senza Minecraft, così è testabile.
 */
public final class Snapping {
	private Snapping() {
	}

	/** Risultato su un asse: nuova coordinata del bordo iniziale e linea guida usata (o {@code -1}). */
	public record Result(int position, int guide) {
	}

	/**
	 * @param start     coordinata del bordo iniziale dell'elemento (x o y)
	 * @param size      dimensione dell'elemento su quell'asse
	 * @param guides    linee guida candidate (pixel)
	 * @param threshold distanza massima per agganciarsi
	 */
	public static Result snap(int start, int size, List<Integer> guides, int threshold) {
		int bestDist = threshold + 1;
		int bestPos = start;
		int bestGuide = -1;
		int[] edges = {start, start + size / 2, start + size};
		for (int guide : guides) {
			for (int e = 0; e < edges.length; e++) {
				int dist = Math.abs(edges[e] - guide);
				if (dist < bestDist) {
					bestDist = dist;
					bestGuide = guide;
					bestPos = switch (e) {
						case 0 -> guide;
						case 1 -> guide - size / 2;
						default -> guide - size;
					};
				}
			}
		}
		return new Result(bestPos, bestGuide);
	}
}
