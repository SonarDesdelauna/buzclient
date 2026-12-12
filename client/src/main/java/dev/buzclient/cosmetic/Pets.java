package dev.buzclient.cosmetic;

import static dev.buzclient.cosmetic.Rarity.COMMON;
import static dev.buzclient.cosmetic.Rarity.EPIC;
import static dev.buzclient.cosmetic.Rarity.LEGENDARY;
import static dev.buzclient.cosmetic.Rarity.MYTHIC;
import static dev.buzclient.cosmetic.Rarity.RARE;

import java.util.function.Consumer;

/**
 * Animaletti che stanno sopra la spalla del giocatore; {@link PetMotion} li fa camminare e saltare con lui. Sono fatti di cubi con ossa vere: respirano, sbattono le palpebre, si
 * guardano intorno, muovono coda e orecchie, e ogni tanto fanno il loro numero. Origine sotto le zampe, muso verso +z.
 */
final class Pets {
	interface Adder {
		void add(String id, String it, String en, Rarity r, Consumer<Mesh> model);
	}

	private static final int WHITE = 0xF4F7FC;
	private static final int BLACK = 0x1E1E26;
	private static final int PINK = 0xF7A6C4;
	private static final int GOLD = 0xFFC63C;
	private static final int ORANGE = 0xF28A2A;

	private Pets() {
	}

	// ------------------------------------------------------------------ tempo

	/** Oscillazione tra -1 e 1, {@code hz} volte al secondo. */
	private static float s(float t, float hz, float phase) {
		return (float) Math.sin(((t + (PetMotion.now == null ? 0 : PetMotion.now.extra)) * hz + phase) * Math.PI * 2);
	}

	/** Quanto il giocatore si sta muovendo, da 0 a 1. */
	private static float run() {
		return PetMotion.now == null ? 0 : Math.min(1, PetMotion.now.run);
	}

	/** Salto: 1 mentre sale, -1 mentre cade. */
	private static float climb() {
		return PetMotion.now == null ? 0 : PetMotion.now.climb;
	}

	private static boolean perched() {
		return PetMotion.now != null && PetMotion.now.perched;
	}

	/** Angolo di un'ala. Chi è appoggiato le tiene chiuse lungo i fianchi e le apre solo nei salti e nelle piroette. Quella dalla parte della testa del giocatore resta alzata finché l'animale è sulla spalla. */
	private static float wing(float rest, float flap, float beat, boolean inner) {
		float angle = rest + 10 * run() - 18 * Math.min(0, climb()) + flap * (1 + 0.3f * run()) * beat;
		if (perched()) {
			float open = Math.max(PetMotion.now.free, inner ? 0 : Math.abs(climb()));
			return -78 + 3 * beat + (angle + 78) * open;
		}
		float fold = inner && PetMotion.now != null ? 1 - PetMotion.now.free : 0;
		return angle + (74 + 8 * beat - angle) * fold;
	}

	/** Vale 1 tra {@code at} e {@code at + length} di ogni periodo, con inizio e fine morbidi, altrimenti 0. */
	private static float event(float t, float period, float at, float length) {
		float w = t % period - at;
		float k = Math.clamp(Math.min(w / 0.2f, (length - w) / 0.25f), 0, 1);
		return k * k * (3 - 2 * k);
	}

	private static float[] a(float x, float y, float z) {
		return new float[] {x, y, z};
	}

	// ------------------------------------------------------------------ pezzi

	/** Tutto l'animale galleggia e respira. */
	private static void body(Mesh m, float amount, float hz) {
		m.bone((mat, t) -> mat.translate(0, amount * s(t, hz, 0), 0).rotateX(0.04f * s(t, hz, 0.2f)).rotateZ(0.03f * s(t, hz / 2, 0)));
	}

	/** Testa che si guarda intorno con calma. */
	private static void head(Mesh m, float x, float y, float z) {
		m.joint(x, y, z, t -> a(4 * s(t, 0.4f, 0.1f) - 8 * climb(), 16 * (1 - run()) * (float) Math.tanh(2.5 * s(t, 0.13f, 0)), 6 * (1 - run()) * (float) Math.tanh(3 * s(t, 0.09f, 0.4f))));
	}

	/** Occhi alti e larghi quanto dato, con palpebre che si chiudono; {@code x} è il centro di quello destro. */
	private static void eyes(Mesh m, float x, float y, float z, float w, float h, int white, int pupil) {
		m.mirrored(() -> {
			m.grow(0, y + h / 2, 0, t -> a(1, 1 - 0.92f * Math.max(event(t, 3.7f, 1, 0.42f), event(t, 7.4f, 1.5f, 0.42f)), 1));
			m.c(white, Material.PIXEL).cube(x - w / 2, y, z - 0.2f, w, h, 0.4f, 0.5f);
			// la pupilla guarda verso il naso
			m.c(pupil, Material.PIXEL).cube(x - w / 2, y, z - 0.2f, w > 1.5f ? w / 2 : w, h, 0.5f, 0.5f);
			if (h >= 2) {
				m.c(0xFFFFFF, Material.PIXEL).cube(x - w / 2 + (w > 1.5f ? w / 4 : w / 2 - 0.1f), y + h - 0.8f, z, 0.6f, 0.6f, 0.4f, 0.6f);
			}
			m.end();
		});
	}

	/** Occhi neri a bottone con il riflesso. */
	private static void beads(Mesh m, float x, float y, float z) {
		eyes(m, x, y, z, 1.4f, 2, BLACK, BLACK);
	}

	/** Quattro zampe che trottano piano nell'aria. */
	private static void legs(Mesh m, int color, int paw, float x, float front, float back, float h, float w) {
		for (int i = 0; i < 4; i++) {
			float lx = i % 2 == 0 ? x : -x;
			float lz = i < 2 ? front : back;
			float ph = (i == 0 || i == 3 ? 0 : 0.5f);
			m.joint(lx, h, lz, t -> a(((perched() ? 0 : 16) + 26 * run()) * s(t, 0.7f, ph) + (perched() ? 0 : (lz > 0 ? -34 : 34) * Math.abs(climb())), 0, 0));
			m.c(color).block(lx, 1, lz, w, h - 0.5f, w);
			m.c(paw).block(lx, 0, lz + 0.1f, w + 0.2f, 1.2f, w + 0.4f);
			m.end();
		}
	}

	/** Orecchia con l'interno colorato, che ogni tanto scatta. */
	private static void ears(Mesh m, float x, float y, float z, float w, float h, int out, int in, float tilt, float droop) {
		m.mirrored(() -> {
			m.joint(x, y, z, t -> a(0, 0, -18 * event(t, 4.3f, 2.1f, 0.4f) - 3 * s(t, 0.5f, 0)));
			m.push().at(x, y, z).rot(droop, 0, -tilt);
			m.c(out).block(0, -0.5f, 0, w, h * 0.6f + 0.5f, 1).block(0, h * 0.6f, 0, Math.max(1, w - 1), h * 0.4f, 1);
			m.c(in).block(0, 0, 0.35f, Math.max(0.8f, w - 1.2f), h * 0.55f, 0.6f);
			m.pop().end();
		});
	}

	/** Coda di {@code n} pezzi in catena: l'onda parte dalla base e arriva in punta. */
	private static void tail(Mesh m, float y, float z, int n, float w0, float w1, float len, float rise, float wag, float hz, int color, int color2, int tip) {
		tail(m, y, z, n, w0, w1, len, rise, wag, hz, color, color2, tip, 0);
	}

	private static void tail(Mesh m, float y, float z, int n, float w0, float w1, float len, float rise, float wag, float hz, int color, int color2, int tip, int spikes) {
		for (int i = 0; i < n; i++) {
			float jz = z - len * i;
			float ph = -i * 0.13f;
			m.joint(0, y, jz, t -> a(rise * (1 - 0.6f * run()) + 7 * climb() + wag * 0.45f * s(t, hz * 0.7f, ph), wag * s(t, hz, ph), 0));
			float w = w0 + (w1 - w0) * i / Math.max(1, n - 1);
			m.c(i == n - 1 ? tip : i % 2 == 0 ? color : color2).cube(-w / 2, y - w / 2, jz - len - 0.3f, w, w, len + 0.6f);
			if (spikes != 0 && i < n - 1) {
				m.c(spikes).cube(-0.5f, y + w / 2, jz - len * 0.75f, 1, 1, 1.4f);
			}
		}
		for (int i = 0; i < n; i++) {
			m.end();
		}
	}

	/** Sopracciglia che salgono, e si arrabbiano durante {@code angry}. */
	private static void brows(Mesh m, float x, float y, float z, float w, int color, java.util.function.Function<Float, Float> angry) {
		m.mirrored(() -> {
			m.bone((mat, t) -> mat.translate(0, 0.7f * event(t, 5.1f, 0.7f, 1.1f) - 0.5f * angry.apply(t), 0));
			m.joint(x, y, z, t -> a(0, 0, 22 * angry.apply(t) - 8 * event(t, 5.1f, 0.7f, 1.1f)));
			m.c(color, Material.PIXEL).cube(x - w / 2, y, z - 0.3f, w, 0.8f, 0.8f, 0.8f);
			m.end().end();
		});
	}

	/** Getto di cubetti luminosi che parte da (0, y, z) durante l'evento. */
	private static void breath(Mesh m, float y, float z, float reach, float period, float at, float length, int... colors) {
		int n = 16;
		for (int i = 0; i < n; i++) {
			float ph = i / (float) n;
			float turn = i;
			float sx = (float) Math.sin(i * 2.4);
			float sy = (float) Math.cos(i * 1.7);
			m.bone((mat, t) -> {
				float k = (t * 1.9f + ph) % 1;
				// una scintilla nasce solo se il fuoco era acceso quando è partita
				float born = event(Math.max(0, t - k / 1.9f), period, at, length);
				float size = born * (0.5f + 1.9f * k) * Math.min(1, (1 - k) * 2.5f);
				mat.translate(sx * k * 2.6f, y + sy * k * 1.8f + k * k * 1.2f, z + k * reach).rotateZ(turn + k * 4).rotateY(k * 3).scale(Math.max(0.001f, size));
			});
			m.glow(colors[i * colors.length / n]).cube(-0.5f, -0.5f, -0.5f, 1, 1, 1);
			m.end();
		}
	}

	/** Scintille che girano attorno all'animale. */
	private static void sparks(Mesh m, int n, float r, float low, float high, float size, int... colors) {
		for (int i = 0; i < n; i++) {
			float ph = i / (float) n;
			m.bone((mat, t) -> {
				float k = (t * 0.28f + ph * 3) % 1;
				mat.rotateY((ph + t * 0.1f) * 6.2832f).translate(r + s(t, 0.3f, ph), low + (high - low) * k, 0).rotateY(t * 2).scale(Math.max(0.001f, size * (float) Math.sin(k * Math.PI)));
			});
			m.glow(colors[i % colors.length]).cube(-0.5f, -0.5f, -0.5f, 1, 1, 1);
			m.end();
		}
	}

	/** Ala fatta di una sprite, incernierata alla schiena. */
	private static void wings(Mesh m, float x, float y, float z, float rest, float flap, float hz, int colorKeyOffset, float px, String key, int[] colors, String... rows) {
		int[] side = {0};
		m.mirrored(() -> {
			boolean inner = side[0]++ == 1;
			m.joint(x, y, z, t -> a(0, 0, wing(rest, flap, s(t, hz, colorKeyOffset), inner)));
			m.push().at(x, y, z).rot(0, 28, 0);
			float w = rows[0].length() * px;
			m.art(w / 2, rows.length * px * 0.15f, 0, px, 0.6f, key, colors, rows);
			m.pop().end();
		});
	}

	private static void nose(Mesh m, float y, float z, int color) {
		m.c(color, Material.PIXEL).cube(-0.75f, y, z - 0.3f, 1.5f, 1, 0.7f, 0.75f);
	}

	// ------------------------------------------------------------------ draghi

	private static final String[] BAT = {
			"...bbbb.........",
			"..bbwwwbbbb.....",
			".bbwwwwbwwwbbb..",
			".bwwwwwbwwwwwwbb",
			"bbwwwwwbwwwwwwwb",
			"bwwwwwbwwwwwwww.",
			"bwwwwwbwwwwwww..",
			"bwwwwbwwwwwwwb..",
			"bwww.bwww.www...",
			".ww..bww...w....",
			"......w........."};

	private static void dragon(Mesh m, int skin, int dark, int belly, int wing, int horn, int eye, int... fire) {
		float period = 6.5f;
		float at = 3.2f;
		float length = 1.7f;
		java.util.function.Function<Float, Float> roar = t -> event(t, period, at - 0.25f, length + 0.3f);
		Mesh.Paint scales = (x, y, z) -> Math.floorMod((int) Math.floor(x) * 3 + (int) Math.floor(y) * 5 + (int) Math.floor(z) * 7, 9) == 0 ? dark : -1;
		m.bone((mat, t) -> mat.translate(0, 1.3f * s(t, 0.8f, 0), -0.8f * roar.apply(t)).rotateX(0.07f * s(t, 0.8f, 0.2f) - 0.12f * roar.apply(t)));
		m.paint(scales).c(skin).block(0, 4, -1, 6, 6, 9).paint(null);
		m.c(belly).cube(-2, 3.7f, -5, 4, 1, 8.5f).cube(-2, 4, 3.2f, 4, 4, 0.6f);
		for (int i = 0; i < 3; i++) {
			m.c(horn).cube(-0.5f, 10, 1.5f - i * 3, 1, 1.5f, 1.6f);
		}
		for (int i = 0; i < 4; i++) {
			float lx = i % 2 == 0 ? 2.8f : -2.8f;
			float lz = i < 2 ? 1.8f : -4;
			float ph = i * 0.2f;
			m.joint(lx, 5, lz, t -> a(28 + 34 * run() + 22 * climb() + 12 * s(t, 0.8f, ph), 0, 0));
			m.c(skin).block(lx, 1.5f, lz, 2.2f, 4, 2.4f).c(dark).block(lx, 0.6f, lz + 0.4f, 2.4f, 1.2f, 3);
			m.c(horn).cube(lx - 1, 0.5f, lz + 1.7f, 0.6f, 0.7f, 0.7f).cube(lx + 0.4f, 0.5f, lz + 1.7f, 0.6f, 0.7f, 0.7f);
			m.end();
		}
		tail(m, 7, -5, 5, 4, 1.6f, 3, 5, 13, 0.55f, skin, skin, dark, horn);
		wings(m, 2.2f, 9.5f, -0.5f, 14, 34, 0.8f, 0, 0.85f, "bw", new int[] {dark, wing}, BAT);
		// collo e testa
		m.joint(0, 8.5f, 2.5f, t -> a(5 * s(t, 0.8f, 0.5f) - 10 * roar.apply(t) - 14 * run(), 14 * (1 - run()) * (float) Math.tanh(2.5 * s(t, 0.12f, 0)) * (1 - roar.apply(t)), 0));
		m.c(skin).cube(-2, 8, 1.8f, 4, 4, 3.4f);
		m.paint(scales).cube(-4, 9.5f, 3.5f, 8, 7, 7).paint(null);
		m.c(skin).cube(-3, 11, 10.5f, 6, 2.6f, 4).c(dark).cube(-2, 13.2f, 13, 1, 0.8f, 1).cube(1, 13.2f, 13, 1, 0.8f, 1);
		for (int i = 0; i < 3; i++) {
			m.c(WHITE).cube(2.2f, 10.4f, 11.2f + i * 1.3f, 0.6f, 0.8f, 0.6f, 0.6f).cube(-2.8f, 10.4f, 11.2f + i * 1.3f, 0.6f, 0.8f, 0.6f, 0.6f);
		}
		// mandibola
		m.joint(0, 10.5f, 10, t -> a(26 * roar.apply(t) + 3 * Math.max(0, s(t, 0.4f, 0)), 0, 0));
		m.c(dark).cube(-2.7f, 9.6f, 10.2f, 5.4f, 1.2f, 3.8f).c(0xE8566A).cube(-1.5f, 10.6f, 10.4f, 3, 0.4f, 2.8f);
		m.end();
		m.mirrored(() -> {
			m.c(horn).push().at(2.6f, 16, 4.6f).rot(-32, 0, -10).block(0, 0, 0, 1.8f, 2.4f, 1.8f).block(0, 2.2f, 0, 1.1f, 2, 1.1f).pop();
			m.joint(4, 13, 5, t -> a(0, 18 * s(t, 0.6f, 0), 12 * s(t, 0.4f, 0)));
			m.c(wing).push().at(4, 13, 5).rot(0, 35, 12).cube(0, -1.5f, -0.4f, 3, 3, 0.8f).cube(3, -0.5f, -0.4f, 1, 1.5f, 0.8f).pop();
			m.end();
		});
		eyes(m, 2.4f, 12.8f, 10.5f, 2.4f, 2.6f, 0xFFFFFF, eye);
		brows(m, 2.4f, 15.6f, 10.6f, 3, dark, roar);
		breath(m, 10.8f, 14, 17, period, at, length, fire);
		m.end().end();
	}

	// ------------------------------------------------------------------ quattro zampe

	/** Testa con muso per gli animali pelosi; la lascia aperta perché ognuno aggiunga orecchie e dettagli. */
	private static void furHead(Mesh m, int fur, int muzzle, int nose, Mesh.Paint paint) {
		head(m, 0, 9, 3.5f);
		m.paint(paint).c(fur).cube(-4, 7, 2.5f, 8, 7, 7).paint(null);
		m.c(muzzle).cube(-2, 7.1f, 9.3f, 4, 3, 1.8f);
		nose(m, 9.2f, 11.1f, nose);
		beads(m, 2.7f, 10, 9.5f);
	}

	private static void furBody(Mesh m, int fur, int belly, int paw, Mesh.Paint paint) {
		body(m, 0.9f, 0.5f);
		m.paint(paint).c(fur).cube(-3, 3.5f, -6, 6, 5.5f, 10).paint(null);
		m.c(belly).cube(-2, 3.2f, -5, 4, 0.6f, 8).cube(-2, 4, 3.8f, 4, 4, 0.5f);
		legs(m, fur, paw, 1.9f, 2.4f, -4.4f, 4, 2);
	}

	private static Mesh.Paint stripes(int color) {
		return (x, y, z) -> {
			int iz = (int) Math.floor(z);
			boolean side = Math.abs(x) > 1.5f || y > 13.5f;
			return side && Math.floorMod(iz + (Math.abs(x) > 2.8f && y % 4 < 2 ? 1 : 0), 3) == 0 && y > 5 ? color : -1;
		};
	}

	static void register(Adder to) {
		to.add("baby_dragon", "Cucciolo di Drago", "Baby Dragon", LEGENDARY, m -> dragon(m, 0x8A3FE8, 0x5E22B0, 0xFFD9A0, 0xF59A3C, GOLD, 0x2A0F52, 0xFFF6C0, 0xFFD23C, 0xFF8A1E, 0xE8431E));
		to.add("obsidian_dragon", "Drago d'Ossidiana", "Obsidian Dragonling", COMMON, m -> dragon(m, 0x2E2B3A, 0x1B1924, 0x5A5470, 0x4A4560, 0x9A93B0, 0x6A1FD0, 0xFFE6FF, 0xE08CFF, 0xB03CFF, 0x6A1FD0));
		to.add("ice_dragon", "Drago di Ghiaccio", "Frost Dragonling", EPIC, m -> dragon(m, 0x6EC4F0, 0x3C8CC8, 0xEAF8FF, 0xC4ECFF, WHITE, 0x134A7A, 0xFFFFFF, 0xD4F4FF, 0x8CDCFF, 0x4FB0F0));
		to.add("jade_dragon", "Drago di Giada", "Jade Dragonling", RARE, m -> dragon(m, 0x3CAF6A, 0x1F7A48, 0xF2E6A8, 0x8CE07A, 0xF2E6A8, 0x0F3A20, 0xFFFFD0, 0xC8FF6A, 0x6AE03C, 0x1F9A3C));

		to.add("black_cat", "Gattino Nero", "Black Kitten", COMMON, m -> cat(m, 0x2B2B36, 0x3A3A48, 0x2B2B36, 0x9AF03C, null));
		to.add("orange_cat", "Micio Arancione", "Orange Tabby", COMMON, m -> cat(m, 0xF0A044, 0xFFF0D8, 0xFFF0D8, 0x3C8C3C, stripes(0xC46E20)));
		to.add("white_tiger", "Tigrotto Bianco", "White Tiger Cub", EPIC, m -> {
			furBody(m, 0xF2F0EA, 0xFFFFFF, 0xFFFFFF, stripes(0x2E2E36));
			tail(m, 8, -5.5f, 5, 2, 2, 2.4f, 14, 16, 0.5f, 0xF2F0EA, 0x2E2E36, 0x2E2E36);
			furHead(m, 0xF2F0EA, 0xFFFFFF, 0xE88AA0, stripes(0x2E2E36));
			eyes(m, 2.7f, 10, 9.6f, 2, 2, 0x8CE0FF, BLACK);
			ears(m, 3, 14, 5.5f, 2.6f, 2.2f, 0xF2F0EA, PINK, 8, 0);
			whiskers(m);
			m.end().end();
		});
		to.add("fox", "Volpina", "Baby Fox", RARE, m -> {
			furBody(m, 0xE8762A, WHITE, 0x3A2420, null);
			fluffTail(m, 0xE8762A, WHITE);
			furHead(m, 0xE8762A, WHITE, BLACK, (x, y, z) -> y < 9 && Math.abs(x) > 1.8f ? WHITE : -1);
			ears(m, 2.8f, 14, 5.5f, 3, 3.6f, 0xE8762A, 0x3A2420, 8, 0);
			m.end().end();
		});
		to.add("spirit_fox", "Volpe dello Spirito", "Spirit Fox", MYTHIC, m -> {
			Mesh.Paint marks = (x, y, z) -> y > 11.5f && Math.abs(x) < 1.1f && z > 9 || Math.abs(x) > 2.9f && Math.floorMod((int) Math.floor(y + z), 5) == 0 ? 0xE83C50 : -1;
			furBody(m, WHITE, 0xFFE8EC, 0xE83C50, marks);
			for (int i = -1; i <= 1; i++) {
				int k = i;
				m.push().at(0, 8, -5).rot(0, i * 34, 0).at(0, -8, 5);
				m.joint(0, 8, -5, t -> a(34 + 8 * s(t, 0.4f, k * 0.2f), 10 * s(t, 0.5f, k * 0.25f), 0));
				m.c(WHITE).cube(-1.4f, 6.8f, -9, 2.8f, 2.6f, 4.4f).cube(-1.9f, 6.4f, -13, 3.8f, 3.6f, 4.2f).c(0xE83C50).cube(-1.3f, 7, -15, 2.6f, 2.4f, 2.2f);
				m.end().pop();
			}
			furHead(m, WHITE, WHITE, BLACK, marks);
			ears(m, 2.8f, 14, 5.5f, 3, 4, WHITE, 0xE83C50, 8, 0);
			m.end().end();
			sparks(m, 8, 10, 0, 16, 1.3f, 0xFF6A7A, 0xFFC0C8, 0x8CD8FF);
		});
		to.add("wolf_pup", "Lupetto", "Wolf Pup", COMMON, m -> {
			furBody(m, 0x8E95A3, 0xE6E9EF, 0xE6E9EF, (x, y, z) -> y > 8.5f ? 0x5E6573 : -1);
			fluffTail(m, 0x7A8190, 0x4A505C);
			furHead(m, 0x8E95A3, 0xE6E9EF, BLACK, (x, y, z) -> y > 12.5f ? 0x5E6573 : y < 9 ? 0xE6E9EF : -1);
			ears(m, 2.8f, 14, 5.5f, 2.6f, 3, 0x5E6573, PINK, 6, 0);
			// ogni tanto tira fuori la lingua
			m.grow(0, 7.2f, 10.6f, t -> a(1, event(t, 6, 2, 2.6f), 1));
			m.c(0xF0708A).cube(-0.8f, 5.4f, 10.4f, 1.6f, 2, 0.5f, 0.8f).end();
			m.end().end();
		});
		to.add("raccoon", "Procione", "Raccoon", RARE, m -> {
			furBody(m, 0x8A8792, 0xC8C6CE, 0x2E2C36, null);
			tail(m, 8, -5.5f, 5, 3.4f, 2.6f, 2.2f, 10, 12, 0.45f, 0x8A8792, 0x2E2C36, 0x2E2C36);
			furHead(m, 0x8A8792, 0xE8E6EE, BLACK, (x, y, z) -> y > 9.4f && y < 12.2f && Math.abs(x) > 1 && z > 6 ? 0x2E2C36 : y >= 12 && y < 13.2f || y < 9 ? 0xE8E6EE : -1);
			eyes(m, 2.7f, 10, 9.6f, 1.4f, 2, WHITE, 0x101018);
			ears(m, 3, 13.8f, 5.5f, 2.4f, 2, 0x5A5762, 0xE8E6EE, 10, 0);
			m.end().end();
		});
		to.add("red_panda", "Panda Rosso", "Red Panda", EPIC, m -> {
			furBody(m, 0xB84A20, 0x3A1E18, 0x3A1E18, null);
			tail(m, 8, -5.5f, 6, 3.6f, 3, 2.2f, 9, 12, 0.4f, 0xB84A20, 0xE89A50, 0x5A2A18);
			furHead(m, 0xB84A20, WHITE, BLACK, (x, y, z) -> z > 8 && (y > 12 && Math.abs(x) > 1.2f || y < 10 && Math.abs(x) > 2) ? WHITE : -1);
			ears(m, 3.2f, 13.6f, 5.5f, 2.6f, 2.6f, WHITE, 0x5A2A18, 14, 0);
			m.end().end();
		});
		to.add("panda", "Pandino", "Baby Panda", COMMON, m -> {
			body(m, 0.8f, 0.45f);
			m.paint((x, y, z) -> y > 6.5f ? 0x24242C : -1).c(WHITE).block(0, 1.5f, 0, 8, 7.5f, 6.5f).paint(null);
			m.mirrored(() -> {
				m.c(0x24242C).block(2.4f, 0, 2.6f, 2.8f, 2.6f, 4).c(0x4A4A56).cube(1.5f, 0.6f, 4.6f, 1.8f, 1.6f, 0.3f);
			});
			// sgranocchia il bambù
			m.joint(0, 6.5f, 2, t -> a(-6 * Math.abs(s(t, 1.4f, 0)) * event(t, 6, 1, 3.6f), 0, 0));
			m.mirrored(() -> m.c(0x24242C).push().at(3.4f, 7, 1.6f).rot(-62, -26, 0).block(0, -5, 0, 2.4f, 5.4f, 2.4f).pop());
			m.c(0x6ABF4A).push().at(0, 6.6f, 6.6f).rot(0, 0, 66).block(0, -5, 0, 1, 11, 1).c(0x3C8A2E).block(0, 0, 0, 1.2f, 0.6f, 1.2f).block(0, 3, 0, 1.2f, 0.6f, 1.2f).c(0x8CDC5A).block(1, 5, 0, 2, 1, 0.5f).pop();
			m.end();
			head(m, 0, 8.5f, 0);
			m.paint((x, y, z) -> z > 3 && Math.abs(x) > 1.2f && Math.abs(x) < 3.8f && y > 10.6f && y < 13.4f ? 0x24242C : -1).c(WHITE).cube(-4.5f, 8.5f, -3, 9, 7.5f, 7).paint(null);
			m.c(WHITE).cube(-1.5f, 9, 3.8f, 3, 2, 1.2f);
			nose(m, 10.4f, 5, BLACK);
			eyes(m, 2.4f, 11.2f, 4, 1.2f, 1.6f, WHITE, BLACK);
			ears(m, 3.6f, 15.6f, 0, 2.8f, 2.4f, 0x24242C, 0x3A3A46, 12, 0);
			m.end().end();
		});
		to.add("bunny", "Coniglietto", "Bunny", COMMON, m -> {
			m.bone((mat, t) -> {
				float hop = Math.max(0, s(t, 1, 0)) * (0.4f + 0.6f * event(t, 5, 1, 3));
				mat.translate(0, 3 * hop, 0).rotateX(-0.2f * hop);
			});
			m.c(0xF2E2D0).cube(-3, 1.5f, -5, 6, 5.5f, 8).c(WHITE).cube(-2, 1.2f, -4, 4, 0.5f, 6).block(0, 3.5f, -5.8f, 3, 3, 2.4f);
			legs(m, 0xF2E2D0, WHITE, 2, 1.8f, -3, 2, 2);
			head(m, 0, 6, 2);
			m.c(0xF2E2D0).cube(-3.5f, 5.5f, 1.5f, 7, 6, 6).c(WHITE).cube(-1.5f, 5.8f, 7.2f, 3, 2, 0.8f);
			nose(m, 7.4f, 8, 0xF08AA0);
			m.c(WHITE).cube(-0.7f, 5, 7.3f, 1.4f, 1, 0.5f, 0.7f);
			beads(m, 2.3f, 8, 7.5f);
			ears(m, 1.8f, 11.4f, 3.5f, 2, 6, 0xF2E2D0, PINK, 6, -14);
			m.end().end();
		});
		to.add("hedgehog", "Riccio", "Hedgehog", RARE, m -> {
			body(m, 0.7f, 0.6f);
			m.c(0xF0D4B0).cube(-3.5f, 1, -4, 7, 4, 9).c(0x6E4630).cube(-4, 3, -5, 8, 5, 8);
			for (int i = 0; i < 5; i++) {
				for (int j = 0; j < 4; j++) {
					int k = i;
					float x = -3.2f + i * 1.6f;
					float z = -4 + j * 2;
					m.joint(x, 8, z, t -> a(-30 - 14 * event(t, 5.5f, 2.5f, 1.2f) + 3 * s(t, 1, k * 0.2f), 0, 0));
					m.c((i + j) % 2 == 0 ? 0x8E6248 : 0x4E3022).block(x, 7.2f, z, 0.9f, 2.6f, 0.9f).c(0xE8D0B8).block(x, 9.6f, z, 0.6f, 0.8f, 0.6f);
					m.end();
				}
			}
			m.mirrored(() -> {
				for (int j = 0; j < 4; j++) {
					m.c(j % 2 == 0 ? 0x8E6248 : 0x4E3022).push().at(4, 5.6f, -3.6f + j * 2).rot(0, 0, -62).block(0, -0.4f, 0, 0.9f, 2.6f, 0.9f).pop();
				}
			});
			legs(m, 0xF0D4B0, 0xE0B890, 2.2f, 3, -3, 1.4f, 1.6f);
			m.c(0xF0D4B0).cube(-2.5f, 2, 4.5f, 5, 4, 2).cube(-1.2f, 2.2f, 6.2f, 2.4f, 2, 1.6f);
			nose(m, 3.8f, 7.9f, BLACK);
			beads(m, 2, 3.8f, 6.5f);
			ears(m, 2.8f, 6, 4.6f, 1.6f, 1.6f, 0xD8B088, PINK, 14, 0);
			m.end();
		});
		to.add("unicorn", "Unicorno", "Unicorn", LEGENDARY, m -> {
			int[] mane = {0xFF8FC7, 0xC79BFF, 0x8CD8FF, 0x9AF0B4, 0xFFE68A};
			furBody(m, WHITE, 0xF2E8FF, 0xC79BFF, null);
			for (int i = 0; i < 4; i++) {
				int k = i;
				m.joint(0, 8, -5.5f - i * 1.6f, t -> a(i(k) + 5 * s(t, 0.5f, -k * 0.1f), 12 * s(t, 0.5f, -k * 0.12f), 0));
				m.c(mane[i]).cube(-1.5f, 6.6f, -8 - i * 1.6f, 3, 2.8f, 2.8f);
			}
			m.end().end().end().end();
			head(m, 0, 9, 2.5f);
			m.c(WHITE).cube(-2, 7, 1, 4, 6, 4).cube(-3, 11, 2, 6, 5.5f, 6).cube(-2.2f, 11, 7.8f, 4.4f, 3.4f, 3).c(0xF2C0D8).cube(-2.2f, 11, 10.4f, 4.4f, 3, 0.8f);
			m.c(0xB88AA8).cube(-1.4f, 12.4f, 11, 0.7f, 0.7f, 0.4f, 0.7f).cube(0.7f, 12.4f, 11, 0.7f, 0.7f, 0.4f, 0.7f);
			beads(m, 2.2f, 13.2f, 8);
			for (int i = 0; i < 4; i++) {
				m.c(i % 2 == 0 ? GOLD : 0xFFE9A0).push().at(0, 16.4f, 6.2f).rot(24, 0, 0).block(0, i * 1.3f, 0, 1.8f - i * 0.35f, 1.4f, 1.8f - i * 0.35f).pop();
			}
			for (int i = 0; i < 5; i++) {
				int k = i;
				m.joint(0, 15.5f - i * 1.7f, 1.6f, t -> a(0, 0, 8 * s(t, 0.6f, k * 0.14f)));
				m.c(mane[i]).cube(-1.2f, 14.6f - i * 1.8f, -0.4f, 2.4f, 2.4f, 2.6f).end();
			}
			ears(m, 2.2f, 16.2f, 3.6f, 1.6f, 2.2f, WHITE, PINK, 8, 0);
			m.end().end();
			sparks(m, 6, 10, 2, 16, 1.2f, 0xFFE68A, 0xFF8FC7, 0x8CD8FF);
		});
		to.add("turtle", "Tartarughina", "Turtle", COMMON, m -> {
			body(m, 1, 0.4f);
			Mesh.Paint shell = (x, y, z) -> Math.floorMod((int) Math.floor(x + 8), 4) == 0 || Math.floorMod((int) Math.floor(z + 8), 4) == 0 ? 0x2E6B34 : -1;
			m.c(0xE8D890).cube(-4, 2, -4.5f, 8, 1.5f, 9).paint(shell).c(0x4FA050).cube(-4.5f, 3.2f, -5, 9, 2.4f, 10).cube(-3.5f, 5.5f, -4, 7, 1.6f, 8).paint(null);
			m.mirrored(() -> {
				m.joint(4, 3, 3, t -> a(0, 12 * s(t, 0.5f, 0.25f), -20 + 26 * s(t, 0.5f, 0)));
				m.c(0x8CC86A).cube(3.5f, 2.2f, 1.4f, 5, 1.2f, 2.8f).cube(7.5f, 2.2f, 0.2f, 1.6f, 1.2f, 2.6f).end();
				m.joint(3, 3, -4, t -> a(0, -10 * s(t, 0.5f, 0), -14 * s(t, 0.5f, 0.1f)));
				m.c(0x8CC86A).cube(2.4f, 2.2f, -6.5f, 2.4f, 1.2f, 3).end();
			});
			// ogni tanto si nasconde nel guscio
			m.bone((mat, t) -> mat.translate(0, 0, -4.4f * event(t, 8, 4, 1.8f)));
			head(m, 0, 4, 5);
			m.c(0x8CC86A).cube(-1.4f, 2.6f, 3.6f, 2.8f, 2.6f, 3).cube(-2.4f, 2.4f, 5.6f, 4.8f, 4.4f, 4.4f);
			beads(m, 1.6f, 4.4f, 10);
			m.c(0x5A9A44).cube(-1, 3.2f, 9.9f, 2, 0.5f, 0.3f, 0.5f);
			m.end().end().end();
		});

		// ------------------------------------------------------------------ uccelli

		to.add("parrot", "Pappagallo", "Parrot", COMMON, m -> {
			bird(m, 0xD8323A, 0xD8323A, 0xD8323A, 0xFFD84A, 0x3C82F0, 0x35353F, WHITE);
			m.end().end();
		});
		to.add("owl", "Gufetto", "Owl", RARE, m -> {
			bird(m, 0x8A5F3E, 0xE0C49A, 0x8A5F3E, 0x6E4A30, 0x5A3A26, ORANGE, 0xFFE04A);
			m.mirrored(() -> m.c(0x6E4A30).push().at(3, 14.4f, 1).rot(0, 0, -22).block(0, 0, 0, 1.6f, 2.4f, 1.4f).pop());
			m.end().end();
		});
		to.add("phoenix_chick", "Pulcino di Fenice", "Phoenix Chick", MYTHIC, m -> {
			bird(m, 0xF26A1E, 0xFFC84A, 0xF2501E, 0xFFB02E, 0xFFE27A, 0xFFE9A0, WHITE);
			for (int i = -1; i <= 1; i++) {
				int k = i;
				m.joint(i * 1.4f, 14.5f, 0, t -> a(-14 + 8 * s(t, 1.2f, k * 0.3f), 0, -k * 16));
				m.glow(i == 0 ? 0xFFE27A : 0xFF9A2E).block(i * 1.4f, 14, 0, 1.2f, i == 0 ? 4 : 3, 1.2f).end();
			}
			m.end().end();
			sparks(m, 12, 6, 0, 18, 1.5f, 0xFFD23C, 0xFF8A1E, 0xE8431E);
		});
		to.add("penguin", "Pinguino", "Penguin", RARE, m -> {
			m.bone((mat, t) -> mat.translate(0, 0.5f * Math.abs(s(t, 0.7f, 0)), 0).rotateZ(0.11f * s(t, 0.7f, 0)));
			m.c(0x252B3A).block(0, 1, 0, 8, 9, 6.5f).c(WHITE).cube(-3, 1.4f, 3, 6, 8, 0.6f);
			m.mirrored(() -> {
				m.c(ORANGE).cube(0.8f, 0, 0.5f, 2.6f, 1, 4);
				m.joint(4, 9, 0, t -> a(0, 0, 18 + 14 * s(t, 1.4f, 0) + 50 * event(t, 6, 3, 1.4f)));
				m.c(0x252B3A).cube(3.9f, 2.5f, -1.8f, 1, 6.8f, 3.6f).end();
			});
			head(m, 0, 10, 0);
			m.paint((x, y, z) -> z > 2.9f && y < 14 && Math.abs(x) > 0.9f ? WHITE : -1).c(0x252B3A).block(0, 10, 0, 7, 6, 6).paint(null);
			m.c(ORANGE).cube(-1.5f, 11.4f, 3, 3, 1.4f, 2);
			beads(m, 2, 12.6f, 3);
			m.end();
			// sciarpa
			m.c(0xD8323A).block(0, 9.2f, 0, 8.2f, 1.8f, 7);
			m.joint(2.4f, 9.4f, 3.6f, t -> a(8 * s(t, 0.8f, 0), 0, 6 * s(t, 0.6f, 0)));
			m.c(0xD8323A).cube(1.4f, 5.2f, 3.4f, 2, 4.6f, 0.8f).c(WHITE).cube(1.4f, 4.6f, 3.4f, 2, 0.8f, 0.8f).end();
			m.end();
		});
		to.add("duck", "Paperella", "Duckling", COMMON, m -> {
			m.bone((mat, t) -> mat.translate(0, 0.8f * s(t, 0.6f, 0), 0).rotateX(0.08f * s(t, 0.6f, 0.25f)).rotateZ(0.05f * s(t, 0.3f, 0)));
			m.c(0xFFD93C).cube(-3.5f, 1, -4.5f, 7, 5, 8.5f).cube(-2, 5, -6, 4, 2, 2.4f);
			m.mirrored(() -> {
				m.joint(3.5f, 5, 1, t -> a(0, 0, 8 + 40 * event(t, 5, 2, 1) * Math.abs(s(t, 3, 0))));
				m.c(0xF2BE28).cube(3.4f, 2, -3.5f, 0.9f, 3.4f, 5.4f).end();
				m.c(ORANGE).cube(0.8f, 0, -0.5f, 2, 1.1f, 2.8f);
			});
			head(m, 0, 6, 2);
			m.c(0xFFD93C).cube(-2.8f, 5.6f, 0, 5.6f, 5.6f, 5.4f).push().at(0, 11, 2).rot(-20, 0, 0).block(0, 0, 0, 1, 1.6f, 1).pop();
			m.c(ORANGE).cube(-1.8f, 7.4f, 5.3f, 3.6f, 0.9f, 2.4f);
			m.joint(0, 7.4f, 5.3f, t -> a(22 * event(t, 5, 2, 1) * Math.abs(s(t, 3, 0)), 0, 0));
			m.c(0xD87018).cube(-1.6f, 6.6f, 5.3f, 3.2f, 0.8f, 2).end();
			beads(m, 1.9f, 8.4f, 5.4f);
			m.end().end();
		});

		// ------------------------------------------------------------------ acqua

		to.add("axolotl", "Axolotl", "Axolotl", COMMON, m -> {
			body(m, 1.1f, 0.45f);
			m.c(0xF7A8C8).cube(-2.5f, 2.5f, -6, 5, 3.5f, 8.5f).c(0xE87AA8).cube(-0.5f, 6, -6, 1, 1.2f, 7);
			legs(m, 0xF7A8C8, 0xE87AA8, 2.6f, 1, -4.5f, 2.6f, 1.2f);
			tail(m, 4.4f, -5.5f, 4, 3, 1.2f, 2.4f, 2, 20, 0.6f, 0xF7A8C8, 0xF7A8C8, 0xE87AA8, 0xE87AA8);
			head(m, 0, 4.5f, 2);
			m.c(0xF7A8C8).cube(-4.5f, 2, 1.8f, 9, 5.5f, 6);
			m.mirrored(() -> {
				for (int i = 0; i < 3; i++) {
					int k = i;
					m.joint(4.3f, 6.4f - i * 1.8f, 2.8f, t -> a(0, 14 * s(t, 0.7f, k * 0.15f), 10 * s(t, 0.5f, k * 0.2f)));
					m.push().at(4.3f, 6.4f - i * 1.8f, 2.8f).rot(0, 24, 34 - i * 28).c(0xE0487E).cube(0, -0.5f, -0.5f, 4, 1, 1).c(0xF27AA2).cube(1, 0.4f, -0.5f, 1, 1, 1).cube(3, 0.4f, -0.5f, 1, 1, 1).pop().end();
				}
			});
			beads(m, 3.2f, 4.2f, 7.8f);
			m.c(0xC8507E, Material.PIXEL).cube(-1.5f, 3.6f, 7.7f, 3, 0.5f, 0.3f, 0.5f).cube(-2, 4, 7.7f, 0.5f, 0.5f, 0.3f, 0.5f).cube(1.5f, 4, 7.7f, 0.5f, 0.5f, 0.3f, 0.5f);
			m.end().end();
		});
		to.add("shark_pup", "Squaletto", "Shark Pup", EPIC, m -> {
			Mesh.Paint two = (x, y, z) -> y < 5 ? 0xE6EEF4 : -1;
			m.bone((mat, t) -> mat.translate(0, 1.1f * s(t, 0.5f, 0), 0).rotateY(0.14f * s(t, 0.7f, 0)));
			m.paint(two).c(0x5484A4).cube(-3.5f, 2.5f, -4, 7, 6, 8).cube(-3, 3.5f, 4, 6, 5, 5).paint(null);
			m.c(0x3E6A88).cube(-0.6f, 8.4f, -2, 1.2f, 2, 3.6f).cube(-0.6f, 10.2f, -2, 1.2f, 1.6f, 2);
			m.mirrored(() -> {
				m.joint(3.4f, 4.4f, 1, t -> a(0, 0, -24 + 14 * s(t, 0.5f, 0.2f)));
				m.c(0x3E6A88).cube(3.2f, 3.8f, -1.2f, 4.4f, 1, 3).end();
			});
			m.joint(0, 5.5f, -4, t -> a(0, 22 * s(t, 0.7f, 0.25f), 0));
			m.paint(two).c(0x5484A4).cube(-2, 3.6f, -7.5f, 4, 4, 4).paint(null);
			m.joint(0, 5.5f, -7, t -> a(0, 26 * s(t, 0.7f, 0.1f), 0));
			m.c(0x3E6A88).cube(-0.6f, 5.4f, -10, 1.2f, 4.6f, 2.6f).cube(-0.6f, 2.6f, -9.4f, 1.2f, 3, 2).end().end();
			// morde l'aria
			m.joint(0, 4, 4, t -> a(8 + 22 * event(t, 5, 2, 1.6f) * Math.abs(s(t, 1.8f, 0)), 0, 0));
			m.c(0xE6EEF4).cube(-2.6f, 1.8f, 3.6f, 5.2f, 1.2f, 4.6f);
			for (int i = 0; i < 4; i++) {
				m.c(WHITE).cube(-2.2f + i * 1.2f, 2.9f, 7.4f, 0.7f, 0.8f, 0.6f, 0.7f);
			}
			m.end();
			for (int i = 0; i < 4; i++) {
				m.c(WHITE).cube(-2.3f + i * 1.3f, 2.8f, 8.2f, 0.7f, 0.9f, 0.6f, 0.7f);
			}
			m.mirrored(() -> m.c(BLACK, Material.PIXEL).cube(2.9f, 6, 6.2f, 0.4f, 1.4f, 1.4f, 0.7f).c(0xFFFFFF, Material.PIXEL).cube(3, 6.8f, 6.9f, 0.5f, 0.6f, 0.6f, 0.6f));
			m.end();
		});
		to.add("octopus", "Polpetto", "Baby Octopus", RARE, m -> {
			m.bone((mat, t) -> {
				float k = s(t, 0.5f, 0);
				mat.translate(0, 1.6f * k, 0).scale(1 - 0.05f * k, 1 + 0.07f * k, 1 - 0.05f * k);
			});
			m.paint((x, y, z) -> y > 10 && Math.floorMod((int) Math.floor(x * 5) + (int) Math.floor(z * 3), 11) == 0 ? 0xFFB08A : -1).c(0xF2704A).block(0, 5, 0, 9, 8, 8.5f).block(0, 12.5f, -0.5f, 7, 1.6f, 6.5f).paint(null);
			for (int i = 0; i < 8; i++) {
				int k = i;
				m.push().rot(0, i * 45 + 22, 0);
				m.joint(0, 5.4f, 3, t -> a(-26 + 18 * s(t, 0.5f, 0.2f + k * 0.04f), 0, 0));
				m.c(0xF2704A).cube(-0.9f, 2.4f, 2.2f, 1.8f, 3.4f, 1.8f);
				m.joint(0, 2.6f, 3, t -> a(-20 + 24 * s(t, 0.5f, 0.05f + k * 0.04f), 0, 0));
				m.c(0xE05A38).cube(-0.7f, -0.6f, 2.4f, 1.4f, 3.4f, 1.4f).c(0xFFC0A0).cube(-0.4f, -0.4f, 2.2f, 0.8f, 3, 0.3f).end().end();
				m.pop();
			}
			beads(m, 2.2f, 7.4f, 4.3f);
			m.c(0x9A3420, Material.PIXEL).cube(-0.6f, 6.6f, 4.2f, 1.2f, 0.6f, 0.3f, 0.6f).c(0xFF9A9A, Material.PIXEL).cube(3, 6.4f, 4.2f, 1.2f, 0.7f, 0.2f, 0.6f).cube(-4.2f, 6.4f, 4.2f, 1.2f, 0.7f, 0.2f, 0.6f);
			m.end();
		});
		to.add("jellyfish", "Medusa Luminosa", "Glowing Jellyfish", LEGENDARY, m -> {
			m.bone((mat, t) -> {
				float k = s(t, 0.6f, 0);
				mat.translate(0, 2 * k, 0).scale(1 + 0.12f * k, 1 - 0.1f * k, 1 + 0.12f * k);
			});
			m.glow(0xC08CFF).block(0, 8, 0, 9, 4, 9).glow(0xD8B4FF).block(0, 11.8f, 0, 7, 1.8f, 7).glow(0x8CE0FF).block(0, 7.2f, 0, 9.6f, 1, 9.6f);
			for (int i = 0; i < 9; i++) {
				int k = i;
				float x = (i % 3 - 1) * 3;
				float z = (i / 3 - 1) * 3;
				m.joint(x, 7.4f, z, t -> a(12 * s(t, 0.4f, k * 0.17f), 0, 12 * s(t, 0.35f, k * 0.11f)));
				m.glow(i % 2 == 0 ? 0xFF9AE0 : 0x8CE0FF).block(x, 3.6f, z, 0.9f, 4, 0.9f);
				m.joint(x, 3.8f, z, t -> a(18 * s(t, 0.4f, k * 0.17f - 0.15f), 0, 16 * s(t, 0.35f, k * 0.11f - 0.15f)));
				m.glow(i % 2 == 0 ? 0xFFC0EC : 0xC0F0FF).block(x, 0, z, 0.7f, 4, 0.7f).end().end();
			}
			beads(m, 2, 8.6f, 4.5f);
			m.end();
		});

		// ------------------------------------------------------------------ piccoli volanti

		to.add("bee", "Apetta Buz", "Buz the Bee", COMMON, m -> {
			m.bone((mat, t) -> mat.translate(0.8f * s(t, 0.45f, 0), 1 * s(t, 0.9f, 0), 0.6f * s(t, 0.3f, 0)).rotateZ(-0.1f * s(t, 0.45f, 0.25f)));
			m.paint((x, y, z) -> z < 2.5f && Math.floorMod((int) Math.floor(z + 10), 4) < 2 ? 0x2E2420 : -1).c(0xFFC22E).cube(-3.5f, 2, -5, 7, 6.5f, 10).paint(null).c(0x2E2420).cube(-0.4f, 4, -6.4f, 0.8f, 0.8f, 1.6f);
			beads(m, 2.2f, 4.6f, 5);
			m.c(0xFF9A9A, Material.PIXEL).cube(2.2f, 3.4f, 5, 1, 0.7f, 0.2f, 0.5f).cube(-3.2f, 3.4f, 5, 1, 0.7f, 0.2f, 0.5f);
			m.mirrored(() -> {
				m.joint(1.4f, 8.4f, 4, t -> a(10 * s(t, 0.8f, 0), 0, -10 * s(t, 0.6f, 0)));
				m.c(0x2E2420).push().at(1.4f, 8.3f, 4).rot(28, 0, -14).block(0, 0, 0, 0.6f, 3, 0.6f).block(0, 2.6f, 0.3f, 1, 1, 1).pop().end();
				m.joint(1.2f, 8.5f, 0, t -> a(0, 0, 18 + 34 * s(t, 9, 0)));
				m.c(0xD4ECFF).cube(1, 8.4f, -2.8f, 5.5f, 0.5f, 4.6f).c(0xA8D0F0).cube(6, 8.4f, -1.8f, 1, 0.5f, 2.8f).end();
				for (int i = 0; i < 3; i++) {
					m.c(0x2E2420).cube(1.6f, 0.8f, -2.6f + i * 2.4f, 0.7f, 1.4f, 0.7f, 0.7f);
				}
			});
			m.end();
		});
		to.add("bat", "Pipistrello", "Baby Bat", RARE, m -> {
			m.bone((mat, t) -> mat.translate(0, 1.4f * s(t, 1.6f, 0.25f), 0));
			m.c(0x4A3A5A).block(0, 3, 0, 5, 5.5f, 4.5f).c(0x7A648E).cube(-1.5f, 3.4f, 2, 3, 4, 0.5f);
			m.mirrored(() -> m.c(0x35283F).block(1.2f, 1.8f, 0, 1, 1.4f, 1.4f));
			wings(m, 2.2f, 6.2f, -0.4f, 10, 46, 1.6f, 0, 0.75f, "bw", new int[] {0x2A2034, 0x6E4A86}, BAT);
			head(m, 0, 8, 0);
			m.c(0x4A3A5A).block(0, 8, 0.4f, 6, 5, 5.2f);
			ears(m, 2.4f, 12.6f, 0.4f, 2.4f, 4, 0x4A3A5A, PINK, 14, 0);
			eyes(m, 1.7f, 9.8f, 3, 1.6f, 2, 0xFFE04A, BLACK);
			nose(m, 9, 3.1f, PINK);
			m.c(WHITE, Material.PIXEL).cube(0.6f, 8, 3, 0.5f, 0.8f, 0.3f, 0.5f).cube(-1.1f, 8, 3, 0.5f, 0.8f, 0.3f, 0.5f);
			m.end().end();
		});
		to.add("butterflies", "Farfalle", "Butterflies", RARE, m -> {
			int[][] colors = {{0x2E2036, 0xF27AC0, 0xFFD0EC}, {0x1E2A3E, 0x4FA8F0, 0xC0E8FF}, {0x3A2410, 0xF7A02E, 0xFFE4A0}};
			for (int i = 0; i < 3; i++) {
				int k = i;
				m.bone((mat, t) -> {
					float w = t * (0.9f + k * 0.15f) + k * 2.1f;
					mat.translate(5 * (float) Math.cos(w), 4 + k * 4 + 1.8f * s(t, 0.6f, k * 0.3f), 5 * (float) Math.sin(w)).rotateY(-w).rotateX(-0.5f);
				});
				m.c(colors[i][0]).block(0, -0.4f, 0, 0.7f, 0.8f, 3.4f);
				m.mirrored(() -> {
					m.joint(0.3f, 0, 0, t -> a(0, 0, 18 + 54 * s(t, 2.4f + k * 0.3f, 0)));
					m.push().at(2.3f, 0, 0.1f).rot(90, 0, 0).art(0, 0, 0, 0.6f, 0.35f, "bwl", colors[k], ".bbbbb.", "bwwwwwb", "bwllwwb", "bwwwwb.", "bbwwb..", "bwlwwb.", ".bwwb..", "..bb...").pop().end();
				});
				m.end();
			}
		});
		to.add("ghost", "Fantasmino", "Little Ghost", EPIC, m -> {
			m.bone((mat, t) -> mat.translate(0, 1.6f * s(t, 0.4f, 0), 0).rotateY(0.25f * s(t, 0.2f, 0)));
			m.glow(0xE4EAFF).block(0, 4, 0, 8, 9, 7).block(0, 12.8f, 0, 6, 1.4f, 5);
			for (int i = 0; i < 4; i++) {
				int k = i;
				float x = -3 + i * 2;
				m.joint(x, 4.4f, 0, t -> a(18 * s(t, 0.6f, k * 0.2f), 0, 0));
				m.glow(0xD0DAFF).block(x, 4 - (i % 2 == 0 ? 3 : 2), 0, 2, i % 2 == 0 ? 3.2f : 2.2f, 6.4f).end();
			}
			m.mirrored(() -> {
				m.joint(4, 8.5f, 1, t -> a(-30 - 60 * event(t, 5, 2, 1.4f), 0, 10 + 8 * s(t, 0.7f, 0)));
				m.glow(0xE4EAFF).cube(3.8f, 5, 0, 1.8f, 3.8f, 2).end();
			});
			beads(m, 1.9f, 9, 3.6f);
			// apre la bocca per fare "buuu"
			m.grow(0, 7.6f, 3.5f, t -> a(1, 0.4f + 1.3f * event(t, 5, 2, 1.4f), 1));
			m.c(0x3A3650, Material.PIXEL).cube(-0.9f, 6.8f, 3.4f, 1.8f, 1.6f, 0.4f, 0.6f).end();
			m.glow(0xFFB0D0).cube(2.6f, 7.6f, 3.4f, 1.2f, 0.7f, 0.3f, 0.6f).cube(-3.8f, 7.6f, 3.4f, 1.2f, 0.7f, 0.3f, 0.6f);
			m.end();
		});

		// ------------------------------------------------------------------ strani

		to.add("slime", "Slime", "Slime", COMMON, m -> {
			m.bone((mat, t) -> {
				float k = Math.max(0, s(t, 0.9f, 0));
				float land = Math.max(0, -s(t, 0.9f, 0));
				mat.translate(0, 4 * k, 0).scale(1 + 0.16f * land - 0.06f * k, 1 - 0.24f * land + 0.1f * k, 1 + 0.16f * land - 0.06f * k);
			});
			m.paint((x, y, z) -> Math.abs(x) > 3.6f && Math.abs(z) > 3.6f ? 0x4AA83E : y > 8.9f && x + z > 4 ? 0xB4F59A : -1).c(0x6AD45A).block(0, 0, 0, 10, 9, 10).paint(null);
			beads(m, 2.4f, 4, 5);
			m.c(0x2A6A24, Material.PIXEL).cube(-1, 2.6f, 4.9f, 2, 0.6f, 0.3f, 0.5f).cube(-1.5f, 3, 4.9f, 0.6f, 0.6f, 0.3f, 0.5f).cube(0.9f, 3, 4.9f, 0.6f, 0.6f, 0.3f, 0.5f).c(0xFF9AB0, Material.PIXEL).cube(3, 2.8f, 4.9f, 1.2f, 0.8f, 0.2f, 0.6f).cube(-4.2f, 2.8f, 4.9f, 1.2f, 0.8f, 0.2f, 0.6f);
			m.joint(0, 9, 0, t -> a(0, 0, 14 * s(t, 0.9f, 0.1f)));
			m.c(0x3C8A34).block(0, 8.8f, 0, 0.8f, 2.4f, 0.8f).c(0x8CE070).cube(0, 10.6f, -0.8f, 2.6f, 0.8f, 1.6f).end();
			m.end();
		});
		to.add("frog", "Ranocchio", "Froggy", COMMON, m -> {
			m.bone((mat, t) -> {
				float hop = event(t, 4, 2.6f, 0.8f);
				mat.translate(0, 4 * hop + 0.4f * s(t, 0.6f, 0), 0).rotateX(-0.25f * hop);
			});
			m.paint((x, y, z) -> y > 6.8f && Math.floorMod((int) Math.floor(x * 3 + z * 5), 7) == 0 ? 0x2E7A34 : -1).c(0x5AB84A).cube(-4, 1.2f, -4, 8, 5.8f, 8.5f).paint(null).c(0xE8F0A8).cube(-3.2f, 1, -3, 6.4f, 3, 7.8f);
			m.mirrored(() -> {
				m.c(0x5AB84A).cube(1.6f, 6.6f, 1, 2.8f, 2.6f, 2.8f).cube(3, 0, -4, 2.4f, 3, 4).cube(3, 0, -1, 2, 0.8f, 3).cube(2.6f, 0, 2.4f, 1.6f, 2, 1.6f).cube(2.2f, 0, 3.4f, 2.4f, 0.6f, 2);
			});
			eyes(m, 3, 7, 3.9f, 1.8f, 1.8f, 0xFFE46A, BLACK);
			m.c(0x2E7A34, Material.PIXEL).cube(-3, 4, 4.4f, 6, 0.5f, 0.3f, 0.5f);
			// gola che si gonfia e linguaccia
			m.grow(0, 2.6f, 4, t -> a(1, 1, 1 + 1.6f * Math.max(0, s(t, 0.6f, 0))));
			m.c(0xF2F6C0).cube(-2, 1.4f, 4, 4, 2.2f, 0.9f).end();
			m.grow(0, 4, 4.2f, t -> a(1, 1, 8 * event(t, 5.5f, 1, 0.5f)));
			m.c(0xF0607E).cube(-0.6f, 3.8f, 4.2f, 1.2f, 0.7f, 1).end();
			m.end();
		});
		to.add("robot", "Robottino", "Robot Buddy", EPIC, m -> {
			m.bone((mat, t) -> mat.translate(0, 1 * s(t, 0.6f, 0), 0));
			m.c(0xB9C3D1).block(0, 3.5f, 0, 7, 5.5f, 5.5f).c(0x59627A).block(0, 8.6f, 0, 3, 1.4f, 3).cube(-2.2f, 4.6f, 2.6f, 4.4f, 3, 0.4f);
			for (int i = 0; i < 3; i++) {
				int k = i;
				m.grow(-1.4f + i * 1.4f, 6, 2.9f, t -> a((t * 1.5f + k * 0.33f) % 1 < 0.5f ? 1.2f : 0.7f, (t * 1.5f + k * 0.33f) % 1 < 0.5f ? 1.2f : 0.7f, 1));
				m.glow(i == 0 ? 0xFF5A5A : i == 1 ? 0xFFD84A : 0x5AFF9A).cube(-1.8f + i * 1.4f, 5.6f, 2.8f, 0.8f, 0.8f, 0.5f, 0.8f).end();
			}
			// getto al posto delle gambe
			m.c(0x59627A).block(0, 2.4f, 0, 4, 1.4f, 3.6f);
			for (int i = 0; i < 3; i++) {
				int k = i;
				m.grow(0, 2.4f, 0, t -> a(1, 0.8f + 0.5f * s(t, 5, k * 0.3f), 1));
				m.glow(i == 0 ? 0x2BE8FF : i == 1 ? 0x8CF4FF : 0xFFFFFF).block(0, 2.4f - (3.4f - i), 0, 3 - i * 0.9f, 3.4f - i, 2.8f - i * 0.9f).end();
			}
			m.mirrored(() -> {
				m.joint(3.6f, 8, 0, t -> a(-20 - 20 * s(t, 0.5f, 0), 0, 12 + 110 * event(t, 6, 3, 1.6f) + 14 * s(t, 2, 0) * event(t, 6, 3, 1.6f)));
				m.c(0x8793A5).cube(3.6f, 4.4f, -1, 1.6f, 4, 2).c(0x59627A).cube(3.4f, 3, -1.2f, 0.7f, 1.6f, 2.4f).cube(4.8f, 3, -1.2f, 0.7f, 1.6f, 2.4f).end();
			});
			head(m, 0, 10, 0);
			m.c(0xC8D0DC).block(0, 9.8f, 0, 8, 6, 6.5f).c(0x1E2433).cube(-3.2f, 10.8f, 3.1f, 6.4f, 4, 0.5f);
			m.mirrored(() -> {
				m.grow(0, 12.9f, 0, t -> a(1, 1 - 0.85f * event(t, 3.4f, 1, 0.4f), 1));
				m.glow(0x3CF0C0).cube(0.9f, 12, 3.4f, 1.6f, 1.8f, 0.4f, 0.8f).end();
			});
			m.glow(0x3CF0C0).cube(-1, 11.1f, 3.4f, 2, 0.5f, 0.4f, 0.5f);
			m.c(0x59627A).block(0, 15.6f, 0, 0.7f, 2.2f, 0.7f);
			m.grow(0, 18.2f, 0, t -> a(1 + 0.25f * s(t, 1, 0), 1 + 0.25f * s(t, 1, 0), 1 + 0.25f * s(t, 1, 0)));
			m.glow(0xFF5A5A).block(0, 17.4f, 0, 1.6f, 1.6f, 1.6f).end();
			m.end().end();
		});
		to.add("snow_buddy", "Pupazzetto di Neve", "Snow Buddy", RARE, m -> {
			m.bone((mat, t) -> mat.translate(0, 0.8f * Math.abs(s(t, 0.8f, 0)), 0).rotateZ(0.06f * s(t, 0.8f, 0)));
			m.c(WHITE).block(0, 0, 0, 8, 6, 7.5f).c(BLACK, Material.PIXEL).cube(-0.5f, 3.8f, 3.7f, 1, 1, 0.5f, 1).cube(-0.5f, 1.8f, 3.7f, 1, 1, 0.5f, 1);
			m.mirrored(() -> {
				m.joint(4, 4.5f, 0, t -> a(0, 0, 26 + 10 * s(t, 1.2f, 0) + 30 * event(t, 5, 2, 1.6f)));
				m.c(0x7A4A2B, Material.WOOD).cube(3.8f, 4, -0.5f, 4.4f, 1, 1).cube(6.6f, 4.8f, -0.5f, 0.8f, 1.6f, 0.8f).end();
			});
			m.c(0xD8323A).block(0, 5.6f, 0, 7, 1.8f, 6.6f).cube(1.4f, 2.6f, 3.2f, 1.8f, 3.6f, 0.9f);
			head(m, 0, 7, 0);
			m.c(WHITE).block(0, 7, 0, 6.5f, 5.6f, 6);
			beads(m, 1.7f, 9.4f, 3);
			m.c(ORANGE).cube(-0.6f, 8.6f, 2.9f, 1.2f, 1.2f, 1.6f).cube(-0.4f, 8.7f, 4.4f, 0.8f, 0.8f, 1.4f, 0.8f);
			// saluta col cappello
			m.bone((mat, t) -> mat.translate(0, 1.8f * event(t, 5, 2, 1.6f), 0));
			m.c(BLACK).block(0, 12.4f, 0, 8, 1, 7.6f).block(0, 13.2f, 0, 5.4f, 4, 5.2f).c(0xD8323A).block(0, 13.2f, 0, 5.8f, 1.2f, 5.6f).end();
			m.end().end();
		});
		to.add("mini_santa", "Mini Babbo Natale", "Mini Santa", EPIC, m -> {
			m.bone((mat, t) -> mat.translate(0, 0.7f * Math.abs(s(t, 1.1f, 0)), 0).rotateZ(0.05f * s(t, 0.55f, 0)));
			m.mirrored(() -> m.c(BLACK).cube(0.4f, 0, -1.6f, 3, 2, 3.8f));
			m.c(0xD8323A).block(0, 1.8f, 0, 8, 6, 6).c(BLACK).block(0, 3.6f, 0, 8.3f, 1.3f, 6.3f).c(GOLD).cube(-1, 3.4f, 3, 2, 1.7f, 0.5f);
			m.c(WHITE, Material.FUR).block(0, 1.6f, 0, 8.4f, 1.2f, 6.4f);
			m.mirrored(() -> {
				m.joint(4, 7, 0, t -> a(0, 0, 14 + 12 * s(t, 1.1f, 0)));
				m.c(0xD8323A).cube(3.9f, 3.6f, -1.2f, 2, 4, 2.4f).c(WHITE, Material.FUR).cube(3.8f, 3, -1.3f, 2.2f, 0.9f, 2.6f).c(0x2E9E5B).cube(3.9f, 1.8f, -1.1f, 2, 1.4f, 2.2f).end();
			});
			head(m, 0, 8, 0);
			m.c(0xF0C9A4).block(0, 8, 0, 6, 5, 5.6f).c(WHITE, Material.FUR).cube(-3.3f, 5.4f, 1, 6.6f, 4.4f, 2.6f).cube(-2, 9.2f, 2.8f, 4, 1, 1.2f);
			m.c(0xE89A80).cube(-0.7f, 10, 2.7f, 1.4f, 1.2f, 1);
			beads(m, 1.6f, 10.8f, 2.8f);
			m.c(WHITE, Material.FUR).block(0, 12.6f, 0, 7, 1.6f, 6.6f).c(0xD8323A).block(0, 14, 0, 5.6f, 2, 5.2f);
			m.joint(0.5f, 15.6f, 0, t -> a(0, 0, -20 + 12 * s(t, 1.1f, 0.1f)));
			m.c(0xD8323A).cube(-1.5f, 15.4f, -1.5f, 4, 2, 3).cube(1.6f, 14.6f, -1, 2.4f, 2, 2).c(WHITE, Material.FUR).cube(3.2f, 13, -1.1f, 2.2f, 2.2f, 2.2f).end();
			m.end().end();
		});
		to.add("little_devil", "Diavoletto", "Little Devil", LEGENDARY, m -> {
			imp(m, 0xC8323E, 0x7A1822, 0xFFE04A);
			m.mirrored(() -> m.c(0x2A1A20).push().at(2.4f, 14.6f, 0).rot(0, 0, -16).block(0, 0, 0, 1.6f, 1.8f, 1.6f).push().at(0, 1.6f, 0).rot(0, 0, 26).block(0, 0, 0, 1, 1.8f, 1).pop().pop());
			m.end();
			tail(m, 4.4f, -2, 4, 1, 1, 2, 22, 16, 0.6f, 0xC8323E, 0xC8323E, 0x7A1822);
			wings(m, 1.6f, 7.4f, -2, 8, 30, 1.1f, 0, 0.6f, "bw", new int[] {0x4A1018, 0xE0505A}, BAT);
			m.joint(-5, 6, 1, t -> a(10 * s(t, 0.6f, 0), 0, 8 * s(t, 0.5f, 0)));
			m.c(0x4A3A40).cube(-5.6f, 0, 1.4f, 0.8f, 12, 0.8f).c(ORANGE).cube(-7.4f, 11.6f, 1.4f, 4.4f, 0.8f, 0.8f).cube(-7.4f, 12, 1.4f, 0.8f, 3, 0.8f).cube(-5.6f, 12, 1.4f, 0.8f, 3.6f, 0.8f).cube(-3.8f, 12, 1.4f, 0.8f, 3, 0.8f).end();
			m.end();
		});
		to.add("little_angel", "Angioletto", "Little Angel", LEGENDARY, m -> {
			imp(m, 0xF0C9A4, 0xF4F7FC, 0x3C82F0);
			m.c(0xFFD45A).block(0, 13.6f, -0.3f, 8, 2, 7).cube(-4, 10, -3.6f, 8, 4, 1.4f);
			m.bone((mat, t) -> mat.translate(0, 0.5f * s(t, 0.7f, 0), 0));
			m.glow(0xFFE98A).cube(-3, 17.4f, -3, 6, 0.8f, 1).cube(-3, 17.4f, 2, 6, 0.8f, 1).cube(-3, 17.4f, -2, 1, 0.8f, 4).cube(2, 17.4f, -2, 1, 0.8f, 4).end();
			m.end();
			// ali da angelo: bordo in alto che sale verso la punta, piume che scendono vicino al corpo
			wings(m, 1.6f, 6.4f, -2, 10, 28, 1, 0, 0.7f, "bwl", new int[] {0xDCE4F2, WHITE, 0xB8C4D8},
					"..........ll", "........llww", "......llwwwl", "....llwwwwl.", "..llwwwwwwl.", "llwwwwwwwl..",
					"wwwwwwwwbl..", "wwwwwwbwl...", "wwbwwbwl....", ".wwbwl......", "..wl........");
			m.end();
			sparks(m, 5, 8, 2, 16, 1, 0xFFE98A, 0xFFFFFF);
		});
		// ------------------------------------------------------------- nuovi
		to.add("calico_cat", "Gattina Calico", "Calico Kitten", COMMON, m -> cat(m, WHITE, WHITE, WHITE, 0x3C8C3C,
				(x, y, z) -> Math.floorMod((int) Math.floor(x * 0.7f + z * 0.5f + y * 0.3f), 5) == 0 ? 0xE8862A : Math.floorMod((int) Math.floor(x * 0.5f - z * 0.6f), 6) == 0 ? 0x2E2A2A : -1));
		to.add("snow_leopard", "Leopardo delle Nevi", "Snow Leopard Cub", COMMON, m -> {
			Mesh.Paint spots = (x, y, z) -> y > 5 && Math.floorMod((int) Math.floor(x * 1.3f) * 3 + (int) Math.floor(z * 1.1f) * 5 + (int) Math.floor(y) * 2, 7) == 0 ? 0x4A4A54 : -1;
			furBody(m, 0xE4E6EA, WHITE, WHITE, spots);
			tail(m, 8, -5.5f, 5, 2.6f, 2.6f, 2.4f, 18, 16, 0.4f, 0xE4E6EA, 0x4A4A54, 0x4A4A54);
			furHead(m, 0xE4E6EA, WHITE, 0xD08A9A, spots);
			eyes(m, 2.7f, 10, 9.6f, 2, 2, 0x9AD8F0, BLACK);
			ears(m, 3, 14, 5.5f, 2.4f, 2, 0xE4E6EA, 0x4A4A54, 8, 0);
			whiskers(m);
			m.end().end();
		});
		to.add("corgi", "Corgi", "Corgi", COMMON, m -> {
			furBody(m, 0xE8943A, WHITE, WHITE, (x, y, z) -> y < 5 || z > 3 ? WHITE : -1);
			fluffTail(m, 0xE8943A, WHITE);
			furHead(m, 0xE8943A, WHITE, BLACK, (x, y, z) -> Math.abs(x) < 1.2f && y > 9 || y < 9 && Math.abs(x) < 2.6f ? WHITE : -1);
			ears(m, 2.8f, 14, 5, 2.8f, 4.2f, 0xE8943A, 0xF7C6A0, 10, 0);
			m.c(0xF07090, Material.PIXEL).cube(-0.6f, 6.4f, 10.6f, 1.2f, 1.2f, 0.4f, 0.6f);
			m.end().end();
		});
		to.add("dalmatian", "Dalmata", "Dalmatian Pup", COMMON, m -> {
			Mesh.Paint spots = (x, y, z) -> Math.floorMod((int) Math.floor(x * 1.6f) * 7 + (int) Math.floor(z * 1.4f) * 3 + (int) Math.floor(y * 1.2f) * 5, 9) == 0 ? BLACK : -1;
			furBody(m, WHITE, WHITE, WHITE, spots);
			tail(m, 8, -5.5f, 4, 1.4f, 1, 2.2f, 30, 26, 0.9f, WHITE, WHITE, BLACK);
			furHead(m, WHITE, WHITE, BLACK, spots);
			ears(m, 3.6f, 13.6f, 5, 2.4f, 4.4f, BLACK, BLACK, 4, 60);
			m.end().end();
		});
		to.add("lion_cub", "Leoncino", "Lion Cub", COMMON, m -> {
			furBody(m, 0xE8B05A, 0xF6DDA8, 0xF6DDA8, null);
			tail(m, 8, -5.5f, 5, 1.2f, 1.2f, 2.4f, 10, 18, 0.5f, 0xE8B05A, 0xE8B05A, 0x8A4A1E);
			head(m, 0, 9, 3.5f);
			m.c(0x9A5222, Material.FUR).cube(-5.2f, 5.8f, 2, 10.4f, 9.4f, 3.6f).cube(-4.6f, 13.4f, 3, 9.2f, 1.6f, 5.4f).cube(-5.4f, 7, 3, 1.4f, 6.6f, 5.4f).cube(4, 7, 3, 1.4f, 6.6f, 5.4f);
			m.c(0xE8B05A).cube(-4, 7, 2.5f, 8, 7, 7).c(0xF6DDA8).cube(-2, 7.1f, 9.3f, 4, 3, 1.8f);
			nose(m, 9.2f, 11.1f, 0x5A2A1A);
			eyes(m, 2.7f, 10, 9.6f, 2, 2, 0xC88A2A, BLACK);
			ears(m, 3, 14.6f, 5.5f, 2, 1.6f, 0xE8B05A, 0x8A4A1E, 6, 0);
			m.end().end();
		});
		to.add("toucan", "Tucano", "Toucan", COMMON, m -> {
			bird(m, 0x1E1E26, 0xFFF2C0, 0x1E1E26, 0x26262E, 0x101016, 0xFF9A1E, 0x7AC8FF);
			m.c(0xFFC21E).cube(-1.2f, 10.2f, 3.4f, 2.4f, 2.6f, 4).c(0xE8431E).cube(-1, 10.4f, 7.2f, 2, 2, 1.2f);
			m.end().end();
		});
		to.add("chick", "Pulcino", "Little Chick", COMMON, m -> {
			bird(m, 0xFFE05A, 0xFFF0A0, 0xFFE05A, 0xFFD02E, 0xF6C21E, ORANGE, BLACK);
			m.c(0xFFE05A).cube(-0.5f, 14.6f, 0, 1, 1.6f, 1).cube(0.2f, 14.6f, -1, 1, 1.2f, 1);
			m.end().end();
		});
		to.add("honey_slime", "Slime di Miele", "Honey Slime", COMMON, m -> {
			m.bone((mat, t) -> {
				float k = Math.max(0, s(t, 0.9f, 0));
				float land = Math.max(0, -s(t, 0.9f, 0));
				mat.translate(0, 4 * k, 0).scale(1 + 0.16f * land - 0.06f * k, 1 - 0.24f * land + 0.1f * k, 1 + 0.16f * land - 0.06f * k);
			});
			m.paint((x, y, z) -> y > 8 && Math.floorMod((int) Math.floor(x * 2 + z), 5) == 0 ? 0xFFE89A : Math.abs(x) > 3.6f && Math.abs(z) > 3.6f ? 0xC8841E : -1).c(0xF2B232, Material.GLOSS).block(0, 0, 0, 10, 9, 10).paint(null);
			beads(m, 2.4f, 4, 5);
			m.c(0x8A5A10, Material.PIXEL).cube(-1, 2.6f, 4.9f, 2, 0.6f, 0.3f, 0.5f).c(0xFF9AB0, Material.PIXEL).cube(3, 2.8f, 4.9f, 1.2f, 0.8f, 0.2f, 0.6f).cube(-4.2f, 2.8f, 4.9f, 1.2f, 0.8f, 0.2f, 0.6f);
			// goccia che cola dal bordo
			m.grow(4, 3, 5, t -> a(1, 1 + 1.4f * event(t, 3, 1, 1.4f), 1));
			m.c(0xF2B232, Material.GLOSS).cube(3.4f, 1.2f, 4.6f, 1.2f, 2, 0.8f).end();
			m.end();
		});
		to.add("little_wizard", "Maghetto", "Little Wizard", COMMON, m -> {
			imp(m, 0xF0C9A4, 0x3A4AC8, 0x3A2A1A);
			m.c(WHITE, Material.FUR).cube(-2.6f, 7.4f, 3, 5.2f, 3, 1.2f).cube(-1.4f, 6.2f, 3.2f, 2.8f, 1.4f, 1);
			m.c(0x3A4AC8).block(0, 14.2f, 0, 9, 1, 8.4f).block(0, 15, 0, 6, 2.4f, 6).block(0, 17.2f, -0.4f, 4, 2.2f, 4);
			m.joint(0, 19.2f, -0.6f, t -> a(-20 + 8 * s(t, 0.6f, 0), 0, 6 * s(t, 0.5f, 0)));
			m.c(0x3A4AC8).block(0, 19.2f, -0.6f, 2.4f, 2.2f, 2.4f).end();
			m.glow(0xFFE04A).cube(-2, 15.6f, 3, 1, 1, 0.4f).cube(1.4f, 17.4f, 1.8f, 0.8f, 0.8f, 0.4f);
			m.end();
			m.joint(-4, 5, 1, t -> a(10 * s(t, 0.6f, 0) - 40 * event(t, 5, 2, 1.2f), 0, 0));
			m.c(0x7A4A2B, Material.WOOD).cube(-4.4f, 0, 0.6f, 0.8f, 10, 0.8f).glow(0x8CDCFF).cube(-4.8f, 10, 0.2f, 1.6f, 1.6f, 1.6f).end();
			m.end();
			sparks(m, 4, 7, 4, 14, 1, 0x8CDCFF, 0xFFE04A);
		});
		to.add("fairy", "Fatina", "Little Fairy", COMMON, m -> {
			imp(m, 0xF6D6C0, 0x6AD48A, 0x2E8A4A);
			m.c(0xF0A0D0).block(0, 13.4f, -0.3f, 8, 2, 7).cube(-4, 9.4f, -3.6f, 8, 4.6f, 1.4f);
			m.c(0xFFE0F0).cube(-1, 15.4f, 1, 2, 1, 2);
			m.end();
			wings(m, 1.4f, 7, -2, 18, 34, 2.2f, 0, 0.55f, "pwl", new int[] {0xB070E0, 0xC8F0FF, 0xFFFFFF},
					"......pppp", "....ppwwwp", "..ppwwwwlp", ".pwwwwlwwp", "pwwwlwwwp.", "pwwwwwpp..", ".ppwwwp...", "...ppp....");
			m.end();
			sparks(m, 6, 7, 2, 15, 0.9f, 0xFFB0E8, 0xC8F0FF, 0xFFFFFF);
		});

		to.add("sunny", "Solicello", "Sunny", EPIC, m -> {
			m.bone((mat, t) -> mat.translate(0, 1 * s(t, 0.4f, 0), 0));
			m.glow(0xFFC62E).block(0, 3, 0, 8, 8, 8).glow(0xFFD95A).block(0, 4, 0, 9, 6, 6).block(0, 2.5f, 0, 6, 9, 6).block(0, 4, 0, 6, 6, 9);
			m.bone((mat, t) -> mat.translate(0, 7, 0).rotateZ(t * 0.5f).translate(0, -7, 0));
			for (int i = 0; i < 8; i++) {
				int k = i;
				m.push().at(0, 7, 0).rot(0, 0, i * 45);
				m.grow(0, 0, 0, t -> a(1, 1, 1)).bone((mat, t) -> mat.translate(0, 0, 0));
				m.glow(i % 2 == 0 ? 0xFFE98A : 0xFF9A2E).cube(-0.6f, 6, -0.6f, 1.2f, k % 2 == 0 ? 3.4f : 2.2f, 1.2f).end().end();
				m.pop();
			}
			m.end();
			// occhiali da sole che si alzano
			m.bone((mat, t) -> mat.translate(0, 2 * event(t, 6, 2, 1.6f), 0));
			m.c(0x16161C, Material.GLOSS).cube(-4, 7.4f, 4.4f, 3.4f, 2, 0.8f).cube(0.6f, 7.4f, 4.4f, 3.4f, 2, 0.8f).cube(-4.6f, 8.8f, 4.4f, 9.2f, 0.8f, 0.8f).c(0xFFFFFF, Material.PIXEL).cube(-3.2f, 8.2f, 5, 0.7f, 0.7f, 0.3f, 0.7f).cube(1.4f, 8.2f, 5, 0.7f, 0.7f, 0.3f, 0.7f).end();
			beads(m, 2, 7.4f, 4.4f);
			m.c(0xA85A10, Material.PIXEL).cube(-1.5f, 5.2f, 4.4f, 3, 0.6f, 0.4f, 0.6f).cube(-2.1f, 5.7f, 4.4f, 0.6f, 0.6f, 0.4f, 0.6f).cube(1.5f, 5.7f, 4.4f, 0.6f, 0.6f, 0.4f, 0.6f);
			m.end();
		});
		to.add("crystal_golem", "Golem di Cristallo", "Crystal Golem", MYTHIC, m -> {
			Mesh.Paint cracks = (x, y, z) -> Math.floorMod((int) Math.floor(x * 2 + y * 3 + z), 8) == 0 ? 0x2E2A40 : -1;
			m.bone((mat, t) -> mat.translate(0, 1 * s(t, 0.35f, 0), 0));
			m.paint(cracks).c(0x4E4866).block(0, 4, 0, 9, 7, 6).block(0, 1.6f, 0, 5, 2.4f, 4).paint(null);
			m.grow(0, 7.4f, 3, t -> a(1 + 0.2f * s(t, 0.8f, 0), 1 + 0.2f * s(t, 0.8f, 0), 1));
			m.glow(0xFF6AE8).cube(-1.4f, 6, 2.8f, 2.8f, 2.8f, 0.8f).glow(0xFFD0F8).cube(-0.7f, 6.7f, 3.2f, 1.4f, 1.4f, 0.6f).end();
			m.mirrored(() -> {
				// le mani fluttuano staccate
				m.bone((mat, t) -> mat.translate(0, 1.2f * s(t, 0.5f, 0.3f), 2 * s(t, 0.35f, 0)));
				m.paint(cracks).c(0x4E4866).cube(5.6f, 2, -1.8f, 3.4f, 4.4f, 3.6f).paint(null).glow(0xC86AFF).cube(6.4f, 6.2f, -0.8f, 1.6f, 1.2f, 1.6f).end();
				m.glow(0xC86AFF).push().at(3.4f, 10.6f, -1).rot(-14, 0, -24).block(0, 0, 0, 1.6f, 3.6f, 1.6f).glow(0xF0C0FF).block(0, 3.4f, 0, 0.9f, 1.4f, 0.9f).pop();
			});
			head(m, 0, 11.5f, 0);
			m.paint(cracks).c(0x5C5678).block(0, 11.6f, 0.4f, 6, 4.6f, 5).paint(null);
			m.mirrored(() -> {
				m.grow(0, 14, 0, t -> a(1, 1 - 0.85f * event(t, 4, 1, 0.5f), 1));
				m.glow(0xFF8CF0).cube(0.8f, 13.4f, 2.8f, 1.5f, 1.1f, 0.4f, 0.8f).end();
			});
			m.end().end();
			sparks(m, 6, 9, 1, 15, 1.4f, 0xFF6AE8, 0xC86AFF);
		});
		to.add("ufo", "Mini UFO", "Mini UFO", EPIC, m -> {
			m.bone((mat, t) -> mat.translate(1.6f * s(t, 0.3f, 0), 1.2f * s(t, 0.5f, 0), 0).rotateZ(-0.16f * s(t, 0.3f, 0.25f)));
			m.c(0xB9C3D1).block(0, 6, 0, 15, 1.6f, 9).block(0, 6, 0, 9, 1.6f, 15).block(0, 6, 0, 13, 1.6f, 13).c(0x6B7686).block(0, 4.6f, 0, 9, 1.6f, 9).c(0x8793A5).block(0, 7.4f, 0, 9, 1.4f, 9);
			m.bone((mat, t) -> mat.rotateY(t * 1.4f));
			for (int i = 0; i < 8; i++) {
				m.push().rot(0, i * 45, 0).glow(i % 2 == 0 ? 0xFFE04A : 0x5AF0FF).cube(-0.7f, 6.2f, 6.2f, 1.4f, 1.2f, 1).pop();
			}
			m.end();
			// l'alieno fa capolino
			m.bone((mat, t) -> mat.translate(0, 1.4f * s(t, 0.25f, 0.2f) + 1.2f, 0).rotateY(0.6f * s(t, 0.2f, 0)));
			m.c(0x7AE05A).block(0, 8.4f, 0, 5, 4.6f, 4.4f);
			eyes(m, 1.4f, 10, 2.2f, 1.5f, 2, BLACK, BLACK);
			m.c(0x4AA834).block(0, 12.8f, 0, 0.6f, 1.8f, 0.6f).glow(0xFF7AD0).block(0, 14.4f, 0, 1.2f, 1.2f, 1.2f).end();
			m.grow(0, 4.6f, 0, t -> a(event(t, 6, 2.4f, 2.4f), event(t, 6, 2.4f, 2.4f), event(t, 6, 2.4f, 2.4f)));
			for (int i = 0; i < 4; i++) {
				m.glow(i % 2 == 0 ? 0xB0FFC8 : 0x7AF0A0).block(0, 3.4f - i * 1.6f, 0, 4 + i * 1.4f, 0.6f, 4 + i * 1.4f);
			}
			m.end().end();
		});
	}

	private static float i(int k) {
		return k == 0 ? -20 : -14;
	}

	private static void whiskers(Mesh m) {
		m.mirrored(() -> m.c(0xD8D8E0, Material.PIXEL).cube(2, 8.6f, 9.8f, 2.8f, 0.35f, 0.35f, 1).cube(2, 7.6f, 9.8f, 2.4f, 0.35f, 0.35f, 1));
	}

	private static void cat(Mesh m, int fur, int belly, int paw, int eye, Mesh.Paint paint) {
		furBody(m, fur, belly, paw, paint);
		tail(m, 8, -5.5f, 5, 1.8f, 1.6f, 2.4f, 20, 16, 0.4f, fur, fur, paw);
		furHead(m, fur, belly, 0xF08AA0, paint);
		eyes(m, 2.7f, 10, 9.7f, 2, 2.2f, eye, BLACK);
		ears(m, 2.8f, 14, 5.5f, 2.6f, 2.8f, fur, PINK, 6, 0);
		whiskers(m);
		m.end().end();
	}

	private static void fluffTail(Mesh m, int fur, int tip) {
		m.joint(0, 8, -5.5f, t -> a(24 + 6 * s(t, 0.4f, 0), 20 * s(t, 0.6f, 0), 0));
		m.c(fur).cube(-1.2f, 7, -8, 2.4f, 2.4f, 3);
		m.joint(0, 8.2f, -7.5f, t -> a(6 * s(t, 0.4f, -0.15f), 16 * s(t, 0.6f, -0.15f), 0));
		m.c(fur).cube(-2, 6.3f, -12, 4, 4, 4.6f).c(tip).cube(-1.4f, 6.9f, -14.4f, 2.8f, 2.8f, 2.6f).end().end();
	}

	/** Uccello con le ali che sbattono; lascia aperte le ossa di corpo e testa. */
	private static void bird(Mesh m, int body, int belly, int head, int wing, int tip, int beak, int eye) {
		m.bone((mat, t) -> mat.translate(0, 1.1f * s(t, 1.1f, 0.25f), 0).rotateX(0.1f + 0.05f * s(t, 0.5f, 0)));
		m.c(body).block(0, 2.5f, 0, 6, 7, 5.5f).c(belly).cube(-2, 3, 2.6f, 4, 5.6f, 0.5f);
		m.joint(0, 4, -2.4f, t -> a(24 + 8 * s(t, 1.1f, 0), 0, 0));
		m.c(wing).cube(-1.8f, 0.4f, -3.4f, 3.6f, 4, 1).c(tip).cube(-1.4f, -2.4f, -3.4f, 2.8f, 3, 1).end();
		int[] side = {0};
		m.mirrored(() -> {
			boolean inner = side[0]++ == 1;
			m.c(0x5A4A40).cube(0.6f, 1.2f, 0.4f, 1, 1.6f, 1).cube(0.4f, 0.8f, 0.4f, 1.4f, 0.7f, 2.2f);
			m.joint(3, 8.4f, 0, t -> a(0, 0, wing(30, 42, s(t, 1.1f, 0), inner)));
			m.c(body).cube(2.8f, 7.6f, -2, 2.6f, 1, 4.4f).c(wing).cube(5.2f, 7.6f, -2.4f, 2.6f, 1, 4.6f).c(tip).cube(7.6f, 7.6f, -2.6f, 2.4f, 1, 3.6f).end();
		});
		head(m, 0, 9.5f, 0);
		m.c(head).block(0, 9.4f, 0.4f, 6, 5.4f, 5.6f).c(beak).cube(-1, 10.4f, 3.1f, 2, 2, 1.6f).cube(-0.6f, 9.8f, 4, 1.2f, 1.6f, 1.2f);
		eyes(m, 2, 11.6f, 3.2f, 1.8f, 2, eye, BLACK);
	}

	/** Omino con la testa grande; lascia aperte le ossa di corpo e testa. */
	private static void imp(Mesh m, int skin, int dress, int eye) {
		m.bone((mat, t) -> mat.translate(0, 1.2f * s(t, 0.55f, 0), 0));
		m.c(dress).block(0, 3, 0, 5, 5, 3.6f).block(0, 2, 0, 6, 2, 4.4f);
		m.mirrored(() -> {
			m.joint(1.3f, 2.6f, 0, t -> a(14 * s(t, 0.7f, 0) + 40 * run(), 0, 0));
			m.c(skin).block(1.3f, 0, 0, 1.8f, 2.6f, 1.8f).end();
			m.joint(2.5f, 7.6f, 0, t -> a(-16 + 10 * s(t, 0.55f, 0), 0, 16));
			m.c(dress).cube(2.4f, 5.4f, -1, 1.8f, 2.4f, 2).c(skin).cube(2.5f, 3.6f, -0.9f, 1.6f, 2, 1.8f).end();
		});
		head(m, 0, 8, 0);
		m.c(skin).block(0, 8, 0, 7.4f, 6.6f, 6.4f);
		eyes(m, 2, 10.4f, 3.2f, 1.8f, 2, 0xFFFFFF, eye);
		m.c(0x5A2A2A, Material.PIXEL).cube(-1, 9.2f, 3.1f, 2, 0.5f, 0.3f, 0.5f);
	}
}
