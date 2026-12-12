package dev.buzclient.cosmetic;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Braccio o gamba che si piega a metà. Il parallelepipedo di Minecraft diventa una catena di anelli: attorno al gomito
 * o al ginocchio girano un po' alla volta, e la pelle della skin segue la curva.
 */
public final class BentLimb {
	/** Riceve un quad alla volta: 4 vertici, la normale di ognuno e le coordinate nella skin da 64x64 pixel. */
	public interface Out {
		void quad(Vector3f[] p, Vector3f[] n, float[] uv);
	}

	private static final float ZONE = 2.4f;
	private static final int STEPS = 3;

	private BentLimb() {
	}

	/** Quanta curva è stata fatta alla quota {@code y}: 0 sopra l'articolazione, 1 sotto. */
	private static float amount(float y, float joint) {
		return Math.clamp((y - joint) / ZONE + 0.5f, 0, 1);
	}

	/**
	 * Trasforma lo spazio dell'arto dritto in quello attorno al punto {@code y} dell'arto piegato.
	 * {@code bend} è in radianti, positivo se la parte bassa va in avanti (gomito), negativo all'indietro (ginocchio).
	 */
	public static Matrix4f at(float y, float joint, float bend) {
		float cy = Math.min(y, joint - ZONE / 2);
		float cz = 0;
		float done = cy;
		int n = 12;
		float step = (y - done) / n;
		for (int i = 0; i < n && step > 0; i++) {
			float a = bend * amount(done + step * (i + 0.5f), joint);
			cy += step * (float) Math.cos(a);
			cz -= step * (float) Math.sin(a);
		}
		return new Matrix4f().translate(0, cy, cz).rotateX(-bend * amount(y, joint)).translate(0, -y, 0);
	}

	/** {@code b}: x0, y0, z0, x1, y1, z1 come in {@link Pose#BOXES}; {@code u}, {@code v}: angolo del pezzo nella skin. */
	public static void build(float[] b, float bend, float inflate, int u, int v, Out out) {
		float joint = (b[1] + b[4]) / 2;
		float w = b[3] - b[0];
		float h = b[4] - b[1];
		float d = b[5] - b[2];
		int rows = STEPS + 3;
		Vector3f[][] ring = new Vector3f[rows][4];
		Vector3f[][] dir = new Vector3f[rows][3];
		float[] ys = new float[rows];
		for (int i = 0; i < rows; i++) {
			float y = i == 0 ? b[1] : i == rows - 1 ? b[4] : joint - ZONE / 2 + ZONE * (i - 1) / STEPS;
			ys[i] = y;
			Matrix4f m = at(y, joint, bend);
			float py = y + (i == 0 ? -inflate : i == rows - 1 ? inflate : 0);
			for (int c = 0; c < 4; c++) {
				boolean right = c == 1 || c == 2;
				boolean back = c >= 2;
				ring[i][c] = m.transformPosition(new Vector3f(right ? b[3] + inflate : b[0] - inflate, py, back ? b[5] + inflate : b[2] - inflate));
			}
			dir[i][0] = m.transformDirection(new Vector3f(1, 0, 0));
			dir[i][1] = m.transformDirection(new Vector3f(0, 1, 0));
			dir[i][2] = m.transformDirection(new Vector3f(0, 0, 1));
		}
		// facce: davanti, sinistra, dietro, destra, nell'ordine in cui la skin le srotola
		float[] start = {u + d, u + d + w, u + d + w + d, u};
		float[] width = {w, d, w, d};
		for (int f = 0; f < 4; f++) {
			int c0 = f;
			int c1 = (f + 1) % 4;
			float sign = f == 0 || f == 3 ? -1 : 1;
			int axis = f % 2 == 0 ? 2 : 0;
			for (int i = 0; i + 1 < rows; i++) {
				Vector3f n0 = new Vector3f(dir[i][axis]).mul(sign);
				Vector3f n1 = new Vector3f(dir[i + 1][axis]).mul(sign);
				float v0 = v + d + (ys[i] - b[1]);
				float v1 = v + d + (ys[i + 1] - b[1]);
				float u0 = start[f];
				float u1 = start[f] + width[f];
				out.quad(new Vector3f[] {ring[i][c0], ring[i][c1], ring[i + 1][c1], ring[i + 1][c0]}, new Vector3f[] {n0, n0, n1, n1},
						new float[] {u0, v0, u1, v0, u1, v1, u0, v1});
			}
		}
		for (int e = 0; e < 2; e++) {
			Vector3f[] r = ring[e == 0 ? 0 : rows - 1];
			Vector3f n = new Vector3f(dir[e == 0 ? 0 : rows - 1][1]).mul(e == 0 ? -1 : 1);
			float u0 = u + d + e * w;
			out.quad(new Vector3f[] {r[0], r[1], r[2], r[3]}, new Vector3f[] {n, n, n, n}, new float[] {u0, v + d, u0 + w, v + d, u0 + w, v, u0, v});
		}
	}
}
