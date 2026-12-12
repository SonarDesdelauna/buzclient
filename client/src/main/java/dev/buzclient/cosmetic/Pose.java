package dev.buzclient.cosmetic;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Posa di un balletto, in gradi e pixel. Mani e piedi si portano in un punto e gomiti e ginocchia seguono da soli; il
 * punto più basso del corpo resta sempre appoggiato a terra. Nei metodi i versi sono quelli del giocatore: positivo è
 * verso la sua destra, e per le mani e i piedi {@code x} è la distanza dalla linea centrale, dalla propria parte.
 */
public final class Pose {
	public static final int ROOT = 0;
	public static final int HEAD = 1;
	public static final int BODY = 2;
	public static final int RIGHT_ARM = 3;
	public static final int LEFT_ARM = 4;
	public static final int RIGHT_LEG = 5;
	public static final int LEFT_LEG = 6;
	public static final int PARTS = 7;

	/** Ingombro di ogni parte rispetto al suo perno, nello spazio del modello (y verso il basso, davanti a -z). */
	public static final float[][] BOXES = {
			null, {-4, -8, -4, 4, 0, 4}, {-4, 0, -2, 4, 12, 2}, {-3, -2, -2, 1, 10, 2}, {-1, -2, -2, 3, 10, 2},
			{-2, 0, -2, 2, 12, 2}, {-2, 0, -2, 2, 12, 2}};
	private static final float HIPS = 12;
	private static final float GROUND = 24;

	/** Mano o piede da raggiungere, e il verso in cui sporge il gomito o il ginocchio. */
	public static final class Limb {
		/** Dalla linea centrale verso l'esterno; altezza; verso il davanti. */
		public float x;
		public float y;
		public float z;
		public float px;
		public float py;
		public float pz;

		void set(float x, float y, float z) {
			this.x = x;
			this.y = y;
			this.z = z;
		}

		void pole(float x, float y, float z) {
			px = x;
			py = y;
			pz = z;
		}
	}

	/** Spostamento di tutto il corpo e altezza del salto. */
	public float x;
	public float z;
	public float jump;
	/** Rotazione di tutto il corpo: giravolta, ruota laterale, capriola in avanti. */
	public float turn;
	public float roll;
	public float pitch;
	/** Busto rispetto al bacino: avanti, di lato, in torsione. */
	public float lean;
	public float side;
	public float twist;
	/** Testa: giù, girata, inclinata. */
	public float headX;
	public float headY;
	public float headZ;
	/** Bacino: spostato rispetto ai piedi, e quanto si abbassa. */
	public float hipX;
	public float hipZ;
	public float dip;
	/** Altezza delle mani sopra il bacino (busto 0..12, testa 12..20); dei piedi da terra. */
	public final Limb r = new Limb();
	public final Limb l = new Limb();
	public final Limb rl = new Limb();
	public final Limb ll = new Limb();
	private final Limb[] limbs = {r, l, rl, ll};
	/** Le mani sono appoggiate a qualcosa di fermo: il busto si muove e loro no. */
	public boolean handsFixed;

	/** Risultato di {@link #solve}: posizione dei perni e angoli (x, y, z) in radianti. */
	public final float[][] pos = new float[PARTS][3];
	public final float[][] rot = new float[PARTS][3];
	/** Pieghe risultanti in radianti, con il segno di {@link BentLimb}; 0 per testa e busto. */
	public final float[] bend = new float[PARTS];
	private final Quaternionf[] q = new Quaternionf[PARTS];

	public Pose() {
		for (int i = 0; i < PARTS; i++) {
			q[i] = new Quaternionf();
		}
	}

	public Pose rh(float x, float y, float z) {
		r.set(x, y, z);
		return this;
	}

	public Pose lh(float x, float y, float z) {
		l.set(x, y, z);
		return this;
	}

	public Pose hands(float x, float y, float z) {
		return rh(x, y, z).lh(x, y, z);
	}

	public Pose rf(float x, float y, float z) {
		rl.set(x, y, z);
		return this;
	}

	public Pose lf(float x, float y, float z) {
		ll.set(x, y, z);
		return this;
	}

	/** Piedi a terra, aperti di {@code x} e sfalsati di {@code z}: il destro avanti, il sinistro indietro. */
	public Pose feet(float x, float z) {
		return rf(x, 0, z).lf(x, 0, -z);
	}

	public Pose elbows(float x, float y, float z) {
		r.pole(x, y, z);
		l.pole(x, y, z);
		return this;
	}

	public Pose knees(float x, float y, float z) {
		rl.pole(x, y, z);
		ll.pole(x, y, z);
		return this;
	}

	/** Mano destra sul fianco. */
	public Pose rhip() {
		r.pole(1, 0.1f, -0.35f);
		return rh(5.6f, 3.4f, 1.4f);
	}

	public Pose lhip() {
		l.pole(1, 0.1f, -0.35f);
		return lh(5.6f, 3.4f, 1.4f);
	}

	/** Busto: in avanti, inclinato a destra, girato a destra. */
	public Pose body(float forward, float tilt, float turned) {
		lean = forward;
		side = -tilt;
		twist = turned;
		return this;
	}

	/** Testa: giù, girata a destra, inclinata a destra. */
	public Pose head(float down, float turned, float tilt) {
		headX = down;
		headY = turned;
		headZ = -tilt;
		return this;
	}

	/** Bacino: verso destra e abbassato. */
	public Pose hip(float right, float down) {
		hipX = -right;
		dip = down;
		return this;
	}

	public Pose turn(float degrees) {
		turn = degrees;
		return this;
	}

	public Pose jump(float height) {
		jump = height;
		return this;
	}

	/** In piedi, rilassato. */
	Pose reset() {
		x = z = jump = turn = roll = pitch = lean = side = twist = headX = headY = headZ = hipX = hipZ = dip = 0;
		handsFixed = false;
		hands(6.5f, 1.4f, 1).elbows(0.5f, -0.4f, -1);
		rf(2.1f, 0, 0).lf(2.1f, 0, 0).knees(0.12f, 0, 1);
		return this;
	}

	/** Specchia la posa: destra e sinistra si scambiano. */
	Pose flip() {
		for (int i = 0; i < 4; i += 2) {
			Limb a = limbs[i];
			Limb b = limbs[i + 1];
			float[] t = {a.x, a.y, a.z, a.px, a.py, a.pz};
			a.set(b.x, b.y, b.z);
			a.pole(b.px, b.py, b.pz);
			b.set(t[0], t[1], t[2]);
			b.pole(t[3], t[4], t[5]);
		}
		x = -x;
		turn = -turn;
		roll = -roll;
		side = -side;
		twist = -twist;
		headY = -headY;
		headZ = -headZ;
		hipX = -hipX;
		return this;
	}

	float[] values() {
		float[] v = new float[39];
		float[] f = {x, z, jump, turn, roll, pitch, lean, side, twist, headX, headY, headZ, hipX, hipZ, dip};
		System.arraycopy(f, 0, v, 0, 15);
		for (int i = 0; i < 4; i++) {
			Limb a = limbs[i];
			System.arraycopy(new float[] {a.x, a.y, a.z, a.px, a.py, a.pz}, 0, v, 15 + i * 6, 6);
		}
		return v;
	}

	/** Posa a metà tra due altre; con {@code t} oltre 1 va un po' più in là. */
	void between(Pose from, Pose to, float t) {
		float[] v = from.values();
		float[] w = to.values();
		for (int i = 0; i < v.length; i++) {
			v[i] += (w[i] - v[i]) * t;
		}
		x = v[0];
		z = v[1];
		jump = v[2];
		turn = v[3];
		roll = v[4];
		pitch = v[5];
		lean = v[6];
		side = v[7];
		twist = v[8];
		headX = v[9];
		headY = v[10];
		headZ = v[11];
		hipX = v[12];
		hipZ = v[13];
		dip = v[14];
		for (int i = 0; i < 4; i++) {
			limbs[i].set(v[15 + i * 6], v[16 + i * 6], v[17 + i * 6]);
			limbs[i].pole(v[18 + i * 6], v[19 + i * 6], v[20 + i * 6]);
		}
		handsFixed = (t < 0.5f ? from : to).handsFixed;
	}

	/** Quanto la posa è lontana dallo stare fermi. */
	float energy() {
		float e = Math.abs(side) + Math.abs(lean) * 0.7f + Math.abs(roll % 360) * 0.5f + Math.abs(pitch % 360) * 0.5f + jump;
		for (int i = 0; i < 4; i++) {
			Limb a = limbs[i];
			e += (float) Math.hypot(Math.hypot(a.x - (i < 2 ? 6.5f : 2.1f), a.y - (i < 2 ? 1.4f : 0)), a.z) * (i < 2 ? 4 : 5);
		}
		return e;
	}

	/**
	 * Porta l'estremità di un arto in {@code target} (rispetto al perno). {@code off} è la distanza laterale tra il perno
	 * e il centro dell'arto, {@code a} e {@code b} la lunghezza dei due pezzi, {@code sign} 1 per i gomiti e -1 per le
	 * ginocchia.
	 */
	private void reach(int part, Vector3f target, Vector3f pole, float off, float a, float b, int sign, boolean straight) {
		Quaternionf out = q[part].identity();
		Vector3f u = new Vector3f();
		Vector3f t = new Vector3f();
		Vector3f side = new Vector3f();
		float angle = 0;
		for (int i = 0; i < 4; i++) {
			out.transform(side.set(off, 0, 0));
			t.set(target).sub(side);
			float d = Math.clamp(t.length(), Math.abs(a - b) + 1.2f, a + b - 0.02f);
			if (t.length() < 0.01f) {
				t.set(0, 1, 0);
			}
			t.normalize();
			Vector3f bendTo = new Vector3f(pole).sub(new Vector3f(t).mul(pole.dot(t)));
			if (bendTo.length() < 0.02f) {
				bendTo.set(0, 0, sign).sub(new Vector3f(t).mul(t.z * sign));
			}
			bendTo.normalize();
			float c = straight ? 1 : (a * a + d * d - b * b) / (2 * a * d);
			float k = (float) Math.acos(Math.clamp(c, -1, 1));
			u.set(t).mul((float) Math.cos(k)).add(new Vector3f(bendTo).mul((float) Math.sin(k))).normalize();
			angle = straight ? 0 : (float) (Math.PI - Math.acos(Math.clamp((a * a + b * b - d * d) / (2 * a * b), -1, 1)));
			// l'asse z dell'arto punta dove sporge l'articolazione (gomito) o dal lato opposto (ginocchio)
			Vector3f z = new Vector3f(bendTo).sub(new Vector3f(u).mul(bendTo.dot(u))).normalize().mul(sign);
			Vector3f x = new Vector3f(u).cross(z);
			out.setFromNormalized(new org.joml.Matrix3f(x, u, z));
		}
		bend[part] = angle * sign;
	}

	/** Tiene la mano fuori dal busto e dalla testa quando passa davanti al corpo. */
	private static float clear(Limb a) {
		if (a.z < -1 || a.y > 22) {
			return a.z;
		}
		float near = Math.clamp((6.5f - Math.abs(a.x)) / 1.5f, 0, 1);
		return Math.max(a.z, near * (a.y > 11.5f ? 5.9f : a.y > -2 ? 4 : 0));
	}

	private static float rad(float degrees) {
		return (float) Math.toRadians(degrees);
	}

	public Pose solve(Emote emote, float seconds) {
		return solve(emote, seconds, false, false);
	}

	/** Con l'armatura addosso braccia o gambe restano dritte, perché i suoi pezzi non si piegano. */
	public Pose solve(Emote emote, float seconds, boolean straightArms, boolean straightLegs) {
		reset();
		emote.dance().pose(this, seconds * emote.bpm() / 60f);

		Quaternionf torso = new Quaternionf().rotationZYX(rad(side), rad(twist), rad(lean));
		q[BODY].set(torso);
		pivot(BODY, torso, 0, 0);
		q[HEAD].set(torso).mul(new Quaternionf().rotationZYX(rad(headZ), rad(headY), rad(headX)));
		pivot(HEAD, torso, 0, 0);
		Quaternionf back = new Quaternionf(torso).conjugate();
		for (int i = 0; i < 2; i++) {
			Limb a = limbs[i];
			int s = i == 0 ? -1 : 1;
			Vector3f t = new Vector3f(s * a.x, -a.y, handsFixed ? -a.z : -clear(a));
			if (handsFixed) {
				back.transform(t);
			}
			t.sub(s * 5, -10, 0);
			reach(RIGHT_ARM + i, t, new Vector3f(s * a.px, -a.py, -a.pz), s, 4, 5, 1, straightArms);
			q[RIGHT_ARM + i].premul(torso);
			pivot(RIGHT_ARM + i, torso, s * 5, 2);
		}
		// a gambe larghe il bacino scende quanto basta perché i piedi restino a terra
		float low = dip;
		for (int i = 2; i < 4; i++) {
			Limb a = limbs[i];
			float dx = (i == 2 ? -1 : 1) * (a.x - 1.9f) - hipX;
			float dz = a.z + hipZ;
			if (a.y < 0.5f) {
				low = Math.max(low, HIPS + a.y - (float) Math.sqrt(Math.max(9, 143.5f - dx * dx - dz * dz)));
			}
		}
		for (int i = 0; i < 2; i++) {
			Limb a = limbs[i + 2];
			int s = i == 0 ? -1 : 1;
			Vector3f t = new Vector3f(s * (a.x - 1.9f) - hipX, HIPS - low - a.y, -a.z - hipZ);
			reach(RIGHT_LEG + i, t, new Vector3f(s * a.px, -a.py, -a.pz), 0, 6, 6, -1, straightLegs);
			set(pos[RIGHT_LEG + i], s * 1.9f, HIPS, 0);
		}

		q[ROOT].identity().rotateY(rad(turn)).rotateZ(rad(roll)).rotateX(rad(pitch));
		Vector3f v = q[ROOT].transform(new Vector3f(0, HIPS, 0));
		set(pos[ROOT], x + hipX - v.x, HIPS - v.y, z + hipZ - v.z);
		float lowest = -100;
		for (int i = HEAD; i < PARTS; i++) {
			float[] b = BOXES[i];
			for (int c = 0; c < 8; c++) {
				v.set(b[(c & 1) * 3], b[1 + (c >> 1 & 1) * 3], b[2 + (c >> 2) * 3]);
				if (bend[i] != 0 && (c >> 1 & 1) == 1) {
					// anche il gomito o il ginocchio può essere il punto d'appoggio
					float joint = (b[1] + b[4]) / 2;
					Vector3f mid = BentLimb.at(joint, joint, bend[i]).transformPosition(new Vector3f(v.x, joint, v.z));
					lowest = Math.max(lowest, height(i, mid));
					BentLimb.at(b[4], joint, bend[i]).transformPosition(v);
				}
				lowest = Math.max(lowest, height(i, v));
			}
		}
		pos[ROOT][1] += GROUND - Math.max(0, jump) - lowest;

		for (int i = 0; i < PARTS; i++) {
			q[i].getEulerAnglesZYX(v);
			set(rot[i], v.x, v.y, v.z);
		}
		return this;
	}

	private float height(int part, Vector3f v) {
		q[part].transform(v).add(pos[part][0], pos[part][1], pos[part][2]);
		return q[ROOT].transform(v).y + pos[ROOT][1];
	}

	private void pivot(int part, Quaternionf torso, float px, float py) {
		Vector3f v = torso.transform(new Vector3f(px, py - HIPS, 0));
		set(pos[part], v.x, HIPS + v.y, v.z);
	}

	private static void set(float[] a, float x, float y, float z) {
		a[0] = x;
		a[1] = y;
		a[2] = z;
	}
}
