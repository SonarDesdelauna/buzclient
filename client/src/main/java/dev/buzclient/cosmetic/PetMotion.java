package dev.buzclient.cosmetic;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Come l'animaletto accompagna il giocatore: lo segue quando cammina, salta con lui e ogni tanto fa una piroetta. */
public final class PetMotion {
	private enum Style {
		/** Batte le ali e plana. */
		FLY,
		/** Galoppa nell'aria. */
		RUN,
		/** Avanza a saltelli. */
		HOP,
		/** Nuota ondeggiando. */
		SWIM,
		/** Scivola inclinato in avanti. */
		HOVER
	}

	private static final Set<String> FLYERS = Set.of("baby_dragon", "obsidian_dragon", "ice_dragon", "jade_dragon", "parrot", "owl", "phoenix_chick", "bee", "bat",
			"butterflies", "little_devil", "little_angel", "fairy", "toucan", "chick");
	private static final Set<String> HOPPERS = Set.of("panda", "bunny", "hedgehog", "penguin", "duck", "slime", "frog", "snow_buddy", "mini_santa", "honey_slime", "corgi");
	private static final Set<String> SWIMMERS = Set.of("turtle", "axolotl", "shark_pup", "octopus", "jellyfish");
	private static final Set<String> HOVERERS = Set.of("ghost", "robot", "sunny", "crystal_golem", "ufo");

	/** Gli unici che restano sospesi in aria; tutti gli altri poggiano sulla spalla. */
	private static final Set<String> AIRBORNE = Set.of("baby_dragon", "obsidian_dragon", "ice_dragon", "jade_dragon", "bee", "bat", "butterflies", "little_devil",
			"little_angel", "jellyfish", "ghost", "robot", "sunny", "ufo", "fairy");
	/** Con pinne o mani larghe: stanno un po' più in fuori per non entrare nella testa. */
	private static final Set<String> WIDE = Set.of("shark_pup", "turtle", "crystal_golem");

	private static final float SCALE = 0.5f;
	private static final float PIROUETTE_EVERY = 20;
	private static final float PIROUETTE_SECONDS = 1.7f;
	private static final float HOP_SECONDS = 1;
	/** Velocità della corsa, in blocchi per tick. */
	private static final float SPRINT = 0.28f;

	/** Fermo: anteprime e icone. */
	static final PetMotion STILL = new PetMotion();
	/** Movimento letto dalle ossa dei modelli mentre vengono disegnati; null fuori dalla spalla, per esempio nelle icone. */
	static PetMotion now;

	/** Quanto va veloce, da 0 a poco più di 1 (corsa). */
	float run;
	/** Verso avanti e verso la sinistra del giocatore, da -1 a 1. */
	private float forward;
	private float side;
	/** Salita (positiva) o caduta, da -1 a 1. */
	float climb;
	/** Secondi in più accumulati in movimento: zampe, ali e code vanno più svelte senza scatti. */
	float extra;
	/** Quanto è staccato dalla spalla: da 0 a 1 può aprire anche l'ala dalla parte della testa. */
	float free;
	/** Poggia sulla spalla invece di volare. */
	boolean perched;
	private float hop;
	private float hopSpeed;
	private float yaw;
	private float yawLag;
	private long last;

	/** Dove si trova il giocatore, letto dal gioco: posizione ora e al tick prima, se tocca terra e verso dove guarda il corpo. */
	public record Body(double x, double xo, double y, double yo, double z, double zo, boolean onGround, float bodyYaw) {
	}

	/** Avanza fino a questo istante. */
	public void update(Body p) {
		long time = System.nanoTime();
		float dt = (time - last) / 1e9f;
		if (last == 0 || dt > 0.5f) {
			yaw = p.bodyYaw();
			dt = 0;
		}
		last = time;
		double dx = p.x() - p.xo();
		double dz = p.z() - p.zo();
		if (dx * dx + dz * dz > 16) {
			// teletrasporto
			dx = 0;
			dz = 0;
		}
		double b = Math.toRadians(p.bodyYaw());
		float f = (float) (-Math.sin(b) * dx + Math.cos(b) * dz) / SPRINT;
		float l = (float) (Math.cos(b) * dx + Math.sin(b) * dz) / SPRINT;
		float v = p.onGround() ? 0 : (float) (p.y() - p.yo());
		float ease = 1 - (float) Math.exp(-7 * dt);
		run += (Math.min(1.2f, (float) Math.hypot(f, l)) - run) * ease;
		forward += (Math.clamp(f, -1, 1) - forward) * ease;
		side += (Math.clamp(l, -1, 1) - side) * ease;
		climb += (Math.clamp(v / 0.4f, -1, 1) - climb) * (1 - (float) Math.exp(-12 * dt));
		extra = (extra + dt * 1.3f * run) % 10000;
		// una molla: scatta in alto col salto e all'atterraggio rimbalza appena
		float goal = v > 0 ? 6 * Math.min(1, v / 0.4f) : 5 * Math.min(1, -v / 0.5f);
		for (float left = Math.min(dt, 0.1f); left > 0; left -= 0.01f) {
			float h = Math.min(left, 0.01f);
			hopSpeed += ((goal - hop) * 130 - hopSpeed * 13) * h;
			hop += hopSpeed * h;
		}
		yaw += wrapDegrees(p.bodyYaw() - yaw) * (1 - (float) Math.exp(-6 * dt));
		yawLag = Math.clamp(wrapDegrees(p.bodyYaw() - yaw), -50, 50);
	}

	private static final float TWO_PI = (float) (Math.PI * 2);

	private static float wrapDegrees(float d) {
		d %= 360;
		if (d >= 180) {
			d -= 360;
		}
		if (d < -180) {
			d += 360;
		}
		return d;
	}

	private static float smooth(float k) {
		k = Math.clamp(k, 0, 1);
		return k * k * (3 - 2 * k);
	}

	private static float wave(float turns) {
		return (float) Math.sin((turns % 1) * TWO_PI);
	}

	private static Style style(String id) {
		return FLYERS.contains(id) ? Style.FLY : HOPPERS.contains(id) ? Style.HOP : SWIMMERS.contains(id) ? Style.SWIM : HOVERERS.contains(id) ? Style.HOVER : Style.RUN;
	}

	static boolean airborne(String id) {
		return AIRBORNE.contains(id);
	}

	/** Quota più bassa delle zampe in questo istante, nelle coordinate del modello ({@code belly}: della pancia, senza pinne né mandibola): così il contatto è esatto in ogni fotogramma. */
	private static float feet(Mesh mesh, float seconds, boolean belly) {
		float low = Float.MAX_VALUE;
		Matrix4f m = new Matrix4f();
		Vector3f v = new Vector3f();
		for (Mesh.Part part : mesh.parts()) {
			m.identity();
			if (part.motion != null) {
				part.motion.apply(m, seconds);
			}
			for (int i = 0; i < part.quads * 4; i++) {
				float x = part.vertices[i * 3];
				float y = part.vertices[i * 3 + 1];
				// scintille, mani staccate e code che pendono non contano
				if (y > 4 || y < -1 || Math.abs(x) > (belly ? 3.4f : 5.2f) || belly && part.vertices[i * 3 + 2] > 3 || Mesh.glows(part.colors[i])) {
					continue;
				}
				low = Math.min(low, m.transformPosition(x, y, part.vertices[i * 3 + 2], v).y);
			}
		}
		return low == Float.MAX_VALUE ? 0 : low;
	}

	/**
	 * Animaletto appoggiato: zampe a terra nell'origine, che è il punto d'appoggio. In cammino muove le zampe e dondola, nel
	 * salto si schiaccia e si allunga; si stacca solo per la piroetta.
	 */
	Matrix4f perch(Cosmetic pet, float seconds, float headTurn) {
		perched = true;
		float go = Math.min(1, run);
		float w = seconds + extra;
		float p = (seconds % PIROUETTE_EVERY - (PIROUETTE_EVERY - HOP_SECONDS)) / HOP_SECONDS;
		// un salto, non un volo: sale, gira e ricade
		float up = p < 0 ? 0 : 4 * p * (1 - p);
		float turn = p < 0 ? 0 : smooth((p - 0.12f) / 0.76f) * TWO_PI;
		free = up;
		float stretch = 1 - 0.18f * Math.max(0, climb) - 0.12f * Math.min(0, climb);
		if (style(pet.id()) == Style.HOP) {
			stretch += 0.07f * go * wave(w * 0.9f);
		}
		float wide = 1 / (float) Math.sqrt(stretch);
		now = this;
		float feet = feet(pet.mesh(), seconds, style(pet.id()) == Style.SWIM);
		now = null;
		return new Matrix4f().translation(2 * up, 8 * up, 0).scale(SCALE)
				.rotateY((float) Math.toRadians(0.4f * yawLag - 0.3f * headTurn) + turn)
				.rotateX(0.08f * forward - 0.14f * climb).rotateZ(-0.1f * side + 0.07f * go * wave(w * 0.7f))
				.scale(wide, stretch, wide).translate(0, -feet, 0);
	}

	/** Mezza testa vista dall'alto (4 pixel), più l'elmo e un po' di margine se la testa si gira; e la sua cima. */
	private static final float HEAD_RADIUS = 5.5f;
	private static final float HEAD_TOP = 33.5f;
	private static final Map<String, float[]> SIZES = new ConcurrentHashMap<>();

	/**
	 * Quanto arriva il modello verso la testa dal suo centro e la sua quota più bassa, in pixel del modello. Si
	 * prova in vari istanti, così contano anche le ali che sbattono. Le scintille non contano.
	 */
	private static float[] size(String id) {
		return SIZES.computeIfAbsent(id, k -> {
			Cosmetic pet = Cosmetics.get(k);
			if (pet == null) {
				return new float[] {0, 0};
			}
			float far = 0;
			float low = Float.MAX_VALUE;
			Matrix4f m = new Matrix4f();
			Vector3f v = new Vector3f();
			PetMotion before = now;
			now = STILL;
			for (float t = 0; t < 3; t += 0.1f) {
				for (Mesh.Part part : pet.mesh().parts()) {
					m.identity();
					if (part.motion != null) {
						part.motion.apply(m, t);
					}
					for (int i = 0; i < part.quads * 4; i++) {
						if (Mesh.glows(part.colors[i])) {
							continue;
						}
						m.transformPosition(part.vertices[i * 3], part.vertices[i * 3 + 1], part.vertices[i * 3 + 2], v);
						// verso la testa, girato fin dove si gira di solito (la piroetta lo porta sopra la testa)
						for (int deg = -60; deg <= 60; deg += 20) {
							double r = Math.toRadians(deg);
							far = Math.max(far, Math.abs(v.x * (float) Math.cos(r) + v.z * (float) Math.sin(r)));
						}
						low = Math.min(low, v.y);
					}
				}
			}
			now = before;
			return new float[] {far, low == Float.MAX_VALUE ? 0 : low};
		});
	}

	/** Distanza dal collo del punto d'appoggio sulla spalla. */
	static float shoulder(String id) {
		return WIDE.contains(id) ? 7.4f : 6.9f;
	}

	/**
	 * Dalla spalla sinistra all'animaletto, in pixel del giocatore con y in alto e origine tra i piedi. {@code dance}: quanto
	 * deve farsi da parte perché il giocatore sta ballando.
	 */
	Matrix4f place(String id, float seconds, float headTurn, float crouch, float dance) {
		perched = false;
		Style style = style(id);
		float go = Math.min(1, run);
		float w = seconds + extra;

		float p = (seconds % PIROUETTE_EVERY - (PIROUETTE_EVERY - PIROUETTE_SECONDS)) / PIROUETTE_SECONDS;
		float up = p < 0 ? 0 : smooth(p / 0.25f) * smooth((1 - p) / 0.25f);
		float turn = p < 0 ? 0 : smooth((p - 0.12f) / 0.76f) * TWO_PI;
		boolean second = (int) (seconds / PIROUETTE_EVERY) % 2 == 1;

		float x = 7.4f + 3.6f * up + 6 * dance;
		float y = 24.2f - crouch + Math.max(-0.3f, hop) + 9 * up + 3 * dance;
		float z = -0.5f + 6 * forward;
		float pitch = -0.5f * Math.max(0, climb) - 0.4f * Math.min(0, climb);
		float roll = -0.35f * side;
		float swing = 0;
		float stretch = 1;
		switch (style) {
			case FLY -> {
				y += 2.5f * go;
				z += 0.8f * go * wave(w * 0.8f);
				pitch += 0.3f * forward;
			}
			case RUN -> {
				y += go * (0.8f + 1.6f * Math.abs(wave(w * 0.35f)));
				pitch += 0.05f * forward + 0.17f * go * wave(w * 0.7f + 0.2f);
			}
			case HOP -> {
				float arc = Math.abs(wave(w * 0.45f));
				float ground = (1 - arc) * (1 - arc);
				y += 4 * go * arc;
				pitch += 0.1f * forward - 0.2f * go * (float) Math.cos(w * 0.9f * TWO_PI) * arc;
				stretch = 1 + go * (0.08f * arc - 0.2f * ground);
			}
			case SWIM -> {
				y += 1.5f * go;
				pitch += 0.28f * forward;
				swing = 0.22f * go * wave(w * 0.7f);
				roll += 0.14f * go * wave(w * 0.35f);
			}
			case HOVER -> {
				y += 1.2f * go;
				pitch += 0.4f * forward;
			}
		}
		stretch += 0.14f * Math.abs(climb);
		free = Math.max(up, dance);
		float spinY = turn;
		float spinZ = 0;
		if (second && (style == Style.FLY || style == Style.SWIM)) {
			// una volta sì e una no chi vola gira su un fianco
			spinY = 0;
			spinZ = turn;
		}
		float wide = 1 / (float) Math.sqrt(stretch);
		// fuori dalla testa: conta quanto è largo l'animaletto in ogni verso in cui può girarsi (ali comprese)
		float[] size = size(id);
		if (y + size[1] * SCALE * stretch < HEAD_TOP) {
			float need = HEAD_RADIUS + size[0] * SCALE * wide;
			if (x * x + z * z < need * need) {
				x = (float) Math.sqrt(Math.max(0, need * need - z * z));
			}
		}
		return new Matrix4f().translation(x, y, z).scale(SCALE)
				.rotateY((float) Math.toRadians(yawLag - headTurn * 0.6f) + swing + spinY)
				.translate(0, 7, 0).rotateX(pitch).rotateZ(roll + spinZ).translate(0, -7, 0)
				.scale(wide, stretch, wide);
	}
}
