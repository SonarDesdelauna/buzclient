package dev.buzclient.cosmetic;

/** Balletto: una funzione che dà la posa del giocatore in ogni momento. */
public record Emote(String id, String italian, String english, Rarity rarity, float bpm, Dance dance, Prop prop) implements Collectible {
	/** Ogni balletto dura 5 secondi. */
	public static final float SECONDS = 5;

	public interface Dance {
		/** {@code b} è il tempo in battute, secondo il ritmo del balletto. */
		void pose(Pose p, float b);
	}

	/** Oggetto che compare solo durante il balletto, nella mano destra o davanti alla fronte. */
	public record Prop(Mesh mesh, boolean onHead) {
	}

	/** Da che parte guardarlo nelle anteprime e nelle icone, in gradi: il twerk ha senso solo di spalle. */
	public float previewYaw() {
		return id.equals("twerk") ? 180 : 0;
	}

	/** Momento più riconoscibile del balletto, usato per l'icona: la posa più lontana dallo stare fermi. */
	public float iconSeconds() {
		Pose p = new Pose();
		float best = -1;
		float at = 0;
		for (float b = 0.1f; b < SECONDS * bpm / 60; b += 0.1f) {
			float t = b * 60f / bpm;
			p.solve(this, t);
			float facing = (float) Math.cos(Math.toRadians(p.turn));
			float score = p.energy();
			score *= 0.45f + 0.55f * facing;
			if (score > best) {
				best = score;
				at = t;
			}
		}
		return at;
	}
}
