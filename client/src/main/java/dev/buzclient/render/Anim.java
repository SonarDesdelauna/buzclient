package dev.buzclient.render;

/**
 * Valore animato verso un obiettivo con smorzamento esponenziale, indipendente dagli FPS.
 * {@code speed} ≈ quante "costanti di tempo" al secondo: 12 = transizione percepita di ~250 ms.
 */
public final class Anim {
	private float value;
	private float target;
	private final float speed;
	private long last = System.nanoTime();

	public Anim(float initial, float speed) {
		this.value = initial;
		this.target = initial;
		this.speed = speed;
	}

	public Anim target(float t) {
		this.target = t;
		return this;
	}

	public void snap(float v) {
		value = v;
		target = v;
	}

	/** Aggiorna e restituisce il valore corrente. Va chiamato una volta per frame. */
	public float get() {
		long now = System.nanoTime();
		if (value == target) {
			last = now;
			return value;
		}
		float dt = Math.min(0.1f, (now - last) / 1_000_000_000f);
		last = now;
		value += (target - value) * (1f - (float) Math.exp(-speed * dt));
		if (Math.abs(target - value) < 0.0005f) {
			value = target;
		}
		return value;
	}

	public float target() {
		return target;
	}

	/** Curva easeOutCubic per animazioni a durata fissa. */
	public static float easeOutCubic(float t) {
		float u = 1f - Math.clamp(t, 0f, 1f);
		return 1f - u * u * u;
	}
}
