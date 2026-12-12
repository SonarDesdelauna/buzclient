package dev.buzclient.cosmetic;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * Cosmetico 3D da indossare; un solo pezzo per {@link Slot}. Il modello si costruisce la prima volta che serve
 * (o in sottofondo dopo l'avvio), così l'avvio del gioco non aspetta tutti i modelli.
 */
public final class Cosmetic implements Collectible {
	private final String id;
	private final String italian;
	private final String english;
	private final Rarity rarity;
	private final Slot slot;
	private Supplier<Mesh> builder;
	private volatile Mesh mesh;

	Cosmetic(String id, String italian, String english, Rarity rarity, Slot slot, Supplier<Mesh> builder) {
		this.id = id;
		this.italian = italian;
		this.english = english;
		this.rarity = rarity;
		this.slot = slot;
		this.builder = builder;
	}

	public String id() {
		return id;
	}

	public String italian() {
		return italian;
	}

	public String english() {
		return english;
	}

	public Rarity rarity() {
		return rarity;
	}

	public Slot slot() {
		return slot;
	}

	public Mesh mesh() {
		Mesh m = mesh;
		if (m == null) {
			synchronized (this) {
				if (mesh == null) {
					mesh = builder.get();
					builder = null;
				}
				m = mesh;
			}
		}
		return m;
	}

	/**
	 * Punto a cui è agganciato il modello. Le coordinate dei modelli sono in pixel di Minecraft con y verso l'alto
	 * e z verso il davanti del giocatore.
	 */
	public enum Slot {
		/** Origine al centro della base del collo: la testa occupa y 0..8, x e z da -4 a 4. */
		HAT,
		FACE,
		/** Origine in cima al busto, che scende fino a y -12; la schiena è a z -2. */
		BACK,
		/** Origine sopra la spalla. */
		SHOULDER,
		/** Origine a terra, tra i piedi; non segue i movimenti del corpo. */
		AURA;

		public String key() {
			return "buzclient.cosmetic.slot." + name().toLowerCase(Locale.ROOT);
		}
	}
}
