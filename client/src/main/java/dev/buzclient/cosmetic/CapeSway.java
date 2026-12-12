package dev.buzclient.cosmetic;

/**
 * Quanto si alza il mantello mentre lo si disegna, letto dal gioco come per i mantelli normali: in cammino e da
 * accovacciati si stacca dal corpo, così le gambe non lo attraversano. Zero nelle anteprime.
 */
public final class CapeSway {
	/** Gradi in più verso l'esterno, in alto. */
	public static float lean;
	/** Gradi di lato quando si cammina di fianco. */
	public static float side;

	private CapeSway() {
	}

	/**
	 * Dai valori del gioco: {@code capeLean} e {@code capeFlap} come nel mantello normale, {@code capeLean2} per il
	 * fianco.
	 */
	public static void set(float capeLean, float capeFlap, float capeLean2, boolean crouching) {
		lean = Math.max(0, capeLean / 2 + capeFlap) + (crouching ? 25 : 0);
		side = capeLean2 / 2;
	}

	public static void clear() {
		lean = 0;
		side = 0;
	}
}
