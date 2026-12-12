package dev.buzclient.cosmetic;

import static dev.buzclient.cosmetic.Rarity.COMMON;
import static dev.buzclient.cosmetic.Rarity.EPIC;
import static dev.buzclient.cosmetic.Rarity.LEGENDARY;
import static dev.buzclient.cosmetic.Rarity.MYTHIC;
import static dev.buzclient.cosmetic.Rarity.RARE;

import dev.buzclient.cosmetic.Emote.Dance;
import dev.buzclient.cosmetic.Emote.Prop;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/** I balletti di BuzClient: animazioni originali scritte a mano. */
public final class Emotes {
	private static final Map<String, Emote> ALL = new LinkedHashMap<>();

	private Emotes() {
	}

	public static Collection<Emote> all() {
		return ALL.values();
	}

	public static Emote get(String id) {
		return id == null ? null : ALL.get(id);
	}

	private static void add(String id, String it, String en, Rarity rarity, float bpm, Dance dance) {
		add(id, it, en, rarity, bpm, null, dance);
	}

	private static void add(String id, String it, String en, Rarity rarity, float bpm, Prop prop, Dance dance) {
		// il ritmo si aggiusta perché in 5 secondi ci stia un giro intero di passi: si finisce dove si è cominciato
		float beats = switch (id) {
			case "ascension", "dragon_warrior" -> 8;
			case "superhero", "triple_flip" -> 6;
			case "buz_supreme" -> 12;
			default -> Math.max(4, Math.round(bpm * Emote.SECONDS / 60 / 4) * 4);
		};
		if (ALL.put(id, new Emote(id, it, en, rarity, beats * 60 / Emote.SECONDS, dance, prop)) != null) {
			throw new IllegalStateException("balletto doppio: " + id);
		}
	}

	// ------------------------------------------------------------------ ritmo

	/** Posa chiave. */
	private interface Step {
		void pose(Pose p);
	}

	/** Oscillazione di una battuta. */
	private static float s(float b) {
		return (float) Math.sin(Math.PI * 2 * b);
	}

	/** Oscillazione di due battute: destra, sinistra. */
	private static float h(float b) {
		return (float) Math.sin(Math.PI * b);
	}

	/** Rimbalzo: 0 sulla battuta, 1 a metà. */
	private static float up(float b) {
		return Math.abs(h(b));
	}

	private static Step m(Step step) {
		return p -> {
			step.pose(p);
			p.flip();
		};
	}

	private static Pose key(Step step) {
		Pose p = new Pose().reset();
		step.pose(p);
		return p;
	}

	private static void mix(Pose p, float b, float dur, boolean snap, Step... steps) {
		float w = b / dur;
		w -= (float) Math.floor(w / steps.length) * steps.length;
		int i = Math.min((int) w, steps.length - 1);
		float t = w - i;
		if (snap) {
			// arriva in fretta, va appena oltre e poi tiene la posa
			t = (float) Math.pow(Math.min(1, t / 0.55f), 1.25) - 1;
			t = 1 + 2.1f * t * t * t + 1.1f * t * t;
		} else {
			t = t * t * (3 - 2 * t);
		}
		p.between(key(steps[i]), key(steps[(i + 1) % steps.length]), t);
	}

	/** Una posa a battuta, con passaggi netti. */
	private static void seq(Pose p, float b, Step... steps) {
		mix(p, b, 1, true, steps);
	}

	/** Una posa e la sua immagine allo specchio, una a battuta. */
	private static void alt(Pose p, float b, Step step) {
		mix(p, b, 1, true, step, m(step));
	}

	/** Pose nette che durano {@code dur} battute. */
	private static void hits(Pose p, float b, float dur, Step... steps) {
		mix(p, b, dur, true, steps);
	}

	/** Pose che scorrono una nell'altra. */
	private static void flow(Pose p, float b, float dur, Step... steps) {
		mix(p, b, dur, false, steps);
	}

	/** Posa a un certo punto di un giro di {@code cycle} battute: {@code at} sono gli istanti delle pose. */
	private static void line(Pose p, float b, float cycle, float[] at, Step... steps) {
		float w = b - (float) Math.floor(b / cycle) * cycle;
		int i = 0;
		while (i + 1 < at.length && at[i + 1] <= w) {
			i++;
		}
		float end = i + 1 < at.length ? at[i + 1] : cycle;
		float t = Math.clamp((w - at[i]) / (end - at[i]), 0, 1);
		p.between(key(steps[i]), key(steps[(i + 1) % steps.length]), t * t * (3 - 2 * t));
	}

	private static float[] at(float... v) {
		return v;
	}

	/** Le ginocchia danno il tempo. */
	private static void bounce(Pose p, float b, float amount) {
		p.dip += amount * (0.5f + 0.5f * (float) Math.cos(Math.PI * 2 * b));
	}

	/** Da 0 a 1 in modo morbido tra le battute {@code from} e {@code to} di un ciclo. */
	private static float ramp(float b, float cycle, float from, float to) {
		float w = b - (float) Math.floor(b / cycle) * cycle;
		float t = Math.clamp((w - from) / (to - from), 0, 1);
		return t * t * (3 - 2 * t);
	}

	/** Parabola di un salto tra {@code from} e {@code to}. */
	private static float hop(float b, float cycle, float from, float to) {
		float w = b - (float) Math.floor(b / cycle) * cycle;
		float t = Math.clamp((w - from) / (to - from), 0, 1);
		return 4 * t * (1 - t);
	}

	/** Passo sul posto: i piedi scorrono avanti e indietro e si alzano quando tornano. */
	private static void walk(Pose p, float b, float stride, float lift) {
		float c = (float) Math.cos(Math.PI * b);
		p.rf(2, lift * Math.max(0, h(b)), -stride * c);
		p.lf(2, lift * Math.max(0, -h(b)), stride * c);
	}

	/** Le braccia accompagnano il passo. */
	private static void swing(Pose p, float b, float amount) {
		float c = (float) Math.cos(Math.PI * b);
		p.rh(6.4f, 1.8f + 0.12f * amount * Math.abs(c), 1 + amount * c);
		p.lh(6.4f, 1.8f + 0.12f * amount * Math.abs(c), 1 - amount * c);
	}

	private static Pose guard(Pose p) {
		return p.hands(3.2f, 10.5f, 6).elbows(0.35f, -1, -0.1f);
	}

	private static Pose folded(Pose p) {
		return p.rh(-0.4f, 8.2f, 5.6f).lh(-0.2f, 6.6f, 4.4f).elbows(1, -0.6f, 0.2f);
	}

	// ------------------------------------------------------------------ oggetti

	private static Prop hand(Mesh m) {
		return new Prop(m.build(), false);
	}

	private static Prop bigL() {
		return new Prop(new Mesh().glow(0xFFC62E).box(-1.7f, 0, 0, 1.6f, 7, 1).box(0.1f, -2.7f, 0, 3.4f, 1.6f, 1)
				.glow(0xFFF3B0).box(-1.7f, 0, 0.6f, 0.6f, 6, 0.2f).box(0.1f, -2.7f, 0.6f, 2.6f, 0.6f, 0.2f).build(), true);
	}

	private static Mesh mic() {
		return new Mesh().c(0x2A2A34).cone(0, -1, 0, 0.5f, 0.7f, 4).c(0xAAB4C4).sphere(0, 3.8f, 0, 1.3f);
	}

	private static Mesh torch(int color) {
		return new Mesh().glow(color).cone(0, -1, 0, 0.5f, 0.5f, 10).c(0x2A2A34).cone(0, -2, 0, 0.65f, 0.65f, 2.4f);
	}

	private static Mesh maraca() {
		return new Mesh().c(0x9A6336).cone(0, -1, 0, 0.4f, 0.4f, 4).c(0xE8433C).ball(0, 4.4f, 0, 1.6f, 2, 1.6f).c(0xFFD84A).torus(0, 4.4f, 0, 1.6f, 0.3f);
	}

	private static Mesh bell() {
		return new Mesh().c(0x7A4A2B).cone(0, -1, 0, 0.45f, 0.45f, 3).c(0xFFC63C).cone(0, 2, 0, 2.2f, 1.2f, 2.6f).ball(0, 4.6f, 0, 1.2f, 0.8f, 1.2f).c(0xD99A14).sphere(0, 1.8f, 0, 0.6f);
	}

	private static Mesh snowball() {
		return new Mesh().c(0xF4F9FF).sphere(0, 0, 0, 1.7f);
	}

	private static Mesh trophy() {
		return new Mesh().c(0xFFC63C).cone(0, 0, 0, 1.8f, 1.2f, 0.8f).cone(0, 0.8f, 0, 0.5f, 0.5f, 1.6f).cone(0, 2.4f, 0, 1.2f, 2.4f, 3).box(2.9f, 4, 0, 0.5f, 2, 0.6f).box(-2.9f, 4, 0, 0.5f, 2, 0.6f).glow(0xFFF3B0).star(0, 4, 2.2f, 5, 1, 0.45f, 0.4f);
	}

	private static Mesh guitar() {
		return new Mesh().push().at(2, 1, 2.6f).rot(0, 0, -72).c(0xD8323A).ball(0, -4, 0, 2.8f, 2.6f, 0.8f).ball(0, -1.2f, 0, 2.1f, 1.9f, 0.8f)
				.c(0x3A2416).box(0, 5, 0.3f, 1, 9, 0.6f).box(0, 10, 0.3f, 1.7f, 2, 0.5f).c(0xF4F7FC).box(0, 2, 0.9f, 0.4f, 12, 0.1f).pop();
	}

	static {
		common();
		rare();
		epic();
		legendary();
		mythic();
		fresh();
	}

	// ------------------------------------------------------------------ nuovi

	private static void fresh() {
		add("pop_lock", "Pop and Lock", "Pop and Lock", COMMON, 110, (p, b) -> {
			Step a = p1 -> p1.rh(8, 9, 1).lh(5.6f, 3.4f, 1.4f).elbows(1, 0, 0).body(0, 0, -10).head(0, -20, 0).feet(2.4f, 0);
			Step c = p1 -> p1.rh(5.4f, 8, 6).lh(8, 9, 1).elbows(1, -1, 0).body(0, 0, 10).head(0, 20, 0).feet(2.4f, 0);
			Step d = p1 -> p1.hands(7, 11.6f, 4).elbows(1, -1, 0).body(0, 0, 0).head(-6, 0, 0).feet(2.4f, 0).hip(0, 1);
			seq(p, b, a, c, d, m(d));
		});
		add("pizza_toss", "Pizzaiolo", "Pizza Toss", COMMON, 120, (p, b) -> {
			p.turn(20 * h(b / 4));
			double a = Math.PI * 2 * b;
			p.rh(4 + 3 * (float) Math.cos(a), 18, 3 * (float) Math.sin(a)).elbows(1, -0.6f, 0).lhip().head(-6, 0, 0).feet(2.8f, 0).hip(0, 1.2f);
			bounce(p, b, 1.2f);
		});
		add("star_point", "Indica le Stelle", "Point to the Stars", COMMON, 115, (p, b) -> {
			Step upP = p1 -> p1.rh(7.4f, 19, 3.6f).lhip().body(-4, -10, 0).head(-12, 10, -8).hip(-1.6f, 0.4f).rf(3, 0, 1).lf(2, 0, -1);
			Step downP = p1 -> p1.rh(-1.6f, 3, 5.4f).lhip().body(8, 8, 0).head(10, -12, 6).hip(1.6f, 1.4f).rf(3, 0, 1).lf(2, 0, -1);
			seq(p, b, upP, downP);
		});
		add("clap_slide", "Scivola e Batti", "Clap Slide", COMMON, 120, (p, b) -> {
			float w = h(b / 2);
			float clap = up(b);
			p.x = 3.2f * w;
			p.rf(2.6f + 1.4f * clap, 0, 0).lf(2.6f + 1.4f * clap, 0, 0).hip(0, 1.2f * (1 - clap));
			p.hands(0.8f + 4 * clap, 10.4f, 6.4f).elbows(1, -0.6f, -0.4f).head(-4, 10 * w, 6 * w).body(4, 6 * w, 0);
		});
		add("seaweed", "Alga Marina", "Seaweed", COMMON, 100, (p, b) -> {
			float w = s(b / 2);
			p.rh(13, 13 + 3 * w, 1).lh(13, 13 - 3 * w, 1).elbows(0.2f, -1 + 1.6f * w, 0).body(0, -10 * w, 0).head(0, 0, 14 * w).hip(1.2f * w, 0.6f).feet(2.6f, 0);
			bounce(p, b, 0.6f);
		});
		add("star_jumps", "Stella Saltellante", "Star Jumps", COMMON, 120, (p, b) -> {
			float o = up(b);
			p.jump(3 * (float) Math.abs(s(b)));
			p.rf(1.9f + 3.2f * o, 0, 0).lf(1.9f + 3.2f * o, 0, 0);
			p.hands(6 + 4 * o, 1 + 18 * o, 0.6f).elbows(1, -0.3f, 0).head(-6 * o, 0, 0);
		});
		add("karate", "Mossa di Karate", "Karate Chop", COMMON, 100, (p, b) -> {
			Step guard = p1 -> p1.rh(3, 9, 6.6f).lh(4, 11, 4).elbows(1, -0.6f, -0.4f).feet(3.6f, 1.8f).knees(0.4f, 0, 1).hip(0, 2.2f).body(6, 0, -20).head(0, 20, 0);
			Step chop = p1 -> p1.rh(7, 12, 10).lhip().feet(3.6f, 1.8f).knees(0.4f, 0, 1).hip(0, 2.6f).body(14, 0, 14).head(6, -6, 0);
			Step kick = p1 -> p1.rh(3, 10, 5).lh(10, 9, -2).rf(2, 7.4f, 8).lf(2.6f, 0, -1).hip(0, 0.6f).body(-10, 0, 0).head(10, 0, 0);
			seq(p, b, guard, chop, guard, kick);
		});
		add("hip_circles", "Giro di Fianchi", "Hip Circles", COMMON, 90, (p, b) -> {
			double a = Math.PI * b;
			p.hip(2.2f * (float) Math.cos(a), 1.2f);
			p.hipZ = 1.6f * (float) Math.sin(a);
			float w = h(b / 2);
			p.rh(10.4f, 10.8f + 2 * w, 3).lh(10.4f, 10.8f - 2 * w, 3).elbows(0.3f, -1 + w, 0).body(0, -6 * (float) Math.cos(a), 0).head(0, 12 * w, 0).feet(2.8f, 0);
		});
		add("fist_pump", "Vittoria!", "Victory!", COMMON, 125, (p, b) -> {
			float u = up(b);
			p.rh(5.4f, 14 + 5 * u, 2.6f).elbows(1, -0.5f, 0).lhip().body(-6 * u, 0, -6).head(-14 * u, 0, -8).feet(3, 0).hip(0, 1.4f * (1 - u)).jump(1.8f * u);
		});
		add("airplane", "Aeroplanino", "Airplane", COMMON, 90, (p, b) -> {
			float w = h(b / 2);
			p.turn(40 * h(b / 4));
			p.hands(13.4f, 10 + 0 * w, 0).elbows(0.2f, -1, 0).body(14, -22 * w, 0).head(-12, 0, 10 * w).rf(2.4f, 0.4f * up(b), 1.4f).lf(2.4f, 0, -1.4f).hip(-1.6f * w, 1.2f);
			p.x = 2.4f * w;
		});
	}

	// ------------------------------------------------------------------ comuni

	private static void common() {
		add("wave", "Ciao Ciao", "Wave", COMMON, 110, (p, b) -> {
			p.rh(10 + 2.2f * s(b), 16.2f, 2).body(0, -5, 0).head(-4, 0, 10 + 3 * h(b)).hip(-1.2f, 0.5f);
			p.r.pole(1, -0.8f, 0);
			p.lhip();
			bounce(p, b, 0.5f);
		});
		add("clap", "Applauso", "Clap", COMMON, 150, (p, b) -> {
			float c = 1 - up(b);
			p.hands(5.4f - 4 * c, 9.2f + 1.6f * h(b / 4), 6.2f).elbows(1, -0.7f, 0).body(2 + 3 * c, 4 * h(b / 2), 0).head(-4 + 6 * c, 0, 5 * h(b / 2)).hip(1.2f * h(b / 2), 0.3f);
			bounce(p, b, 0.8f);
		});
		add("twerk", "Twerk", "Twerk", COMMON, 120, (p, b) -> {
			// visto da dietro, mani sulle ginocchia: il bacino rimbalza a tempo doppio, poi scende e risale
			float pop = s(b * 2);
			float low = ramp(b, 8, 4, 5) - ramp(b, 8, 7, 8);
			p.turn = -28 + 6 * h(b / 2);
			p.feet(5.2f, 0).knees(0.5f, 0, 1);
			p.hip(1.8f * h(b) * (1 - low), 2.6f + 2.2f * low - 0.9f * pop);
			p.hipZ = -2.2f - 1.3f * pop;
			p.body(52 + 17 * pop, 0, 0).head(-30 - 10 * pop, -42, 0);
			p.handsFixed = true;
			p.hands(5.4f, -3.4f - low, 5.6f).elbows(1, 0.4f, 0);
		});
		add("bow", "Inchino", "Bow", COMMON, 60, (p, b) -> {
			Step up = p1 -> p1.feet(2, 0);
			Step down = p1 -> p1.rh(0.5f, 6, 4.6f).lh(8.5f, 5, -5).body(54, 0, 0).head(12, 0, 0).rf(2.2f, 0, 3.4f).lf(2.4f, 0, -2.6f).hip(0, 1.4f);
			line(p, b, 4, at(0, 0.9f, 2.6f, 3.4f), up, down, down, up);
		});
		add("salute", "Saluto Militare", "Salute", COMMON, 60, (p, b) -> {
			Step rest = p1 -> p1.feet(1.9f, 0).hands(6, 1, 0.4f);
			Step hit = p1 -> {
				p1.feet(1.9f, 0).rh(4.6f, 15.3f, 4.4f).lh(6, 1, 0.2f).head(-5, 0, 0).body(-3, 0, 0);
				p1.r.pole(1, 0.1f, 0);
			};
			line(p, b, 4, at(0, 0.4f, 3.2f, 3.6f), rest, hit, hit, rest);
		});
		add("facepalm", "Facepalm", "Facepalm", COMMON, 70, (p, b) -> {
			p.rh(1.2f, 14.6f, 6.2f).lh(0.5f, 6, 4.6f).body(12, 0, 0).head(22, 9 * h(b), 0).hip(1, 0.8f);
			p.r.pole(0.5f, -1, 0.3f);
			p.l.pole(1, -0.5f, 0);
		});
		add("shrug", "Boh", "Shrug", COMMON, 70, (p, b) -> {
			Step no = p1 -> p1.feet(2.4f, 0);
			Step boh = p1 -> p1.hands(10.4f, 7.6f, 4.2f).elbows(-0.2f, -1, -0.4f).feet(2.4f, 0).head(-6, 0, 16).body(-4, 4, 0).hip(1.4f, 0.4f);
			line(p, b, 3, at(0, 0.5f, 1.8f, 2.3f), no, boh, boh, no);
		});
		add("thumbs_up", "Pollice Su", "Thumbs Up", COMMON, 90, (p, b) -> {
			hits(p, b, 1, p1 -> p1.rh(4.6f, 10.6f, 8.2f).lhip().head(8, 0, 6).body(5, 0, -8).hip(-1, 0.6f), p1 -> p1.rh(5, 9.2f, 6.4f).lhip().head(-4, 0, 6).body(0, 0, -4).hip(-1, 0.2f));
		});
		add("point", "Proprio Tu!", "You There!", COMMON, 80, (p, b) -> {
			hits(p, b, 1, p1 -> p1.rh(4.4f, 11, 8.9f).lhip().body(7, 0, -16).head(2, 14, 0).rf(2.4f, 0, 3).lf(2.4f, 0, -2.4f).hip(0, 1.2f), p1 -> p1.rh(5.4f, 11, 4.4f).lhip().body(-2, 0, -4).head(-4, 0, 6).rf(2.4f, 0, 3).lf(2.4f, 0, -2.4f).hip(0, 0.4f));
		});
		add("cheer", "Evviva", "Cheer", COMMON, 130, (p, b) -> {
			float u = up(b);
			p.hands(6.5f + 2.6f * u, 14.6f + 3.8f * u, 1.6f).elbows(1, -0.4f, -0.2f).head(-12 * u, 0, 8 * h(b / 2)).jump(5.5f * u);
			p.rf(2.2f + 1.6f * u, 0, -1.6f * u).lf(2.2f + 1.6f * u, 0, -1.6f * u).hip(0, 1.8f * (1 - u));
		});
		add("sad", "Tristezza", "Sadness", COMMON, 50, (p, b) -> {
			p.body(16 + 2 * h(b), 3 * h(b / 2), 0).head(30, 7 * h(b), 0).hands(5.8f, 1, 2.6f).feet(1.8f, 0).hip(0.8f * h(b / 2), 0.8f);
		});
		add("sit", "Seduto", "Sit Down", COMMON, 40, (p, b) -> {
			p.rf(2.6f, 10.2f, 11.6f).lf(3.2f, 10, 6.6f).body(-14 + 1.5f * h(b), 0, 0).head(8, 10 * h(b / 2), 5 * h(b / 2));
			p.hands(8, -0.4f, -6.6f).elbows(0.4f, 0, -1);
			p.handsFixed = true;
		});
		add("jumping_jacks", "Jumping Jack", "Jumping Jacks", COMMON, 120, (p, b) -> {
			float o = 0.5f - 0.5f * (float) Math.cos(Math.PI * b);
			float a = o * 2.5f - 1.15f;
			p.hands(6 + 8.9f * (float) Math.cos(a) * (o > 0.85f ? 0.9f : 1), 10 + 8.9f * (float) Math.sin(a), 0.6f).elbows(0.3f, -0.4f, -1);
			p.feet(2 + 4.4f * o, 0).jump(3 * up(b)).hip(0, 0.4f);
		});
		add("march", "Marcia", "March", COMMON, 110, (p, b) -> {
			alt(p, b, p1 -> p1.rf(2, 6.4f, 4.4f).lf(1.9f, 0, 0).rh(6.2f, 3, -4.6f).lh(4.6f, 8.6f, 6).body(-2, 0, 5).head(-4, 0, 0));
		});
		add("side_step", "Due Passi", "Two Step", COMMON, 110, (p, b) -> {
			Step out = p1 -> p1.rf(5, 0, 0.6f).lf(2, 0, 0).hip(2.2f, 1.4f).body(4, 5, 8).rh(8, 6.6f, 4).lh(3.4f, 7.4f, 6).head(0, 10, 4);
			Step in = p1 -> p1.rf(2, 0, 0).lf(0.8f, 0.8f, 0.6f).hip(1.2f, 0.2f).body(0, -3, 0).hands(5, 5.6f, 5).head(-3, 0, -4);
			seq(p, b, out, in, m(out), m(in));
			p.x -= 1.5f * h(b / 2);
			bounce(p, b, 0.6f);
		});
		add("head_bang", "Headbang", "Headbang", COMMON, 150, (p, b) -> {
			float d = 0.5f + 0.5f * (float) Math.cos(Math.PI * 2 * b);
			p.body(4 + 26 * d, 0, 0).head(-14 + 44 * d, 0, 0).rf(3, 0, 3).lf(3, 0, -3).hip(0, 1.6f + 0.8f * d);
			p.rh(5.6f, 6.6f + 2 * d, 6).lhip();
		});
		add("twist", "Twist", "The Twist", COMMON, 140, (p, b) -> {
			float w = h(b);
			float low = 0.5f - 0.5f * (float) Math.cos(Math.PI * b / 4);
			p.turn(24 * w).body(8, 0, -46 * w).head(0, 20 * w, 0).feet(2.6f, 0.6f).hip(0, 1.4f + 3.4f * low);
			p.rh(6.4f, 7, 5 + 2 * w).lh(6.4f, 7, 5 - 2 * w).elbows(1, -0.8f, -0.4f);
		});
		add("hands_up", "Su le Mani", "Hands Up", COMMON, 125, (p, b) -> {
			float w = h(b);
			p.rh(6.8f + 2.4f * w, 18, 1).lh(6.8f - 2.4f * w, 18, 1).elbows(1, -0.3f, 0).body(0, 8 * w, 0).head(-8, 0, -6 * w).hip(-1.8f * w, 0.2f).feet(3.2f, 0);
			bounce(p, b, 1.6f);
		});
		add("push_up", "Flessioni", "Push-ups", COMMON, 55, (p, b) -> {
			float d = 0.5f - 0.5f * (float) Math.cos(Math.PI * 2 * b);
			float arm = 8.8f - 4.4f * d;
			p.pitch = 90 - (float) Math.toDegrees(Math.atan((arm - 0.4f) / 21));
			p.handsFixed = true;
			p.hands(7.4f, 9.2f, arm).elbows(1, -0.5f, -0.6f).rf(1.9f, 0, 0).lf(1.9f, 0, 0).head(-38, 0, 0);
		});
		add("squat", "Squat", "Squats", COMMON, 60, (p, b) -> {
			float d = 0.5f - 0.5f * (float) Math.cos(Math.PI * 2 * b);
			p.feet(3.6f, 0).knees(0.4f, 0, 1).hip(0, 5.6f * d).body(32 * d, 0, 0).head(-24 * d, 0, 0).hands(5.6f - 1.6f * d, 3 + 8 * d, 2 + 6.4f * d);
			p.hipZ = -4.2f * d;
		});
		add("chicken", "Il Ballo del Pollo", "Chicken Dance", COMMON, 130, (p, b) -> {
			float f = up(b * 2);
			p.hands(5.6f + 1.6f * f, 8 + 1.6f * f, 1.6f).elbows(1, -0.9f + 1.5f * f, -0.4f).body(18, 0, 0).feet(3, 0).hip(0, 1.4f + 1.4f * (0.5f - 0.5f * (float) Math.cos(Math.PI * b / 2)));
			p.hipZ = -1.4f;
			p.head(-12 + 14 * s(b * 2), 0, 0).turn(16 * h(b / 2));
		});
		add("shy", "Timidezza", "Shy", COMMON, 70, (p, b) -> {
			float w = h(b / 2);
			p.hands(1.3f, 1.6f + 0.4f * s(b), 4.8f).elbows(1, 0, -0.2f).body(5, 0, 16 * w).head(16, -10 * w, 12).hip(0.8f * w, 0.4f).rf(1.4f, 0, 1.4f + 1.2f * up(b)).lf(1.8f, 0, 0);
		});
		add("cold", "Che Freddo!", "Brrr!", COMMON, 420, (p, b) -> {
			folded(p).body(16, 0, 1.6f * s(b)).head(12, 3 * s(b), 0).feet(1.6f, 0).knees(-0.4f, 0, 1).hip(0.3f * s(b), 1.7f);
		});
		add("swim", "Stile Libero", "Freestyle", COMMON, 80, (p, b) -> {
			double a = Math.PI * b;
			p.body(40, 0, 14 * h(b)).head(-30, 34 * Math.max(0, h(b)), 0).feet(2.4f, 2).hip(0, 1.4f);
			p.rh(6.6f, 10 + 8.4f * (float) Math.cos(a), 8.4f * (float) Math.sin(a)).lh(6.6f, 10 - 8.4f * (float) Math.cos(a), -8.4f * (float) Math.sin(a)).elbows(1, 0.3f, 0);
		});
		add("zombie", "Passo dello Zombie", "Zombie Shuffle", COMMON, 70, (p, b) -> {
			walk(p, b, 2.4f, 1.4f);
			p.rh(5, 10.8f + 0.8f * h(b), 8.6f).lh(5, 9.4f - 0.8f * h(b), 8).elbows(0.3f, -1, 0).body(8, 8 * h(b), 6 * h(b)).head(-4, 0, 18).hip(-1.2f * h(b), 0.8f);
		});
		add("driving", "Al Volante", "Steering Wheel", COMMON, 90, (p, b) -> {
			float w = h(b / 2);
			p.hip(0, 4.6f).rf(2.8f, 0.3f * up(b), 5.6f).lf(2.8f, 0, 5).body(-8, 10 * w, 0).head(4, 14 * w, -6 * w);
			p.hipZ = -2.4f;
			p.rh(3.6f, 8.6f - 2.4f * w, 6.4f).lh(3.6f, 8.6f + 2.4f * w, 6.4f).elbows(1, -0.8f, 0);
		});
		add("sleepy", "Pisolino", "Nap Time", COMMON, 40, (p, b) -> {
			p.pitch = -90;
			p.hands(3, 18.4f, -4.4f).elbows(1, 0.2f, 0).body(1.5f + 1.5f * h(b), 0, 0).head(4, 14, 0).rf(2.2f, 3.6f, 3).lf(2, 0, 0);
		});
		add("jingle", "Scampanellata", "Jingle Bell", COMMON, 160, hand(bell()), (p, b) -> {
			p.rh(7.6f + 1.8f * s(b), 13.4f, 5).lhip().head(0, 0, 9 * h(b)).body(0, 5 * h(b), 0).hip(1.6f * h(b), 0.2f).feet(2.6f, 0);
			p.r.pole(0.8f, -1, 0);
			bounce(p, b, 1.2f);
		});
		add("snow_angel", "Angelo di Neve", "Snow Angel", COMMON, 60, (p, b) -> {
			float d = 0.5f - 0.5f * (float) Math.cos(Math.PI * 2 * b);
			float a = -1 + 2.1f * d;
			p.pitch = -90;
			p.hands(6 + 8.9f * (float) Math.cos(a), 10 + 8.9f * (float) Math.sin(a), 0).feet(2 + 4 * d, 0);
		});
		add("peekaboo", "Cucù!", "Peekaboo", COMMON, 80, (p, b) -> {
			Step hide = p1 -> p1.hands(1.7f, 14.8f, 6.2f).elbows(0.5f, -1, 0).body(12, 0, 0).head(12, 0, 0).hip(0, 1.8f);
			Step show = p1 -> p1.hands(9.6f, 14.6f, 4).elbows(0.4f, -1, 0).body(-4, 0, 0).head(-8, 0, 10).feet(2.8f, 0);
			hits(p, b, 2, hide, show);
			p.jump(3 * hop(b, 4, 2, 2.8f));
		});
		add("air_drums", "Batteria Immaginaria", "Air Drums", COMMON, 160, (p, b) -> {
			p.rh(5 - 1.6f * h(b / 4), 6.4f + 3.4f * Math.max(0, h(b)), 6.6f).lh(5 + 1.6f * h(b / 4), 6.4f + 3.4f * Math.max(0, -h(b)), 6.6f).elbows(1, -1, -0.2f);
			p.body(6, 0, 8 * h(b / 4)).head(4 + 10 * s(b), 8 * h(b / 4), 0).hip(0, 3).rf(3.6f, 0, 3.6f).lf(3.6f, 0, 3);
			p.hipZ = -2;
		});
	}

	// ------------------------------------------------------------------ rari

	private static void rare() {
		add("disco_point", "Febbre da Discoteca", "Disco Fever", RARE, 118, (p, b) -> {
			Step high = p1 -> p1.rh(11, 17.4f, 1.6f).lhip().body(-3, -10, 8).head(-10, 26, 0).rf(5, 0, 0.8f).lf(2.2f, 0, 0).hip(-2, 1.2f);
			Step low = p1 -> p1.rh(-0.2f, 3.4f, 6).lhip().body(6, 8, -16).head(8, -20, 0).rf(5, 0, 0.8f).lf(2.2f, 0, 0).hip(2, 1.8f);
			hits(p, b, 1, high, low, high, low, m(high), m(low), m(high), m(low));
		});
		add("robot", "Il Robot", "The Robot", RARE, 100, (p, b) -> {
			hits(p, b, 1,
				p1 -> p1.rh(6.2f, 6, 5).lh(6.2f, 1.2f, 0.4f).head(0, 0, 0),
				p1 -> p1.rh(6.2f, 6, 5).lh(6.2f, 14, 5).head(0, 34, 0).body(0, 0, 14),
				p1 -> p1.rh(11, 5.6f, 0.4f).lh(11, 14.6f, 0.4f).elbows(1, 0, 0).head(0, -34, 0).body(0, 0, 0),
				p1 -> p1.rh(11, 14.6f, 0.4f).lh(11, 5.6f, 0.4f).elbows(1, 0, 0).head(0, 34, 0).body(0, 10, 0),
				p1 -> p1.hands(5, 10, 8.6f).head(0, 0, 0).body(0, 0, -20),
				p1 -> p1.hands(5, 10, 8.6f).head(0, 0, 0).body(0, 0, 20),
				p1 -> p1.hands(6.2f, 6, 5).body(24, 0, 0).head(10, 0, 0).hip(0, 1.6f),
				p1 -> p1.hands(6.2f, 1.2f, 0.4f).head(0, 0, 0));
		});
		add("floss_like", "Filo Interdentale", "Side Swish", RARE, 130, (p, b) -> {
			// tutte e due le braccia tese dalla stessa parte, il bacino dall'altra
			float d = h(b * 2);
			int half = (int) Math.floor(b * 2 + 0.5f) % 4;
			float front = half == 0 || half == 3 ? 4.6f : -4.4f;
			p.rh(6 + 4.8f * d, 2.4f, front).lh(6 - 4.8f * d, 2.4f, d > 0 ? front : 4.6f).elbows(0.2f, 0, -1);
			if (d < 0) {
				p.r.z = 4.6f;
				p.l.z = front;
			}
			p.hip(-2.6f * d, 0.9f).feet(3, 0).body(0, -6 * d, 0).head(0, 0, 3 * d);
		});
		add("running_man", "Running Man", "Running Man", RARE, 120, (p, b) -> {
			// il ginocchio sale, poi il piede scivola indietro mentre l'altro torna sotto
			Step lift = p1 -> p1.rf(2, 6, 4.6f).lf(2, 0, -1).hands(5.2f, 8.4f, 6).elbows(0.7f, -1, -0.5f).body(6, 0, 0);
			Step land = p1 -> p1.rf(2, 0, 4.2f).lf(2, 0, -4.4f).hands(5.8f, 4.8f, 2).elbows(0.7f, -0.3f, -1).body(13, 0, 0).hip(0, 1.2f);
			hits(p, b, 0.5f, lift, land, m(lift), m(land));
		});
		add("charleston", "Charleston", "Charleston", RARE, 150, (p, b) -> {
			Step a = p1 -> p1.rf(2, 3, 8.6f).lf(2, 0, 0).rh(6.6f, 4, -4.6f).lh(5, 7.6f, 6.6f).body(-5, 0, 8).hip(0, 0.6f);
			Step c = p1 -> p1.rf(2.2f, 0, 0).lf(2.2f, 0, 0).hands(8.4f, 5, 1).hip(0, 1.8f);
			Step d = p1 -> p1.rf(2, 0, 0).lf(2, 3.4f, -7).rh(5, 7.6f, 6.6f).lh(6.6f, 4, -4.6f).body(20, 0, -8).head(-14, 0, 0).hip(0, 1);
			seq(p, b, a, c, d, c, m(a), c, m(d), c);
		});
		add("macarena_style", "Estate Infinita", "Endless Summer", RARE, 105, (p, b) -> {
			float w = h(b);
			seq(p, b,
				p1 -> p1.rh(5, 10, 8.8f).lh(6.4f, 1.6f, 1),
				p1 -> p1.hands(5, 10, 8.8f),
				p1 -> p1.rh(-0.6f, 9.6f, 5.2f).lh(5, 10, 8.8f),
				p1 -> p1.rh(-0.6f, 9.8f, 5.8f).lh(-0.4f, 7.6f, 4.6f),
				p1 -> p1.rh(4.8f, 14.4f, -3.6f).lh(-0.4f, 7.6f, 4.8f),
				p1 -> p1.hands(4.8f, 14.4f, -3.6f).elbows(1, 0.4f, 0.3f),
				p1 -> p1.rhip().lh(4.8f, 14.4f, -3.6f),
				p1 -> p1.rhip().lhip());
			p.hip(2 * w, 0.8f).feet(3, 0).body(0, -5 * w, 0).head(0, 0, 4 * w);
		});
		add("can_can", "Can Can", "Can-Can", RARE, 150, (p, b) -> {
			Step knee = p1 -> p1.rf(2, 6.6f, 3.6f).lf(1.9f, 0, 0).rhip().lhip().body(2, 0, 0);
			Step down = p1 -> p1.feet(2, 0).rhip().lhip().hip(0, 1.6f);
			Step kick = p1 -> p1.rf(2, 13.4f, 11).lf(1.9f, 0, 0).rhip().lhip().body(-10, 0, 0).head(-6, 0, 0);
			seq(p, b, knee, down, kick, down, m(knee), down, m(kick), down);
			p.jump(1.6f * up(b));
		});
		add("air_guitar", "Chitarra Rock", "Rock Guitar", RARE, 140, hand(guitar()), (p, b) -> {
			float w = h(b / 4);
			p.rh(2.6f, 2.8f + 1.4f * s(b), 5).lh(9, 10 + 1.4f * w, 5.6f).body(-10 + 5 * s(b), 4 * w, -6).head(8 + 18 * s(b), -10, 0).rf(4.4f, 0, 2.6f).lf(3.6f, 0, -2.6f).hip(1.4f * w, 2.2f);
			p.r.pole(1, 0, -0.5f);
			p.l.pole(0.3f, -1, 0);
		});
		add("singer", "Popstar", "Pop Star", RARE, 100, hand(mic()), (p, b) -> {
			hits(p, b, 2,
				p1 -> p1.lh(13.4f, 12, 3).rf(2.4f, 0, 2).lf(2.6f, 0, -1.6f).body(-4, 6, 0).head(-10, -16, 0).hip(1.6f, 0.8f),
				p1 -> p1.lh(8, 18, 1).body(-8, -6, 0).head(-16, 0, 0).feet(3, 0).hip(-1.6f, 0.4f),
				p1 -> p1.lh(2, 6.6f, 5.2f).body(10, 0, 0).head(4, 0, 8).feet(3, 0).hip(0, 1.8f),
				p1 -> p1.lh(7, 9, 8).body(2, 0, 12).head(-4, -10, 0).rf(2.4f, 0, -1.6f).lf(2.6f, 0, 2.4f).hip(-1, 0.8f));
			p.rh(3, 11.8f, 6.6f);
			p.r.pole(0.8f, -1, 0);
			bounce(p, b, 0.8f);
		});
		add("glow_sticks", "Rave", "Rave", RARE, 145, hand(torch(0x55FFB0)), (p, b) -> {
			double a = Math.PI * b;
			p.rh(7.4f + 2.6f * (float) Math.cos(a), 12.4f + 3 * (float) Math.sin(a), 5).lh(7.4f - 2.6f * (float) Math.cos(a), 12.4f + 3 * (float) Math.sin(a), 5).elbows(0.8f, -1, 0);
			p.body(4, 5 * h(b), 0).head(6 * s(b), 0, 5 * h(b)).jump(2.6f * up(b)).rf(2.4f, 2.4f * Math.max(0, h(b)), -1.4f * Math.max(0, h(b))).lf(2.4f, 2.4f * Math.max(0, -h(b)), -1.4f * Math.max(0, -h(b)));
		});
		add("maracas", "Maracas", "Maracas", RARE, 135, hand(maraca()), (p, b) -> {
			float w = h(b);
			float q = up(b * 2);
			p.rh(6.8f, 8 + 2.4f * q, 6).lh(6.8f, 10.4f - 2.4f * q, 6).elbows(1, -1, -0.3f).hip(2.6f * w, 1).feet(3, 0).body(2, -8 * w, 10 * w).head(0, 0, 6 * w);
		});
		add("snowball_fight", "Palle di Neve", "Snowball Fight", RARE, 90, hand(snowball()), (p, b) -> {
			Step wind = p1 -> p1.rh(7, 14, -6).lh(6.4f, 11, 7).body(-12, 0, 36).head(-2, -30, 0).rf(3, 0, -3.6f).lf(2.4f, 3.4f, 4.4f).hip(1.4f, 1.6f);
			Step thrown = p1 -> p1.rh(1.4f, 6.4f, 7.4f).lh(6.6f, 4, -4).body(26, 0, -26).head(-16, 20, 0).rf(3, 0.6f, -4.4f).lf(2.6f, 0, 4).hip(-1, 2);
			line(p, b, 2, at(0, 0.95f, 1.2f, 1.5f), thrown, wind, thrown, thrown);
		});
		add("penguin_walk", "Passo del Pinguino", "Penguin Waddle", RARE, 120, (p, b) -> {
			float w = h(b);
			p.roll = -11 * w;
			p.hands(9.6f, 3.2f + 0.8f * up(b), 0).elbows(0.3f, 0.2f, -1).head(-4, 10 * h(b / 4), 8 * w).rf(2, 1.6f * Math.max(0, -w), 0).lf(2, 1.6f * Math.max(0, w), 0);
			p.turn(12 * h(b / 2));
		});
		add("ski", "Slalom", "Slalom", RARE, 80, (p, b) -> {
			float w = h(b);
			p.roll = 16 * w;
			p.turn(20 * w).body(34, 0, -16 * w).head(-26, 8 * w, 0).rf(2, 0, 0.8f * w).lf(2, 0, -0.8f * w).hip(0, 4 + 0.8f * (float) Math.cos(Math.PI * 2 * b));
			p.hipZ = -2.6f;
			p.hands(7.6f, 6.4f, 5.4f).elbows(1, -0.6f, -0.6f);
		});
		add("ice_skate", "Pattinaggio", "Ice Skating", RARE, 70, (p, b) -> {
			Step glide = p1 -> p1.rf(2, 0, 0).lf(5, 4.6f, -8.6f).hip(0, 2).body(30, 6, 12).head(-20, 0, 0).rh(6.6f, 4, -5.4f).lh(8, 10, 6.4f);
			flow(p, b, 1, glide, m(glide));
			p.x -= 5 * (float) Math.cos(Math.PI * b);
		});
		add("cowboy", "Yeehaw", "Yeehaw", RARE, 130, (p, b) -> {
			double a = Math.PI * 2 * b;
			p.feet(4.8f, 0).knees(0.8f, 0, 1).hip(0, 2.8f + 1.4f * (float) Math.cos(a)).lh(1.6f, 6, 6).rh(7 + 2.6f * (float) Math.sin(a), 17.6f, 2 * (float) Math.cos(a)).elbows(1, -0.4f, 0).body(6 + 5 * (float) Math.cos(a), 0, 0).head(-6, 0, 5 * h(b / 2));
		});
		add("hula", "Hula Hawaiano", "Hula", RARE, 80, (p, b) -> {
			float w = h(b);
			Step right = p1 -> p1.rh(13, 9.6f, 4).lh(0.6f, 9, 6).head(0, 26, 0);
			hits(p, b, 4, right, m(right));
			p.r.y += 0.9f * s(b);
			p.l.y += 0.9f * s(b + 0.25f);
			p.hip(2.8f * w, 1.6f).feet(2.8f, 0).body(0, -10 * w, 0);
			p.hipZ = 1.2f * (float) Math.cos(Math.PI * b);
		});
		add("boxing", "Pugile", "Boxer", RARE, 150, (p, b) -> {
			Step ready = p1 -> guard(p1).rf(2.6f, 0, -2.6f).lf(2.6f, 0, 2.6f).body(10, 0, 14).head(6, -10, 0).hip(0, 1.8f);
			Step jab = p1 -> {
				ready.pose(p1);
				p1.lh(3, 11, 8.9f).body(12, 0, 30).head(6, -24, 0);
			};
			Step cross = p1 -> {
				ready.pose(p1);
				p1.rh(2.4f, 11, 8.9f).body(16, 0, -32).head(6, 24, 0).hip(0, 2.4f);
			};
			Step hook = p1 -> {
				ready.pose(p1);
				p1.lh(-0.6f, 11.6f, 6.6f).body(10, -6, 40).head(4, -28, 0);
				p1.l.pole(1, 0.5f, 0);
			};
			hits(p, b, 1, ready, jab, ready, jab, cross, ready, hook, ready);
			p.jump(0.8f * up(b));
		});
		add("kung_fu", "Arte Marziale", "Martial Arts", RARE, 80, (p, b) -> {
			hits(p, b, 1,
				p1 -> p1.rh(3.4f, 11, 7.4f).lh(5.6f, 5, 2.6f).rf(4, 0, 3).lf(4, 0, -3).hip(0, 3.6f).body(6, 0, -12).head(0, 10, 0),
				p1 -> p1.rh(5.6f, 5, 2.6f).lh(3, 10.4f, 8.8f).rf(4, 0, 3).lf(4, 0, -3).hip(0, 4).body(8, 0, 24).head(0, -20, 0),
				p1 -> p1.rf(2.4f, 7, 3.4f).lf(2, 0, 0).hands(9.4f, 15, 1).elbows(1, -0.2f, 0).hip(-0.6f, 0.4f),
				p1 -> p1.rf(3, 11.6f, 11.4f).lf(2, 0, 0).rh(7.4f, 4, -4).lh(3, 10.4f, 6.2f).hip(-0.6f, 0.4f).body(-14, 0, 0).head(8, 0, 0),
				p1 -> p1.rf(2.4f, 7, 3.4f).lf(2, 0, 0).hands(9.4f, 15, 1).elbows(1, -0.2f, 0).hip(-0.6f, 0.4f),
				p1 -> p1.rf(6, 0, 0).lf(6, 0, 0).knees(0.8f, 0, 1).hip(0, 4.8f).rh(14.8f, 10, 0).lh(1, 9, 5.6f).head(0, 60, 0),
				p1 -> p1.rf(6, 0, 0).lf(6, 0, 0).knees(0.8f, 0, 1).hip(0, 4.8f).lh(14.8f, 10, 0).rh(1, 9, 5.6f).head(0, -60, 0),
				p1 -> p1.hands(1, 9.4f, 6).elbows(1, -0.3f, 0).feet(2, 0).head(8, 0, 0));
		});
		add("lasso", "Il Lazo", "Lasso", RARE, 125, (p, b) -> {
			float w = b - (float) Math.floor(b / 8) * 8;
			float a = w < 6 ? -54 + 18 * ((float) Math.floor(w) + Math.min(1, (w - (float) Math.floor(w)) * 2.4f)) : 54 - 108 * ramp(b, 8, 6, 8);
			p.turn(a * 0.4f).body(4, 0, a * 0.6f).head(0, 0, 0).rh(5, 10.6f, 8.8f).lh(4, 14, -3.4f).feet(3, 0).hip(0, 0.8f);
			p.l.pole(1, 0.4f, 0.2f);
			bounce(p, b, 1);
		});
		add("shopping_cart", "Carrello della Spesa", "Shopping Cart", RARE, 110, (p, b) -> {
			hits(p, b, 1, p1 -> p1.hands(4.6f, 7, 7.4f).body(10, 0, 0), p1 -> p1.rh(12.6f, 13, 4).lh(4.6f, 7, 7.4f).body(2, 4, 18).head(-6, 34, 0), p1 -> p1.rh(4, 4, 7.6f).lh(4.6f, 7, 7.4f).body(20, 0, -6).head(10, 0, 0), p1 -> p1.hands(4.6f, 7, 7.4f).body(10, 0, 0));
			walk(p, b, 3, 2);
		});
		add("typewriter", "Macchina da Scrivere", "Typewriter", RARE, 120, (p, b) -> {
			float w = b - (float) Math.floor(b / 4) * 4;
			float x = w < 3.4f ? -5 + 10 * w / 3.4f : 5 - 10 * ramp(b, 4, 3.4f, 4);
			p.x = -x;
			p.hands(3, 6.4f, 6.8f).elbows(1, -0.8f, -0.4f).body(8, 0, 0).head(8, -x * 5, 0).hip(0, 1);
			p.r.y += 1.2f * Math.max(0, h(b * 4));
			p.l.y += 1.2f * Math.max(0, -h(b * 4));
			p.rf(2 + 1.4f * up(b * 2), 0, 0).lf(2 + 1.4f * up(b * 2 + 0.5f), 0, 0);
		});
		add("moon_walk", "Passo Lunare", "Moonwalk", RARE, 90, (p, b) -> {
			// un piede scivola piatto, l'altro resta piegato sulla punta
			Step slide = p1 -> p1.rf(2, 0, 4).lf(2, 0, -3.4f).hip(0, 1).body(8, 0, 0).head(14, 0, 0).rh(6, 3, -2.6f).lh(5.6f, 5, 4.6f);
			hits(p, b, 1, slide, m(slide));
			p.turn(72);
			p.x = 5 * h(b / 4);
		});
		add("egyptian", "Faraone", "Pharaoh", RARE, 110, (p, b) -> {
			Step a = p1 -> {
				p1.rh(11, 15, 0).lh(11, 5.2f, 0).elbows(1, 0, 0).head(0, 60, 0).hip(1.6f, 0.8f).rf(3, 0, 2).lf(2, 0, -2);
			};
			hits(p, b, 1, a, a, m(a), m(a));
			p.x -= 2 * h(b / 2);
			bounce(p, b, 0.8f);
		});
		add("wave_arms", "L'Onda", "Arm Wave", RARE, 100, (p, b) -> {
			p.rh(14, 10 + 4 * h(b), 1).lh(14, 10 + 4 * h(b - 1), 1);
			p.r.pole(0.2f, h(b - 0.35f), -0.2f);
			p.l.pole(0.2f, h(b - 0.65f), -0.2f);
			p.body(0, 8 * h(b - 0.5f), 0).head(0, 0, 10 * h(b - 0.5f)).hip(1.6f * h(b - 0.5f), 0.6f).feet(3.2f, 0);
		});
		add("jump_rope", "Salto della Corda", "Jump Rope", RARE, 130, (p, b) -> {
			double a = Math.PI * 2 * b;
			p.jump(4.6f * up(b)).hip(0, 1.4f * (1 - up(b))).hands(8.6f, 5 + 0.9f * (float) Math.sin(a), 2.4f + 0.9f * (float) Math.cos(a)).elbows(0.4f, -0.3f, -1).feet(1.8f, 0).head(-2, 0, 0);
		});
		add("gangster", "Passo da Boss", "Boss Walk", RARE, 85, (p, b) -> {
			walk(p, b, 3.4f, 1.8f);
			p.body(-8, 8 * h(b), 0).head(-8, 0, 8 * h(b)).hip(-1.4f * h(b), 0.8f + 0.6f * up(b)).rh(8.4f, 2.4f, -2 + 3 * (float) Math.cos(Math.PI * b)).lh(1, 4.4f, 5);
		});
		add("trophy", "Coppa in Alto", "Raise the Trophy", RARE, 80, hand(trophy()), (p, b) -> {
			hits(p, b, 2, p1 -> p1.rh(6, 18.6f, 0.8f).lh(10.6f, 16.8f, 0).body(-6, 0, 0).head(-20, 0, 0).feet(3.6f, 0), p1 -> p1.rh(3, 11, 6.4f).lh(2, 8, 6).body(6, 0, 0).head(14, 0, 0).feet(3.6f, 0).hip(0, 1.4f));
			p.jump(2.4f * up(b) * (ramp(b, 4, 2.6f, 3) + 1 - ramp(b, 4, 0, 0.4f)) * 0.8f);
		});
	}

	// ------------------------------------------------------------------ epici

	private static void epic() {
		add("breakdance", "Breakdance", "Breakdance", EPIC, 120, (p, b) -> {
			// sei passi: una mano a terra e le gambe che girano sotto
			Step a = p1 -> p1.rf(3, 1, 10).lf(3.4f, 4, 5).lh(8.4f, -2, -7).rh(7, 12, 6).hip(0, 8);
			Step c = p1 -> p1.rf(8, 1, 5).lf(2, 3, 6).hands(8, -2, -7).hip(0, 8);
			hits(p, b, 0.5f, a, c, m(a), m(c));
			p.pitch = -38;
			p.handsFixed = true;
			p.head(14, 0, 0).turn(-b * 90);
		});
		add("cossack", "Cosacco", "Cossack Kicks", EPIC, 130, (p, b) -> {
			Step kick = p1 -> folded(p1).hip(0, 5.8f).rf(2.4f, 2, 10.4f).lf(2.4f, 0, 0.6f).body(8, 0, 0).head(-6, 0, 0);
			hits(p, b, 1, kick, m(kick));
			p.jump(1.8f * up(b));
		});
		add("backflip", "Salto Mortale", "Backflip", EPIC, 90, (p, b) -> {
			Step stand = p1 -> p1.feet(2.2f, 0);
			Step load = p1 -> p1.feet(2.4f, 0).hip(0, 4.4f).body(34, 0, 0).head(-20, 0, 0).hands(7, 3, -5.6f);
			Step reach = p1 -> p1.feet(2, 0).hands(6.2f, 18.6f, 1).body(-10, 0, 0).head(-14, 0, 0);
			Step tuck = p1 -> p1.rf(2.4f, 6.6f, 4.6f).lf(2.4f, 6.6f, 4.6f).hands(4.4f, 1.6f, 6).body(26, 0, 0).head(14, 0, 0);
			Step land = p1 -> p1.feet(3, 0).hip(0, 3.8f).body(24, 0, 0).head(-14, 0, 0).hands(8, 8, 6);
			Step tada = p1 -> p1.feet(2.4f, 0).hands(10.2f, 16.8f, 1).body(-6, 0, 0).head(-10, 0, 0);
			line(p, b, 4, at(0, 0.6f, 0.95f, 1.35f, 1.8f, 2.15f, 2.6f, 3.4f), stand, load, reach, tuck, tuck, land, tada, tada);
			p.pitch = -360 * ramp(b, 4, 0.95f, 2.1f);
			p.jump = 25 * hop(b, 4, 0.9f, 2.15f);
		});
		add("cartwheel", "Ruota", "Cartwheel", EPIC, 90, (p, b) -> {
			float t = ramp(b, 4, 0.3f, 1.6f) - ramp(b, 4, 2.3f, 3.6f);
			float open = hop(t, 2, 0, 1);
			p.roll = 360 * t;
			p.x = 14 * t - 7;
			p.hands(8.4f, 18, 0.6f).feet(2.4f + 7 * open, 0);
		});
		add("worm", "Il Verme", "The Worm", EPIC, 110, (p, b) -> {
			float w = h(b);
			p.pitch = 90 + 16 * w;
			p.body(-22 * h(b + 0.4f), 0, 0).head(-30, 0, 0).hands(7, 9, 4.6f + 2.4f * w).elbows(1, 0, -1);
			float f = 5 * Math.max(0, h(b - 0.5f));
			p.rf(2, f, -f).lf(2, f, -f);
			p.z = -6 * h(b / 4);
			p.jump(1.2f * up(b));
		});
		add("helicopter", "Elicottero", "Helicopter", EPIC, 100, (p, b) -> {
			p.hands(14.8f, 10 + 1.4f * h(b / 2), 0).turn(b * 360).jump(3 + 2.6f * h(b / 2)).rf(2.4f, 5.4f, -3.4f).lf(2, 0, 0).head(-6, 0, 0);
		});
		add("ballet", "Cigno", "Swan", EPIC, 60, (p, b) -> {
			Step fifth = p1 -> p1.hands(2.6f, 5, 6).elbows(1, 0, 0).feet(1.6f, 0);
			Step passe = p1 -> p1.hands(3.2f, 17.6f, 2.6f).elbows(1, 0.1f, 0).rf(2.4f, 5.4f, 1).lf(1.9f, 0, 0).head(-6, 0, 0).hip(-0.6f, 0);
			Step arab = p1 -> p1.rh(12.6f, 10, 4).lh(5, 12.6f, 8).rf(2.4f, 10.4f, -10.6f).lf(1.9f, 0, 0).body(24, 0, 0).head(-24, 0, 0).hip(-0.6f, 0);
			line(p, b, 4, at(0, 0.5f, 1.8f, 2.6f, 3.5f), fifth, passe, passe, arab, arab);
			p.turn(720 * ramp(b, 4, 0.3f, 1.9f));
		});
		add("capoeira", "Capoeira", "Capoeira", EPIC, 100, (p, b) -> {
			// ginga: passo indietro con il braccio davanti al viso, poi calcio girato
			Step g = p1 -> p1.rf(4, 0, -5.6f).lf(3.4f, 0, 2).hip(0, 4).rh(1.6f, 12, 6.4f).lh(8.6f, 5, -2).body(26, 0, -14).head(-18, 8, 0);
			Step mid = p1 -> guard(p1).feet(5, 0).hip(0, 3.6f).body(18, 0, 0).head(-12, 0, 0);
			Step kick = p1 -> p1.rf(10, 11.4f, 6).lf(2.4f, 0, 0).hip(-1, 1).body(8, -32, 0).head(0, 0, 14).rh(9, 4, -2).lh(4, 10, 6);
			seq(p, b, g, mid, m(g), mid, g, mid, kick, mid);
			p.turn(-360 * ramp(b, 8, 5.4f, 7.2f));
		});
		add("vogue", "Passerella", "Catwalk", EPIC, 115, (p, b) -> {
			hits(p, b, 1,
				p1 -> p1.rh(3.6f, 16, 4.6f).lhip().body(0, -10, 10).head(-8, 30, 0).rf(4, 0, 1.4f).lf(2, 0, 0).hip(-2, 0.8f),
				p1 -> p1.rh(4.6f, 17, -3).lh(14, 9, 3).body(0, 8, -10).head(-6, -34, 0).rf(2, 0, 0).lf(4, 0, 1.4f).hip(2, 0.8f),
				p1 -> p1.hands(3.4f, 14, 5.8f).elbows(1, 0.5f, 0).feet(3, 0).head(-4, 0, 0),
				p1 -> p1.rh(4, 17.8f, 2).lh(2.6f, 5, 5).elbows(1, 0.4f, 0).body(0, 12, 0).head(0, 30, 10).feet(3, 0).hip(-2.2f, 0.6f),
				p1 -> p1.rhip().lhip().body(-6, 0, 20).head(-8, -40, 0).rf(2, 0, 3).lf(2, 0, -2).hip(1.6f, 0.4f),
				p1 -> p1.hands(14.2f, 11.6f, 1).body(-8, 0, 0).head(-16, 0, 0).rf(2, 0, -2).lf(2, 0, 3).hip(-1.6f, 0.4f),
				p1 -> p1.rh(0, 12.6f, 6.4f).lh(0.4f, 6.6f, 5).body(12, 0, -18).head(6, 18, 0).feet(3.4f, 0).hip(0, 3),
				p1 -> p1.rh(9, 17.6f, 0).lhip().body(-4, -14, 0).head(-12, 40, 0).rf(5, 0, 0).lf(2, 0, 0).hip(-2.6f, 1.2f));
		});
		add("puppet", "Burattino", "Puppet", EPIC, 90, (p, b) -> {
			// gomiti tirati su dai fili, avambracci che ciondolano
			float w = h(b);
			p.rh(10.4f + 1.6f * h(b * 2), 7 + 1.6f * w, 1).lh(10.4f + 1.6f * h(b * 2 + 0.6f), 7 - 1.6f * w, 1).elbows(0.4f, 1, 0);
			p.rf(2.6f, 2.6f * Math.max(0, w), 1).lf(2.6f, 2.6f * Math.max(0, -w), 1).knees(0.8f, 0, 1).hip(1.4f * w, 1.4f).body(6, 8 * w, 0).head(16, 8 * h(b / 2), 18 * h(b - 0.3f)).jump(1.6f + 1.4f * s(b));
		});
		add("spider", "Ragno", "Spider Walk", EPIC, 130, (p, b) -> {
			float w = h(b);
			p.pitch = -90;
			p.handsFixed = true;
			p.rh(6.6f, 10, -8.8f + 1.6f * Math.max(0, w)).lh(6.6f, 10, -8.8f + 1.6f * Math.max(0, -w)).elbows(1, 0, 0);
			p.hip(0, 0).rf(3.6f, 6.2f, -8.6f + 1.6f * Math.max(0, -w)).lf(3.6f, 6.2f, -8.6f + 1.6f * Math.max(0, w)).knees(0.3f, -1, 0.4f);
			p.head(-34, 0, 0).turn(b * 30);
		});
		add("handstand", "Verticale", "Handstand", EPIC, 80, (p, b) -> {
			float w = h(b);
			p.pitch = 180 + 4 * w;
			p.rh(6.4f, 18.9f - 0.8f * Math.max(0, w), 0).lh(6.4f, 18.9f - 0.8f * Math.max(0, -w), 0).head(-20, 0, 0).rf(2, 1.4f, 4 + 3 * w).lf(2, 1.4f, -3.4f + 3 * w).turn(b * 18);
		});
		add("tango", "Tango", "Tango", EPIC, 110, (p, b) -> {
			Step frame = p1 -> p1.lh(13, 11.4f, 4.6f).rh(1, 8.4f, 6.4f).elbows(1, -0.1f, 0);
			hits(p, b, 1,
				p1 -> {
					frame.pose(p1);
					p1.rf(2, 0, 4.4f).lf(2, 0, -3.6f).hip(0, 1.4f).head(0, -50, 0);
				}, p1 -> {
					frame.pose(p1);
					p1.rf(2, 0, -3.6f).lf(2, 0, 4.4f).hip(0, 1.4f).head(0, -50, 0);
				}, p1 -> {
					frame.pose(p1);
					p1.rf(2, 0, 5).lf(2, 0, -4).hip(0, 3).head(0, 50, 0).body(4, 0, 10);
				}, p1 -> {
					frame.pose(p1);
					p1.rf(2, 0, 0).lf(2.6f, 5.6f, -4.6f).hip(0, 0.4f).head(0, 50, 0).body(-14, 10, 0);
				});
			p.turn(60 - 180 * ramp(b, 8, 3.6f, 4.6f) + 180 * ramp(b, 8, 7.4f, 8));
		});
		add("rock_paper", "Vittoria Reale", "Royal Victory", EPIC, 125, (p, b) -> {
			Step ready = p1 -> p1.rh(5, 7, 4).lhip().hip(0, 2.6f).feet(3, 0).body(10, 0, 0).head(6, 0, 0);
			Step win = p1 -> p1.rh(6, 18.8f, 0.6f).lhip().feet(3, 0).body(-6, 0, 0).head(-14, 0, 0);
			seq(p, b, ready, win);
			p.jump(7 * hop(b, 2, 0.3f, 1.2f)).turn(360 * ramp(b, 4, 2.2f, 3.3f));
		});
		add("santa_belly", "Oh Oh Oh!", "Ho Ho Ho!", EPIC, 130, (p, b) -> {
			float q = s(b);
			p.hands(3, 3.6f + 0.5f * q, 5.6f + 0.5f * q).elbows(1, -0.3f, -0.2f).body(-12 + 5 * q, 0, 0).head(-12 + 8 * q, 0, 6 * h(b / 4)).feet(3.4f, 0).hip(0, 0.9f + 0.5f * q);
		});
		add("elf_tap", "Tip Tap dell'Elfo", "Elf Tap Dance", EPIC, 150, (p, b) -> {
			Step heel = p1 -> p1.rf(3, 0.6f, 4.6f).lf(1.9f, 0, 0).rhip().lhip().body(-3, -4, 0).head(0, 12, 6).hip(-0.8f, 0.8f);
			Step back = p1 -> p1.rf(0.4f, 0, -3).lf(2, 0, 0.6f).rhip().lhip().body(4, 4, 0).hip(0.4f, 1.6f);
			Step click = p1 -> p1.rf(1.2f, 1.6f, 0).lf(3.6f, 2.6f, 0).hands(12, 13.6f, 1).body(0, 8, 0).head(-6, 0, 10);
			seq(p, b, heel, back, heel, back, m(heel), m(back), click, back);
			p.jump(1.4f * up(b) + 3.6f * hop(b, 8, 5.6f, 6.8f));
		});
		add("sleigh_ride", "In Slitta", "Sleigh Ride", EPIC, 100, (p, b) -> {
			p.hip(0, 6).rf(2.8f, 0, 6.6f).lf(2.8f, 0, 6.6f).hands(3.4f, 7 + 1.2f * s(b), 7).elbows(1, -1, 0).body(4 + 5 * s(b), 0, 0).head(0, 12 * h(b / 2), 0);
			p.pitch = -6 + 7 * h(b);
			p.roll = 7 * h(b / 2);
			p.jump(5 + 2.6f * h(b));
		});
		add("wacky_tube", "Pupazzo Gonfiabile", "Inflatable Tube Man", EPIC, 120, (p, b) -> {
			p.feet(1.9f, 0).hip(2 * h(b), 1 + s(b)).body(16 * h(b * 0.5f + 0.3f), 24 * h(b), 0).head(10 * s(b), 0, 24 * h(b - 0.4f));
			p.rh(8.6f + 3 * h(b - 0.5f), 15 + 3.4f * s(b * 0.5f), 3 * s(b)).lh(8.6f - 3 * h(b - 0.5f), 15 - 3.4f * s(b * 0.5f), -3 * s(b)).elbows(1, 0.2f, 0);
		});
		add("matrix", "Schiva Proiettili", "Bullet Dodge", EPIC, 60, (p, b) -> {
			float w = h(b * 2);
			Step stand = p1 -> p1.feet(2.4f, 0);
			Step dodge = p1 -> p1.feet(3.6f, 0).hip(0, 4.6f).body(-74, 0, 0).head(16, 0, 0).hands(13.4f, 11 + 2 * w, 1);
			line(p, b, 4, at(0, 0.9f, 3, 3.6f), stand, dodge, dodge, stand);
			p.hipZ = 3.4f * (ramp(b, 4, 0, 0.9f) - ramp(b, 4, 3, 3.6f));
		});
		add("kangaroo", "Canguro", "Kangaroo", EPIC, 110, (p, b) -> {
			float u = up(b);
			p.jump(9.5f * u).hip(0, 5 * (1 - u)).hands(3.2f, 8.4f, 5.4f).elbows(0.4f, -1, 0).rf(2.2f, 2.4f * u, -2 * u).lf(2.2f, 2.4f * u, -2 * u).body(22, 0, 0).head(-18, 0, 0).turn(b * 45);
		});
		add("magic_float", "Levitazione", "Levitation", EPIC, 60, (p, b) -> {
			p.jump(8 + 2 * h(b)).rf(1.4f, 7.6f, 3.4f).lf(1.4f, 7.6f, 5.6f).knees(1, 0.3f, 0.5f).hands(8.6f, 3.4f, 5).elbows(1, 0, -0.5f).head(6, 0, 0).turn(10 * h(b / 2));
		});
		add("conga", "Trenino", "Conga Line", EPIC, 125, (p, b) -> {
			Step a = p1 -> p1.rf(2, 0, 3).lf(2, 0, -2).hip(0.8f, 1);
			Step kick = p1 -> p1.rf(8, 4.6f, 1).lf(2, 0, 0).hip(-1.6f, 0.4f).body(0, -10, 0);
			seq(p, b, a, m(a), a, m(kick), m(a), a, m(a), kick);
			p.hands(4.8f, 10.6f, 8.4f).elbows(0.4f, -1, 0);
			p.body(4, -p.side, 0);
		});
	}

	// ------------------------------------------------------------------ leggendari

	private static void legendary() {
		add("take_the_l", "Take the L (Looser)", "Take the L (Loser)", LEGENDARY, 136, bigL(), (p, b) -> {
			// mano a "L" sulla fronte, l'altra sul fianco, calci laterali alternati saltellando
			Step kick = p1 -> p1.rf(8.4f, 4.4f, 1.6f).lf(1.9f, 0, 0).hip(-1.6f, 0.6f).body(-2, -9, 0).head(-4, 0, -8);
			hits(p, b, 1, kick, m(kick));
			p.jump(2.6f * up(b)).rh(1.6f, 16.4f, 6).lhip();
			p.r.pole(1, 0.1f, 0.2f);
			p.x = 1.6f * (float) Math.cos(Math.PI * b);
		});
		add("head_spin", "Trottola sulla Testa", "Head Spin", LEGENDARY, 110, (p, b) -> {
			float w = h(b);
			p.pitch = 180;
			p.turn(b * 360).hands(9, 18.4f, 3).elbows(1, -0.6f, 0).rf(6 + 2 * w, 3.4f, 2 * w).lf(6 - 2 * w, 3.4f, -2 * w).knees(1, 0.3f, 0.2f);
		});
		add("flying_kick", "Calcio Volante", "Flying Kick", LEGENDARY, 90, (p, b) -> {
			Step ready = p1 -> guard(p1).rf(2.6f, 0, -2.6f).lf(2.6f, 0, 2.6f).hip(0, 1.6f).body(8, 0, 10);
			Step load = p1 -> p1.feet(2.6f, 0).hip(0, 5).body(28, 0, 0).head(-16, 0, 0).hands(7, 4, -4);
			Step kick = p1 -> p1.rf(2.6f, 11.4f, 11.4f).lf(2.4f, 6, -1).rh(8, 5, -4).lh(3, 10, 6.4f).body(-16, 0, 0).head(14, 0, 0);
			Step land = p1 -> guard(p1).rf(3.4f, 0, 3).lf(3.4f, 0, -3).hip(0, 4.4f).body(16, 0, 0);
			line(p, b, 4, at(0, 0.5f, 1, 1.7f, 2.3f, 2.8f, 3.4f), ready, load, load, kick, kick, land, ready);
			p.jump = 20 * hop(b, 4, 1, 2.75f);
			p.turn(-360 * ramp(b, 4, 1, 1.8f));
		});
		add("superhero", "Supereroe", "Superhero", LEGENDARY, 70, (p, b) -> {
			Step pose = p1 -> p1.rhip().lhip().feet(4, 0).head(-6, 0, 0).body(-4, 0, 0);
			Step load = p1 -> p1.rh(5, 4, 3).lh(5, 4, 3).feet(3, 0).hip(0, 5).body(20, 0, 0).head(-20, 0, 0);
			Step fly = p1 -> p1.rh(5.6f, 18.9f, 0.6f).lh(5.6f, 3, 1).rf(2, 0, 0).lf(2, 3.4f, 2.6f).head(-44, 0, 0);
			line(p, b, 6, at(0, 0.6f, 1.3f, 4.4f, 5.2f), pose, load, fly, fly, pose);
			float f = ramp(b, 6, 0.7f, 1.5f) - ramp(b, 6, 4.4f, 5.2f);
			p.jump = f * (18 + 2.4f * h(b));
			p.pitch = 78 * f;
			p.roll = 12 * h(b / 2) * f;
		});
		add("windmill", "Mulino", "Windmill", LEGENDARY, 100, (p, b) -> {
			float w = h(b * 2);
			p.pitch = -98;
			p.turn(b * 270).rf(9, 5 + 2 * w, 7).lf(9, 5 - 2 * w, 7).hands(3, 5, 5).elbows(1, 0, 0).body(18, 0, 0).head(22, 0, 0);
		});
		add("thriller", "Notte Horror", "Horror Night", LEGENDARY, 118, (p, b) -> {
			// artigli a destra e a sinistra, spalle che scattano
			Step claw = p1 -> p1.rh(9, 14.6f, 5).lh(0, 13, 6.6f).elbows(1, -0.3f, 0).body(6, 12, 22).head(0, 20, 14).rf(5.4f, 0, 1.4f).lf(2.2f, 0, 0).hip(2, 2);
			Step claw2 = p1 -> p1.rh(9.6f, 12.2f, 6).lh(0.6f, 10.6f, 7).elbows(1, -0.3f, 0).body(14, 8, 16).head(8, 16, 22).rf(5.4f, 0, 1.4f).lf(1.4f, 0, 0).hip(2, 3);
			Step stomp = p1 -> p1.hands(5, 5, 6.4f).body(20, 0, 0).head(-10, 0, -16).rf(2.4f, 3, 2).lf(2.4f, 0, 0).hip(0, 2);
			Step rise = p1 -> p1.hands(7, 18, 2).elbows(1, -0.4f, 0).body(-6, 0, 0).head(-14, 0, 0).feet(3, 0);
			seq(p, b, claw, claw2, m(claw), m(claw2), stomp, m(stomp), rise, rise);
		});
		add("fireworks", "Fuochi d'Artificio", "Fireworks", LEGENDARY, 100, hand(torch(0xFFB02E)), (p, b) -> {
			Step load = p1 -> p1.hands(5, 3, 4).feet(2.2f, 0).hip(0, 5).body(26, 0, 0).head(10, 0, 0);
			Step rocket = p1 -> p1.hands(4.6f, 18.8f, 0.6f).feet(1.8f, 0).head(-10, 0, 0);
			Step burst = p1 -> p1.hands(13, 15, 0).rf(8, 2.6f, 0).lf(8, 2.6f, 0).body(-8, 0, 0).head(-16, 0, 0);
			line(p, b, 4, at(0, 1, 1.5f, 2.1f, 2.6f, 3.1f), p1 -> p1.feet(2.2f, 0), load, rocket, burst, burst, load);
			p.jump = 16 * hop(b, 4, 1.3f, 3.05f);
			p.turn(720 * ramp(b, 4, 1.2f, 2.2f));
		});
		add("samurai", "Samurai", "Samurai", LEGENDARY, 70, hand(new Mesh().c(0xD8E2EE).cube(-0.2f, 3, -0.6f, 0.5f, 14, 1.2f, 0.5f).c(0xFFC63C).cube(-0.6f, 2, -1.2f, 1.2f, 0.8f, 2.4f).c(0x9E2029).cube(-0.4f, -2, -0.5f, 0.8f, 4, 1)), (p, b) -> {
			Step ready = p1 -> p1.rh(1.6f, 6, 6.6f).lh(1, 4.6f, 5.6f).rf(2.6f, 0, 3).lf(3, 0, -3).hip(0, 2).body(6, 0, 0);
			Step high = p1 -> p1.rh(2.6f, 17.4f, 3).lh(1.8f, 16, 4).elbows(1, 0, 0.3f).rf(2.6f, 3, 3.4f).lf(2.4f, 0, 0).body(-8, 0, 0).head(-4, 0, 0);
			Step cut = p1 -> p1.rh(1.6f, 4, 7.4f).lh(0.8f, 3.4f, 6).rf(3, 0, 5).lf(3, 0, -4.4f).hip(0, 4).body(26, 0, 0).head(-16, 0, 0);
			Step side = p1 -> p1.rh(13.4f, 9, 4.6f).lh(5.6f, 5, 2).rf(4.4f, 0, 2).lf(4.4f, 0, -2).hip(1.4f, 3.6f).body(6, 0, 34).head(0, 10, 0);
			seq(p, b, ready, high, cut, cut, side, side, ready, ready);
			p.turn(-360 * ramp(b, 8, 3.1f, 4.2f));
		});
		add("reindeer", "Galoppo della Renna", "Reindeer Gallop", LEGENDARY, 140, (p, b) -> {
			// mani alla testa come corna, ginocchia alte
			Step gallop = p1 -> p1.rf(2.2f, 6.4f, 4.6f).lf(2, 0, -1).body(10, 0, 6).head(-6, 0, 8).hip(0, 0.6f);
			hits(p, b, 1, gallop, m(gallop));
			p.hands(6.6f, 18, 1).elbows(1, -0.2f, 0).jump(3 * up(b)).turn(b * 22.5f);
		});
		add("snow_storm", "Bufera", "Blizzard", LEGENDARY, 100, (p, b) -> {
			float w = h(b / 2);
			p.turn(360 * b).rh(13, 12 + 5 * w, 0).lh(13, 12 - 5 * w, 0).rf(2.4f, 5.4f, -3.6f).lf(2, 0, 1).jump(6 + 5 * w).head(-8, 0, 0);
			p.roll = 10 * w;
		});
		add("crystal_dance", "Danza dei Cristalli", "Crystal Dance", LEGENDARY, 128, (p, b) -> {
			// piazza, colpisci, piazza, colpisci, e poi esplode
			Step place = p1 -> p1.rh(3, 4, 7).lh(5.4f, 8, 4.4f).body(16, 0, -12).head(10, 0, 0).rf(3, 0, 2.4f).lf(3, 0, -2).hip(0, 2.4f);
			Step hit = p1 -> p1.rh(5.4f, 8, 4.4f).lh(2.4f, 11, 8.6f).body(8, 0, 22).head(0, -14, 0).rf(3, 0, 2.4f).lf(3, 0, -2).hip(0, 1.6f);
			Step boom = p1 -> p1.hands(11.6f, 16.4f, 1).rf(5, 0, 0).lf(5, 0, 0).body(-10, 0, 0).head(-14, 0, 0);
			Step charge = p1 -> p1.hands(1.4f, 8, 6).elbows(1, 0, 0).feet(2.6f, 0).hip(0, 4).body(20, 0, 0).head(14, 0, 0);
			hits(p, b, 0.5f, place, hit, place, hit, m(place), m(hit), m(place), m(hit), place, hit, m(place), m(hit), charge, charge, boom, boom);
			p.jump(7 * hop(b, 8, 6.9f, 7.8f)).turn(360 * ramp(b, 8, 6.9f, 7.8f));
		});
		add("griddy_style", "Saltello del Campione", "Champion Skip", LEGENDARY, 130, (p, b) -> {
			// tallone avanti alternato e braccia che dondolano, poi le mani agli occhi
			Step heel = p1 -> p1.rf(2.2f, 0.6f, 4.6f).lf(2, 0, -0.6f).hip(0, 1.4f).body(12, 0, 0).head(-6, 0, 0).hands(6.4f, 4.6f, 5);
			Step back = p1 -> p1.rf(2.2f, 0, 0).lf(2, 1.4f, -1).hip(0, 0.6f).body(5, 0, 0).hands(6.6f, 3, -4.4f);
			hits(p, b, 0.5f, heel, back, m(heel), m(back));
			float eyes = ramp(b, 8, 5.8f, 6.2f) - ramp(b, 8, 7.6f, 8);
			Pose g = key(p1 -> p1.hands(2.6f, 14.6f, 6.4f).elbows(1, 0, 0).head(-14, 0, 0).body(-4, 0, 0));
			for (int i = 0; i < 2; i++) {
				Pose.Limb a = i == 0 ? p.r : p.l;
				Pose.Limb c = i == 0 ? g.r : g.l;
				a.set(a.x + (c.x - a.x) * eyes, a.y + (c.y - a.y) * eyes, a.z + (c.z - a.z) * eyes);
				a.pole(a.px + (c.px - a.px) * eyes, a.py + (c.py - a.py) * eyes, a.pz + (c.pz - a.pz) * eyes);
			}
			p.headX -= 8 * eyes;
			p.jump(1.2f * up(b * 2));
		});
		add("orchestra", "Direttore d'Orchestra", "Conductor", LEGENDARY, 90, hand(new Mesh().c(0xF4F7FC).cube(-0.25f, 0, -0.25f, 0.5f, 8, 0.5f, 0.5f).c(0x7A4A2B).cube(-0.5f, -1.4f, -0.5f, 1, 1.8f, 1)), (p, b) -> {
			// in quattro: giù, dentro, fuori, su
			flow(p, b, 1, p1 -> p1.rh(5, 14.6f, 6), p1 -> p1.rh(5, 6.4f, 7), p1 -> p1.rh(2, 9, 7), p1 -> p1.rh(11, 10, 5.4f));
			float w = h(b / 4);
			p.lh(8, 10 + 3.6f * w, 6).elbows(0.8f, -1, 0).body(6 + 6 * s(b / 4), 5 * w, 8 * w).head(4 * s(b), 12 * w, 0).rf(2.4f, 0, 1).lf(2.4f, 0, -1).hip(w, 0.5f);
		});
	}

	// ------------------------------------------------------------------ mitici

	private static void mythic() {
		add("tornado", "Tornado Umano", "Human Tornado", MYTHIC, 110, (p, b) -> {
			float f = 0.5f - 0.5f * (float) Math.cos(Math.PI * b / 4);
			p.turn(b * 540).jump(2 + 18 * f).hands(14 - 8 * f, 10 + 8.6f * f, 0).rf(2 + 4 * f, 3 * f, -2 * f).lf(2 + 4 * f, 3 * f, 2 * f).head(-8, 0, 0);
			p.roll = 18 * f;
		});
		add("triple_flip", "Triplo Salto Mortale", "Triple Flip", MYTHIC, 90, (p, b) -> {
			Step stand = p1 -> p1.feet(2.2f, 0);
			Step load = p1 -> p1.feet(2.4f, 0).hip(0, 5).body(34, 0, 0).head(-20, 0, 0).hands(7, 3, -5.6f);
			Step reach = p1 -> p1.feet(2, 0).hands(6.2f, 18.6f, 1).body(-6, 0, 0);
			Step tuck = p1 -> p1.rf(2.4f, 6.8f, 4.6f).lf(2.4f, 6.8f, 4.6f).hands(4.4f, 1.6f, 6).body(28, 0, 0).head(18, 0, 0);
			Step land = p1 -> p1.rf(3.4f, 0, 3.4f).lf(3, 1, -4.4f).hip(0, 6).body(22, 0, 0).head(-6, 0, 0).rh(5, 0.6f, 6).lh(12, 13, -3);
			Step tada = p1 -> p1.feet(3, 0).hands(10.2f, 16.8f, 1).body(-6, 0, 0).head(-12, 0, 0);
			line(p, b, 6, at(0, 0.8f, 1.4f, 1.8f, 3.6f, 4.05f, 4.6f, 5), stand, load, reach, tuck, tuck, land, land, tada);
			float t = ramp(b, 6, 1.5f, 4);
			p.pitch = 1080 * t;
			p.turn(360 * t);
			p.jump = 42 * hop(b, 6, 1.4f, 4.05f);
		});
		add("ascension", "Ascensione", "Ascension", MYTHIC, 60, (p, b) -> {
			float f = ramp(b, 8, 0.4f, 2.6f) - ramp(b, 8, 6.8f, 7.8f);
			Pose rest = key(p1 -> p1.feet(2, 0));
			Pose light = key(p1 -> p1.hands(12.4f, 13.4f, 2).elbows(0.3f, -1, -0.3f).body(-12, 0, 0).head(-26, 0, 0).rf(1.9f, 0, 0).lf(2, 3, 2));
			p.between(rest, light, f);
			p.jump = f * (24 + 1.8f * h(b));
			p.turn(360 * ramp(b, 8, 1.6f, 7));
		});
		add("phoenix", "Volo della Fenice", "Phoenix Flight", MYTHIC, 80, (p, b) -> {
			float w = (float) Math.cos(Math.PI * 2 * b);
			p.hands(13.6f, 11 + 5 * w, -1).jump(15 - 3 * w).head(-26, 0, 0).rf(2, 0, -1).lf(2, 1.6f, -2.4f).turn(b * 45);
			p.r.pole(0.3f, 0.8f * w + 0.3f, 0);
			p.l.pole(0.3f, 0.8f * w + 0.3f, 0);
			p.pitch = 32;
			p.roll = 18 * h(b / 4);
		});
		add("glitch", "Glitch", "Glitch", MYTHIC, 140, (p, b) -> {
			// salta da una posa all'altra senza passaggi, con qualche scatto
			Step[] f = {
				p1 -> p1.rh(14.8f, 10, 0).lh(14.8f, 10, 0).feet(4, 0),
				p1 -> p1.rh(11, 15, 0).lh(11, 5, 0).elbows(1, 0, 0).head(0, 60, 0).hip(0, 2),
				p1 -> p1.rh(5, 10, 8.8f).lhip().body(0, -20, 0).rf(5, 0, 0),
				p1 -> p1.hands(6, 18.6f, 0).hip(0, 4).feet(4, 0),
				p1 -> folded(p1).turn(90).head(0, -60, 0),
				p1 -> p1.rf(2, 9, 10).rh(8, 4, -4).lh(3, 10, 6).body(-12, 0, 0),
				p1 -> p1.hands(2.6f, 15, 6.4f).body(30, 0, 0).hip(0, 3)};
			int n = (int) Math.floor(b * 2);
			Step now = f[n * 3 % f.length];
			p.between(key(now), key(n % 4 == 3 ? m(now) : now), 1);
			float shake = b * 2 - n < 0.25f ? 1 : 0;
			p.x = ((n * 37 % 11) - 5) * 0.8f + shake * 1.6f * s(b * 11);
			p.side += 12 * shake * s(b * 9);
			p.jump = n % 5 == 0 ? 7 : 0;
			p.roll = n % 8 == 5 ? 180 : 0;
		});
		add("dragon_warrior", "Guerriero del Drago", "Dragon Warrior", MYTHIC, 90, (p, b) -> {
			// raccoglie l'energia al fianco e la lancia con le due mani
			Step stance = p1 -> guard(p1).rf(3.4f, 0, -3).lf(3.4f, 0, 3).hip(0, 2).body(6, 0, 20).head(0, -16, 0);
			Step charge = p1 -> p1.rh(6.4f, 4, 1.6f).lh(-1, 4.4f, 4.8f).elbows(1, 0, -0.6f).rf(5, 0, -3.6f).lf(4.4f, 0, 4).hip(1, 4.6f).body(12, 0, 40).head(0, -36, 0);
			Step blast = p1 -> p1.hands(1.9f, 10.4f, 8.6f).elbows(1, 0, 0).rf(4.4f, 0, -5).lf(4, 0, 5).hip(0, 4.6f).body(14, 0, 0).head(-6, 0, 0);
			line(p, b, 8, at(0, 1, 4, 4.25f, 7), stance, charge, charge, blast, blast);
			float power = ramp(b, 8, 1.5f, 4) - ramp(b, 8, 6.5f, 7.5f);
			p.x = 0.45f * power * s(b * 6);
		});
		add("buz_supreme", "Buz Supremo", "Supreme Buz", MYTHIC, 126, (p, b) -> {
			Step cross = p1 -> p1.rh(-0.4f, 9, 6).lh(-0.2f, 7.4f, 4.8f).elbows(1, 0, 0).feet(2.4f, 0).hip(0, 2.4f).body(12, 0, 0).head(16, 0, 0);
			Step star = p1 -> p1.hands(11.6f, 16.4f, 1).feet(5, 0).body(-8, 0, 0).head(-12, 0, 0);
			Step disco = p1 -> p1.rh(11, 17.4f, 1.6f).lhip().body(-3, -10, 8).head(-10, 26, 0).rf(5, 0, 0.8f).lf(2.2f, 0, 0).hip(-2, 1.2f);
			Step kick = p1 -> p1.rf(8.4f, 5, 1.6f).lf(1.9f, 0, 0).hands(5, 7, 5).hip(-1.6f, 0.6f).body(0, -9, 0);
			Step load = p1 -> p1.feet(2.4f, 0).hip(0, 5).body(34, 0, 0).head(-20, 0, 0).hands(7, 3, -5.6f);
			Step tuck = p1 -> p1.rf(2.4f, 6.6f, 4.6f).lf(2.4f, 6.6f, 4.6f).hands(4.4f, 1.6f, 6).body(26, 0, 0).head(14, 0, 0);
			Step end = p1 -> p1.rh(6, 18.8f, 0.6f).lhip().feet(4.4f, 0).body(-6, 0, 0).head(-14, 0, 0);
			seq(p, b, cross, star, disco, m(disco), kick, m(kick), kick, load, tuck, load, end, end);
			p.turn(360 * ramp(b, 12, 3, 4) + 360 * ramp(b, 12, 9.2f, 10.2f));
			p.pitch = -360 * ramp(b, 12, 7.5f, 8.9f);
			p.jump = 24 * hop(b, 12, 7.4f, 9) + 1.6f * up(b) * ramp(b, 12, 4, 4.4f) * (1 - ramp(b, 12, 6.4f, 7));
		});
	}
}
