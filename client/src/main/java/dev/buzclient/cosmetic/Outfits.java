package dev.buzclient.cosmetic;

import static dev.buzclient.cosmetic.Rarity.COMMON;
import static dev.buzclient.cosmetic.Rarity.EPIC;
import static dev.buzclient.cosmetic.Rarity.LEGENDARY;
import static dev.buzclient.cosmetic.Rarity.MYTHIC;
import static dev.buzclient.cosmetic.Rarity.RARE;

import dev.buzclient.cosmetic.Cosmetic.Slot;
import java.util.function.Consumer;

/** Cappelli, maschere, ali, zaini e mantelli, fatti di cubi e sprite a pixel. Coordinate come in {@link Cosmetic.Slot}. */
final class Outfits {
	interface Adder {
		void add(Slot slot, String id, String it, String en, Rarity r, Consumer<Mesh> model);
	}

	private static final int RED = 0xD8323A;
	private static final int DARK_RED = 0x9E2029;
	private static final int WHITE = 0xF4F7FC;
	private static final int BLACK = 0x26262F;
	private static final int GOLD = 0xFFC63C;
	private static final int GREEN = 0x2E9E5B;
	private static final int BROWN = 0x7A4A2B;
	private static final int BLUE = 0x3C82F0;
	private static final int PINK = 0xFF8FC7;
	private static final int GREY = 0x9AA5B5;
	private static final int ORANGE = 0xF58B26;
	private static final int GLOW = 0xFE000000;

	private static final String[] STAR = {"...w...", "...w...", "wwwwwww", ".wwwww.", "..www..", ".ww.ww.", ".w...w."};
	private static final String[] SKULL = {".wwwww.", "wwwwwww", "wbbwbbw", "wbbwbbw", "wwwbwww", ".wwwww.", ".w.w.w."};

	private Outfits() {
	}

	private static float s(float t, float hz, float phase) {
		return (float) Math.sin((t * hz + phase) * Math.PI * 2);
	}

	private static float[] a(float x, float y, float z) {
		return new float[] {x, y, z};
	}

	private static float noise(int i, int j) {
		int h = i * 374761393 + j * 668265263;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFF) / 65536f;
	}

	// ------------------------------------------------------------------ pezzi dei cappelli

	private static void santaHat(Mesh m, int cloth, int dark, int trim, int ball, Material ballMat) {
		m.c(cloth).block(0, 8, 0, 9, 3, 9).block(0.5f, 11, 0, 7, 1.5f, 7);
		m.joint(1, 11.5f, 0, t -> a(0, 0, 4 * s(t, 0.5f, 0)));
		m.c(cloth).cube(-1.5f, 12.5f, -2.5f, 6, 2, 5).cube(3.5f, 11.5f, -2, 3, 2.5f, 4).c(dark).cube(5, 9.5f, -1.5f, 2.5f, 3, 3);
		m.joint(6.2f, 9.6f, 0, t -> a(0, 0, 10 * s(t, 0.5f, -0.15f)));
		m.c(ball, ballMat).cube(4.8f, 6.8f, -1.5f, 3, 3, 3).end().end();
		m.c(trim, Material.FUR).block(0, 6.5f, 0, 10, 2, 10);
	}

	private static void ring(Mesh m, float y, float size, float w, float h) {
		float o = size / 2;
		m.cube(-o, y, o - w, size, h, w).cube(-o, y, -o, size, h, w).cube(-o, y, w - o, w, h, size - 2 * w).cube(o - w, y, w - o, w, h, size - 2 * w);
	}

	private static void brim(Mesh m, float y, float size) {
		m.block(0, y, 0, size, 1, size - 4).block(0, y, 0, size - 4, 1, size).block(0, y, 0, size - 2, 1, size - 2);
	}

	private static void pointHat(Mesh m, int color, int band) {
		m.c(color);
		brim(m, 7.5f, 16);
		m.block(0, 8.5f, 0, 9, 3, 9).block(0, 11.5f, -0.5f, 7, 2, 7);
		m.joint(0, 13, -0.5f, t -> a(0, 0, 3 * s(t, 0.4f, 0)));
		m.block(0.5f, 13.5f, -1, 5, 2, 5);
		m.joint(0.5f, 15, -1, t -> a(0, 0, 5 * s(t, 0.4f, -0.1f)));
		m.block(1.5f, 15.5f, -1.5f, 3, 2, 3).cube(2, 17.5f, -3, 3, 1.5f, 2).cube(4, 16.8f, -3, 2, 1, 1.5f).end().end();
		m.c(band, Material.LEATHER).block(0, 8.5f, 0, 9.5f, 1.5f, 9.5f).c(GOLD).cube(-1.5f, 8.2f, 4.6f, 3, 2, 0.6f, 0.5f).c(band).cube(-0.5f, 8.7f, 4.8f, 1, 1, 0.6f, 0.5f);
	}

	private static void crown(Mesh m, int metal, int gem, int gem2, boolean glow) {
		Runnable c = () -> {
			if (glow) {
				m.glow(metal);
			} else {
				m.c(metal);
			}
		};
		c.run();
		ring(m, 7.5f, 10, 1, 2);
		for (int side = 0; side < 4; side++) {
			m.push().rot(0, side * 90, 0);
			c.run();
			m.cube(-5, 9.5f, 4, 2, 1, 1).cube(3, 9.5f, 4, 2, 1, 1).cube(-5, 10.5f, 4, 1, 2, 1).cube(-1.5f, 9.5f, 4, 3, 1, 1).cube(-0.5f, 10.5f, 4, 1, 2.5f, 1);
			if (glow) {
				m.glow(gem);
			} else {
				m.c(gem, Material.GLOSS);
			}
			m.cube(-0.75f, 7.8f, 4.6f, 1.5f, 1.5f, 0.8f, 0.5f).cube(-0.6f, 12.6f, 3.9f, 1.2f, 1.2f, 1.2f, 0.6f);
			m.c(gem2, Material.GLOSS).cube(-3.6f, 8, 4.7f, 1, 1, 0.6f, 0.5f).cube(2.6f, 8, 4.7f, 1, 1, 0.6f, 0.5f).pop();
		}
	}

	/** Cerchietto tra le orecchie. */
	private static void headband(Mesh m, int color) {
		m.c(color).block(0, 8, 0, 9, 0.8f, 1.5f).mirrored(() -> m.cube(4, 3.5f, -0.75f, 0.8f, 4.8f, 1.5f));
	}

	private static void bucketHat(Mesh m, int color, int dark, Mesh.Paint p) {
		m.paint(p).c(color).block(0, 7, 0, 9, 4, 9).block(0, 11, 0, 8, 0.6f, 8).c(color).to(dark).block(0, 6, 0, 11, 1.2f, 11).block(0, 5.2f, 0, 13, 1, 13).paint(null);
		m.c(dark).mirrored(() -> m.cube(2.5f, 8.8f, 4.3f, 0.8f, 0.8f, 0.4f, 0.8f));
		// cordino sotto il mento
		m.c(dark).mirrored(() -> m.cube(4.3f, -0.5f, 1, 0.4f, 6, 0.4f, 0.5f).cube(0.4f, -0.9f, 1, 4.2f, 0.4f, 0.4f, 0.5f)).cube(-0.5f, -1.8f, 0.8f, 1, 1.4f, 0.8f, 0.5f);
	}

	/** Fascia annodata dietro, con i lembi al vento; {@code p} disegna la stoffa. */
	private static void bandana(Mesh m, int color, Mesh.Paint p) {
		m.paint(p).c(color).cube(-4.6f, 5.2f, -4.6f, 9.2f, 2.4f, 9.2f, 0.4f).paint(null).c(color).cube(-1, 5.2f, -5.6f, 2, 2, 1.2f, 0.5f);
		m.mirrored(() -> {
			m.joint(0.6f, 6, -5.4f, t -> a(18 + 14 * s(t, 0.9f, 0), 14, 16 + 8 * s(t, 0.7f, 0)));
			m.paint(p).c(color).cube(0, 1.6f, -5.8f, 1.8f, 4.6f, 0.5f, 0.4f).paint(null).end();
		});
	}

	private static void gift(Mesh m, float x, float y, float z, float w, float h, int paper, int ribbon) {
		Mesh.Paint dots = (px, py, pz) -> Math.floorMod((int) Math.floor(px) + 2 * (int) Math.floor(py) + (int) Math.floor(pz), 5) == 0 ? Mesh.mixOf(paper, 0xFFFFFF, 0.3f) : -1;
		m.paint(dots).c(paper).block(x, y, z, w, h, w).paint(null).c(Mesh.mixOf(paper, 0xFFFFFF, 0.12f)).block(x, y + h - 2, z, w + 1, 2, w + 1);
		m.c(ribbon).block(x, y - 0.05f, z, 2, h + 0.15f, w + 1.2f).block(x, y - 0.05f, z, w + 1.2f, h + 0.15f, 2);
		m.push().at(x, 0, z).mirrored(() -> m.push().at(0.5f, y + h, 0).rot(0, 0, 24).cube(0, 0, -1, 3.5f, 1, 2).cube(0, 2, -1, 3.5f, 1, 2).cube(3, 0.5f, -1, 1, 2, 2).pop()).block(0, y + h, 0, 1.6f, 1.6f, 1.8f).pop();
	}

	private static void hats(Adder to) {
		Slot h = Slot.HAT;
		to.add(h, "santa_hat", "Cappello di Babbo Natale", "Santa Hat", COMMON, m -> santaHat(m, RED, DARK_RED, WHITE, WHITE, Material.FUR));
		to.add(h, "elf_hat", "Cappello da Elfo", "Elf Hat", COMMON, m -> {
			santaHat(m, GREEN, 0x1E7541, RED, GOLD, Material.METAL);
			m.mirrored(() -> m.c(0xF0C9A4).push().at(4.2f, 3, 0).rot(0, 24, 28).cube(0, 0, -0.5f, 2, 2.4f, 1).cube(2, 0.6f, -0.5f, 1.4f, 1.6f, 1).cube(3.2f, 1.2f, -0.5f, 1, 0.8f, 1).pop());
		});
		to.add(h, "beanie", "Berretto di Lana", "Wool Beanie", COMMON, m -> {
			Mesh.Paint rib = (x, y, z) -> Math.floorMod((int) Math.floor(x) + (int) Math.floor(z), 2) == 0 ? 0x2F6DC8 : -1;
			m.paint(rib).c(BLUE).block(0, 8, 0, 9, 3, 9).block(0, 11, 0, 7, 1.5f, 7).paint(null).c(0x2A5FB0).block(0, 6, 0, 10, 2.5f, 10);
			m.c(0xE8D8B8).cube(-1.5f, 6.5f, 4.9f, 3, 1.5f, 0.4f, 0.5f);
			m.joint(0, 12.5f, 0, t -> a(5 * s(t, 0.7f, 0), 0, 5 * s(t, 0.6f, 0)));
			m.c(WHITE, Material.FUR).block(0, 12.2f, 0, 3.5f, 3, 3.5f).end();
		});
		to.add(h, "cap", "Cappellino", "Baseball Cap", COMMON, m -> {
			m.c(RED).block(0, 6.5f, 0, 9, 3.5f, 9).block(0, 10, 0, 8, 1, 8).c(DARK_RED).cube(-4, 6.5f, 4.3f, 8, 0.8f, 4.5f).cube(-3, 6.5f, 8.8f, 6, 0.8f, 1).block(0, 10.8f, 0, 1, 0.7f, 1);
			m.art(0, 8.8f, 4.6f, 0.4f, 0.3f, "w", new int[] {WHITE}, STAR);
		});
		to.add(h, "snapback", "Snapback al Contrario", "Backwards Snapback", COMMON, m -> {
			m.c(BLACK).block(0, 6.5f, 0, 9, 3.5f, 9).block(0, 10, 0, 8, 1, 8).c(0x35353F).cube(-4, 6.5f, -9, 8, 0.8f, 4.8f).c(GOLD).block(0, 10.8f, 0, 1, 0.7f, 1);
			m.c(0x35353F).cube(-3, 7.2f, 4.3f, 6, 0.6f, 0.5f, 0.5f).cube(-3, 8.8f, 4.3f, 6, 0.6f, 0.5f, 0.5f);
		});
		to.add(h, "bucket_hat", "Cappello da Pescatore", "Bucket Hat", COMMON, m -> bucketHat(m, 0x2E3036, 0x16171B, null));
		to.add(h, "bucket_hat_daisy", "Pescatore a Margherite", "Daisy Bucket Hat", COMMON, m -> bucketHat(m, 0xFFD3E6, 0xE88AB4, (x, y, z) -> {
			int u = Math.floorMod((int) Math.floor(x + z), 4);
			int v = Math.floorMod((int) Math.floor(y), 4);
			return u == 1 && v == 1 ? GOLD : (u == 1 && (v == 0 || v == 2) || v == 1 && (u == 0 || u == 2)) ? 0xFFFFFF : -1;
		}));
		to.add(h, "straw_hat", "Cappello di Paglia", "Straw Hat", COMMON, m -> {
			m.c(0xE8C860, Material.STRAW);
			brim(m, 7, 18);
			m.block(0, 8, 0, 13, 1, 13).block(0, 9, 0, 9, 1.4f, 9).block(0, 10.4f, 0, 5, 1.2f, 5).block(0, 11.6f, 0, 2, 1, 2);
			m.c(0x8A4A2A).mirrored(() -> m.cube(4.3f, -0.5f, 0, 0.4f, 7.6f, 0.4f, 0.5f).cube(0, -0.9f, 0, 4.7f, 0.4f, 0.4f, 0.5f));
		});
		to.add(h, "bandana_stars", "Bandana Stellata", "Starry Bandana", COMMON, m -> bandana(m, 0x18181F, (x, y, z) -> {
			float n = noise((int) Math.floor(x * 2.5f) * 3 + (int) Math.floor(z * 2.5f), (int) Math.floor(y * 2.5f));
			return n > 0.93f ? 0xFFFFFF : n > 0.88f ? 0x8A8A98 : -1;
		}));
		to.add(h, "bandana_flames", "Bandana in Fiamme", "Flame Bandana", COMMON, m -> bandana(m, 0x201418, (x, y, z) -> {
			float f = 5.6f + 0.9f * (float) Math.abs(Math.sin((x + z) * 1.3)) + 0.5f * (float) Math.sin((x - z) * 2.7);
			return y < f - 0.5f ? 0xFFC23C : y < f ? 0xF2601E : -1;
		}));
		to.add(h, "bandana_paisley", "Bandana Rossa", "Red Bandana", COMMON, m -> bandana(m, 0xC22A34, (x, y, z) -> y < 5.6f || y > 7.2f ? 0xF2E8E8 : Math.floorMod((int) Math.floor((x + z) * 2.5f), 5) < 2 && Math.floorMod((int) Math.floor(y * 2.5f), 3) == 0 ? 0xF2E8E8 : -1));
		to.add(h, "party_hat", "Cappellino da Festa", "Party Hat", COMMON, m -> {
			Mesh.Paint p = (x, y, z) -> Math.floorMod((int) Math.floor(x + y + z), 4) < 2 ? 0xFFD84A : -1;
			m.paint(p).c(0xFF5D8F).block(0, 8, 0, 7, 2, 7).block(0, 10, 0, 5, 2, 5).block(0, 12, 0, 3, 2, 3).block(0, 14, 0, 1.6f, 1, 1.6f).paint(null).c(WHITE, Material.FUR).block(0, 7.8f, 0, 7.6f, 0.9f, 7.6f).block(0, 14.8f, 0, 2.4f, 2.2f, 2.4f);
		});
		to.add(h, "cowboy_hat", "Cappello da Cowboy", "Cowboy Hat", COMMON, m -> {
			m.c(0x9A6336).block(0, 7.3f, 0, 12, 1, 15).block(0, 8.3f, 0, 9, 3, 9).block(0, 11.3f, 0, 7.5f, 1.2f, 8);
			m.c(0x9A6336).mirrored(() -> m.cube(6, 7.8f, -6, 1.5f, 1, 12).cube(7, 8.6f, -5, 1, 1.4f, 10).cube(1, 12.5f, -3.5f, 2.4f, 0.8f, 7));
			m.c(0x4A2C1A).block(0, 8.3f, 0, 9.5f, 1.2f, 9.5f).art(0, 9, 4.9f, 0.35f, 0.4f, "w", new int[] {GOLD}, STAR);
		});
		to.add(h, "top_hat", "Cilindro", "Top Hat", RARE, m -> {
			m.c(BLACK);
			brim(m, 7.5f, 14);
			m.block(0, 8.5f, 0, 9, 7, 9).block(0, 15, 0, 9.6f, 1, 9.6f).c(RED).block(0, 8.5f, 0, 9.5f, 1.8f, 9.5f);
		});
		to.add(h, "chef_hat", "Cappello da Chef", "Chef Hat", COMMON, m -> {
			m.c(0xE4E9F2).block(0, 7, 0, 9, 4, 9).c(WHITE);
			m.bone((mat, t) -> mat.translate(0, 11, 0).scale(1 + 0.02f * s(t, 0.8f, 0), 1 + 0.04f * s(t, 0.8f, 0.5f), 1 + 0.02f * s(t, 0.8f, 0)).translate(0, -11, 0));
			m.block(0, 11, 0, 12, 4, 10).block(0, 11, 0, 10, 4, 12).block(-1.5f, 14.6f, 0.5f, 5, 1.5f, 6).block(2.5f, 14.6f, -1, 4, 1.2f, 5).end();
		});
		to.add(h, "sombrero", "Sombrero", "Sombrero", RARE, m -> {
			Mesh.Paint zig = (x, y, z) -> y > 11.6f ? -1 : y > 10.8f ? GREEN : y > 10 ? (Math.floorMod((int) Math.floor(x + z), 2) == 0 ? WHITE : RED) : y > 9.2f ? RED : -1;
			m.c(0xE8B04B, Material.STRAW);
			brim(m, 7.3f, 20);
			m.c(RED);
			ring(m, 8.3f, 18, 1, 1);
			m.paint(zig).c(0xE8B04B, Material.STRAW).block(0, 8.3f, 0, 9, 4, 9).paint(null).block(0, 12.3f, 0, 6, 2.4f, 6).block(0, 14.7f, 0, 3.5f, 1, 3.5f);
		});
		to.add(h, "graduation_cap", "Tocco da Laurea", "Graduation Cap", RARE, m -> {
			m.c(BLACK).block(0, 6.8f, 0, 9, 2.8f, 9).push().rot(0, 45, 0).block(0, 9.5f, 0, 11, 1, 11).pop().c(GOLD).block(0, 10.4f, 0, 1.2f, 0.6f, 1.2f).cube(0, 10.4f, -0.3f, 6.5f, 0.4f, 0.5f, 0.5f);
			m.joint(6.3f, 10.4f, 0, t -> a(8 * s(t, 0.6f, 0), 0, 10 * s(t, 0.5f, 0)));
			m.c(GOLD).cube(6, 7, -0.3f, 0.5f, 3.6f, 0.5f, 0.5f).cube(5.5f, 4.6f, -0.8f, 1.5f, 2.6f, 1.5f, 0.5f).end();
		});
		to.add(h, "pirate_hat", "Cappello da Pirata", "Pirate Hat", RARE, m -> {
			m.c(0x2B2B36).block(0, 7.5f, 0, 9, 4, 9);
			for (int side = -1; side <= 1; side += 2) {
				m.c(0x2B2B36).push().at(0, 7, side * 4.8f).rot(side * 10, 0, 0).cube(-8, 0, -0.5f, 16, 2, 1).cube(-6, 2, -0.5f, 12, 2, 1).cube(-4, 4, -0.5f, 8, 1.5f, 1);
				m.c(GOLD).cube(-8.4f, 2, -0.6f, 2.4f, 0.6f, 1.2f, 0.6f).cube(6, 2, -0.6f, 2.4f, 0.6f, 1.2f, 0.6f).cube(-6.4f, 4, -0.6f, 2.4f, 0.6f, 1.2f, 0.6f).cube(4, 4, -0.6f, 2.4f, 0.6f, 1.2f, 0.6f).cube(-4, 5.5f, -0.6f, 8, 0.6f, 1.2f, 0.6f).pop();
			}
			m.art(0, 9.8f, 6, 0.5f, 0.5f, "wb", new int[] {WHITE, BLACK}, SKULL);
			m.joint(5, 10, 1, t -> a(6 * s(t, 0.6f, 0), 0, 0));
			m.c(RED, Material.FEATHER).push().at(5, 9, 1).rot(-30, 0, -14).block(0, 0, 0, 0.8f, 3, 1.6f).block(0, 3, 0, 0.8f, 4, 2.6f).block(0, 7, -0.4f, 0.8f, 1.6f, 1.6f).pop().end();
		});
		to.add(h, "wizard_hat", "Cappello da Mago", "Wizard Hat", EPIC, m -> {
			pointHat(m, 0x3A43B8, 0x6B4129);
			m.art(1.6f, 12.4f, 3.4f, 0.4f, 0.5f, "w", new int[] {GLOW | 0xFFE27A}, STAR).push().rot(0, 90, 0).art(-1, 11, 4.8f, 0.35f, 0.5f, "w", new int[] {GLOW | 0xFFE27A}, STAR).pop().push().rot(0, -90, 0).art(1.4f, 11.2f, 4.8f, 0.4f, 0.5f, "w", new int[] {GLOW | 0xFFE27A}, STAR).pop();
		});
		to.add(h, "witch_hat", "Cappello da Strega", "Witch Hat", RARE, m -> pointHat(m, 0x4A2A82, ORANGE));
		to.add(h, "viking_helmet", "Elmo Vichingo", "Viking Helmet", EPIC, m -> {
			m.c(GREY).block(0, 7, 0, 9.4f, 3, 9.4f).block(0, 10, 0, 7.5f, 1.8f, 7.5f).c(0xB08A3A, Material.METAL).block(0, 6.4f, 0, 10, 1.6f, 10).block(0, 8, 0, 1.6f, 4.2f, 9.8f).cube(-0.8f, 3.6f, 4.6f, 1.6f, 3.4f, 0.8f);
			for (int i = 0; i < 4; i++) {
				m.push().rot(0, i * 90, 0).c(GOLD).cube(-3.5f, 6.8f, 4.8f, 0.8f, 0.8f, 0.5f, 0.8f).cube(2.7f, 6.8f, 4.8f, 0.8f, 0.8f, 0.5f, 0.8f).pop();
			}
			m.mirrored(() -> m.c(0xB08A3A, Material.METAL).cube(4.6f, 7.6f, -1.6f, 1.4f, 3, 3.2f).c(0xF0E4C8).cube(5.8f, 8, -1.2f, 2.4f, 2.4f, 2.4f).cube(7.4f, 9.4f, -1, 2, 3, 2).c(0xC8B48E).cube(7.8f, 12.2f, -0.7f, 1.4f, 2.2f, 1.4f).c(0x8A7050).cube(7.4f, 14, -0.4f, 1, 1.4f, 0.9f));
		});
		to.add(h, "gold_crown", "Corona d'Oro", "Golden Crown", LEGENDARY, m -> {
			crown(m, GOLD, 0xE8324F, BLUE, false);
			m.c(0x9A1E38, Material.VELVET).block(0, 8, 0, 8, 2, 8);
		});
		to.add(h, "ice_crown", "Corona di Ghiaccio", "Ice Crown", LEGENDARY, m -> {
			crown(m, 0x8ADFFF, 0xFFFFFF, 0xD8F6FF, true);
			m.bone((mat, t) -> mat.rotateY(t * 0.6f));
			for (int i = 0; i < 6; i++) {
				int k = i;
				m.bone((mat, t) -> mat.translate(0, 0.6f * s(t, 0.5f, k / 6f), 0));
				m.push().rot(0, i * 60, 0).glow(0xE8FBFF).cube(-0.5f, 11, 7, 1, 2.4f, 1, 0.5f).cube(-0.9f, 11.7f, 6.6f, 1.8f, 1, 1.8f, 0.5f).pop().end();
			}
			m.end();
		});
		to.add(h, "halo", "Aureola", "Halo", EPIC, m -> {
			m.bone((mat, t) -> mat.translate(0, 0.5f * s(t, 0.4f, 0), 0));
			// anello tondo sopra la testa
			m.glow(0xFFEB94).torus(0, 12, 0, 3.5f, 0.5f);
			m.end();
		});
		to.add(h, "dark_halo", "Aureola Oscura", "Dark Halo", COMMON, m -> {
			m.bone((mat, t) -> mat.translate(0, 0.5f * s(t, 0.4f, 0), 0).rotateY(t * 0.7f));
			m.glow(0x1A1226).torus(0, 12, 0, 3.5f, 0.5f);
			// puntini chiari sparsi sull'anello
			for (int i = 0; i < 9; i++) {
				double k = i * Math.PI * 2 / 9 + noise(i, 3) * 0.4;
				m.glow(0xE8D8FF).sphere((float) Math.cos(k) * 3.5f, 12 + (noise(i, 5) - 0.5f) * 0.6f, (float) Math.sin(k) * 3.5f, 0.28f);
			}
			m.end();
		});
		to.add(h, "devil_horns", "Corna da Diavoletto", "Devil Horns", RARE, m -> m.mirrored(() -> m.c(0xA81E2A).cube(2, 7.6f, 0.5f, 2.6f, 2, 2.6f).cube(3.2f, 9.2f, 0.8f, 2, 2.2f, 2).c(0x6A1420).cube(3.6f, 11, 1, 1.4f, 2, 1.4f).c(0x2A0E12).cube(3, 12.6f, 1.2f, 1, 1.4f, 1)));
		to.add(h, "curved_horns", "Corna di Ariete", "Ram Horns", COMMON, m -> m.mirrored(() -> m.c(0x35303C).cube(3.4f, 6.8f, -1.2f, 2.4f, 2.6f, 2.6f).cube(5, 8, -2, 2.2f, 2.4f, 2.4f).c(0x4A4452).cube(6.4f, 7, -3.4f, 2, 2.4f, 2.2f).cube(6.8f, 4.6f, -3.6f, 1.8f, 2.8f, 2).c(0x6A6272).cube(6.9f, 3.4f, -2.4f, 1.5f, 1.6f, 2).c(0x9A92A4).cube(7, 3.8f, -0.8f, 1.1f, 1.1f, 1.6f)));
		to.add(h, "flame_crown", "Corona di Fiamme", "Flame Crown", MYTHIC, m -> {
			// cerchio di brace tondo che segue la testa
			m.c(0x3A1A22).hoop(8.2f, 4, 4.7f, 0.55f, 0.5f, 0);
			m.glow(0xFF6A1E).hoop(8.75f, 4, 4.7f, 0.3f, 0.12f, 0);
			// lingue di fuoco morbide: larghe e gialle alla base, sottili e rosse in punta, ognuna tremola per conto suo
			for (int i = 0; i < 20; i++) {
				int k = i;
				float x = -3.6f + i % 5 * 1.8f;
				float tall = new float[] {3.2f, 4.6f, 6, 4.4f, 3.4f}[i % 5] * (0.9f + noise(i, 7) * 0.25f);
				float r = 0.95f + noise(i, 2) * 0.3f;
				float lean = (noise(i, 11) - 0.5f) * 1.2f;
				m.push().rot(0, i / 5 * 90, 0);
				m.grow(x, 8.6f, 4.7f, t -> a(1 + 0.08f * s(t, 3.1f, k * 0.53f), 0.82f + 0.3f * s(t, 2.3f, k * 0.37f), 1));
				m.joint(x, 8.6f, 4.7f, t -> a(6 * s(t, 1.7f, k * 0.29f), 0, 9 * s(t, 1.3f, k * 0.41f)));
				m.glow(0xFFD94A).to(0xE8381A).tube(x, 8.4f, 4.7f, r, x + lean * 0.3f, 8.6f + tall * 0.3f, 4.8f, r * 0.85f,
						x + lean, 8.6f + tall * 0.65f, 4.9f, r * 0.45f, x + lean * 0.6f, 8.6f + tall, 4.9f, 0.04f);
				m.end().end().pop();
			}
		});
		to.add(h, "bunny_ears", "Orecchie da Coniglio", "Bunny Ears", COMMON, m -> {
			headband(m, WHITE);
			m.mirrored(() -> {
				m.joint(2.2f, 8.5f, 0, t -> a(0, 0, 4 * s(t, 0.4f, 0)));
				m.push().at(2.2f, 8.5f, 0).rot(0, 0, -8).c(WHITE).block(0, 0, 0, 2.6f, 5, 1).c(PINK).block(0, 0.8f, 0.4f, 1.4f, 4.4f, 0.6f).pop();
				m.joint(2.8f, 13, 0, t -> a(10 + 9 * s(t, 0.4f, -0.1f), 0, 0));
				m.push().at(2.9f, 13.2f, 0).rot(0, 0, -8).c(WHITE).block(0, 0, 0, 2.6f, 3, 1).block(0, 3, 0, 1.6f, 1, 1).c(PINK).block(0, -0.4f, 0.4f, 1.4f, 2.6f, 0.6f).pop().end().end();
			});
		});
		to.add(h, "cat_ears", "Orecchie da Gatto", "Cat Ears", COMMON, m -> {
			headband(m, 0x2E2E3A);
			m.mirrored(() -> {
				m.joint(3, 8.4f, 0, t -> a(0, 0, t % 4 > 3.7f ? -12 : 0));
				m.push().at(2.8f, 8.4f, 0).rot(0, 0, -8).c(0x2E2E3A).block(0, 0, 0, 4, 1.4f, 1.4f).block(0, 1.4f, 0, 3, 1.4f, 1.4f).block(0, 2.8f, 0, 1.6f, 1.2f, 1.4f).c(PINK).block(0, 0.4f, 0.6f, 2.2f, 1.2f, 0.6f).block(0, 1.6f, 0.6f, 1.2f, 1, 0.6f).pop().end();
			});
		});
		to.add(h, "reindeer_antlers", "Corna da Renna", "Reindeer Antlers", RARE, m -> {
			m.c(RED);
			ring(m, 7.4f, 9.6f, 0.8f, 1.2f);
			m.mirrored(() -> m.push().at(2.6f, 8.2f, 0).rot(0, 0, -16).c(0x8A5A34, Material.WOOD).block(0, 0, 0, 1.4f, 4, 1.4f).block(0.6f, 4, 0, 1.4f, 4, 1.4f).cube(1.2f, 3, -0.6f, 2.4f, 1.2f, 1.2f).cube(2.8f, 3.6f, -0.6f, 1.2f, 2.4f, 1.2f).cube(-1.8f, 5.4f, -0.6f, 2, 1.2f, 1.2f).cube(-2, 6, -0.6f, 1.2f, 2, 1.2f).c(0xC8A070).block(0.6f, 8, 0, 1, 1, 1).block(3.4f, 6, 0, 0.9f, 0.9f, 0.9f).pop()
					.c(0x8A5A34).cube(4.4f, 6.2f, -1, 3, 1.6f, 1).c(PINK).cube(4.8f, 6.5f, -0.3f, 2, 0.9f, 0.5f));
			m.c(GOLD).cube(-1, 6, 4.6f, 2, 2, 2).c(BLACK).cube(-0.3f, 5.9f, 6.3f, 0.6f, 1, 0.5f, 0.5f);
		});
		to.add(h, "unicorn_horn", "Corno da Unicorno", "Unicorn Horn", EPIC, m -> {
			int[] c = {0xFF9ECF, 0xFFE08A, 0x9AE6C0, 0x8CC8FF, 0xC8A2FF};
			m.push().at(0, 7.6f, 3.2f).rot(16, 0, 0);
			for (int i = 0; i < 5; i++) {
				m.glow(c[i]).push().rot(0, i * 12, 0).block(0, i * 1.6f, 0, 2.6f - i * 0.45f, 1.7f, 2.6f - i * 0.45f).pop();
			}
			m.pop().mirrored(() -> m.c(WHITE).push().at(3, 8, 0).rot(0, 0, -10).block(0, 0, 0, 2.2f, 2, 1.2f).block(0, 2, 0, 1.2f, 1.2f, 1.2f).c(PINK).block(0, 0.3f, 0.5f, 1.1f, 1.6f, 0.5f).pop());
			for (int i = 0; i < 5; i++) {
				int k = i;
				m.joint(0, 9 - i * 1.4f, -4, t -> a(0, 0, 5 * s(t, 0.5f, -k * 0.12f)));
				m.c(c[i]).cube(-1.5f, i == 0 ? 8 : 8 - i * 2, i == 0 ? -4.4f : -5.6f, 3, i == 0 ? 1.6f : 2.2f, i == 0 ? 6 : 1.8f);
			}
			m.end().end().end().end().end();
		});
		to.add(h, "headphones", "Cuffie", "Headphones", RARE, m -> {
			m.c(BLACK).block(0, 8.2f, 0, 10.4f, 1, 2).c(0x4A4A5A).block(0, 7.8f, 0, 6, 0.6f, 1.6f);
			m.mirrored(() -> {
				m.c(BLACK).cube(4.4f, 5.6f, -1, 0.9f, 3, 2).c(0x3A3A46).cube(4, 1.8f, -2, 0.9f, 4.4f, 4).c(BLACK).cube(4.8f, 1.4f, -2.4f, 1.4f, 5.2f, 4.8f);
				m.bone((mat, t) -> mat.translate(6, 4, 0).scale(1, 1 + 0.12f * s(t, 2, 0), 1 + 0.12f * s(t, 2, 0)).translate(-6, -4, 0));
				m.glow(0xFF4FA0).cube(6, 2.8f, -1.2f, 0.4f, 2.4f, 2.4f, 0.6f).end();
			});
		});
		to.add(h, "propeller_cap", "Berretto con Elica", "Propeller Cap", RARE, m -> {
			m.paint((x, y, z) -> x > 0 ? z > 0 ? 0xFFD84A : BLUE : z > 0 ? GREEN : RED).c(RED).block(0, 7, 0, 9, 3, 9).block(0, 10, 0, 7, 1.4f, 7).paint(null).c(RED).cube(-3.5f, 6.8f, 4.4f, 7, 0.7f, 3);
			m.c(GREY).block(0, 11.2f, 0, 0.8f, 2, 0.8f);
			m.bone((mat, t) -> mat.rotateY(t * 9));
			m.c(GOLD).block(0, 12.8f, 0, 1.4f, 1.2f, 1.4f).c(RED).cube(0.5f, 13.1f, -0.9f, 4.5f, 0.5f, 1.8f).c(0xFFD84A).cube(-5, 13.1f, -0.9f, 4.5f, 0.5f, 1.8f).end();
		});
		to.add(h, "miner_helmet", "Casco da Minatore", "Miner Helmet", RARE, m -> {
			m.c(0xFFC02E, Material.GLOSS).block(0, 7, 0, 9.4f, 3, 9.4f).block(0, 10, 0, 7.6f, 1.6f, 7.6f).block(0, 6.6f, 0, 11, 0.8f, 11).c(0xE8A41C).block(0, 10, 0, 1.4f, 2.2f, 8.6f);
			m.c(0x3A3A46).block(0, 7.6f, 0, 9.7f, 0.9f, 9.7f).c(0x4A4F5C).cube(-1.8f, 7.8f, 4.6f, 3.6f, 3.4f, 1.2f);
			m.bone((mat, t) -> mat.translate(0, 0, t % 5 > 4.7f && t % 0.1f > 0.05f ? -0.6f : 0));
			m.glow(0xFFF6C2).cube(-1.2f, 8.3f, 5.4f, 2.4f, 2.4f, 0.8f).end();
		});
		to.add(h, "astronaut_helmet", "Casco da Astronauta", "Astronaut Helmet", EPIC, m -> {
			m.c(0xEEF2F8).cube(-5.2f, 9, -5.2f, 10.4f, 1.4f, 10.4f).cube(-5.2f, -0.6f, -5.2f, 10.4f, 10, 1.2f).cube(-5.2f, -0.6f, -4, 1, 9.6f, 8.6f).cube(4.2f, -0.6f, -4, 1, 9.6f, 8.6f).block(0, 10.4f, 0, 7.5f, 0.8f, 7.5f);
			m.cube(-5.2f, 7.4f, 4.4f, 10.4f, 2, 1.2f).cube(-5.2f, -0.6f, 4.4f, 10.4f, 1.6f, 1.2f).cube(-5.2f, 1, 4.4f, 1.4f, 6.4f, 1.2f).cube(3.8f, 1, 4.4f, 1.4f, 6.4f, 1.2f);
			m.c(GOLD).cube(-4, 8, 5.2f, 8, 2, 0.8f).c(GREY).block(0, -1.4f, 0, 9.6f, 1, 9.6f).c(RED).cube(-0.8f, 4, -5.8f, 1.6f, 7, 0.8f).cube(-0.8f, 11, -5, 1.6f, 0.6f, 8);
			m.mirrored(() -> m.c(GREY).cube(5, 2.8f, -1.6f, 1, 3.2f, 3.2f).c(RED).cube(5.9f, 3.6f, -0.8f, 0.5f, 1.6f, 1.6f));
			m.c(0x59627A).cube(4.2f, 10, -3, 0.5f, 3.4f, 0.5f, 0.5f);
			m.bone((mat, t) -> mat.translate(4.4f, 13.8f, -2.8f).scale(t % 1.6f < 0.3f ? 1.5f : 1).translate(-4.4f, -13.8f, 2.8f));
			m.glow(0xFF5A5A).cube(3.9f, 13.2f, -3.3f, 1.1f, 1.1f, 1.1f, 0.5f).end();
		});
		to.add(h, "pumpkin_hat", "Zucca in Testa", "Pumpkin Hat", RARE, m -> {
			m.paint((x, y, z) -> Math.floorMod((int) Math.floor(x + 20), 3) == 0 && Math.abs(z) > 4 || Math.floorMod((int) Math.floor(z + 20), 3) == 0 && Math.abs(x) > 4 ? 0xD0621A : -1).c(0xF0821E).block(0, 8, 0, 10, 8, 10).paint(null).c(0x4C7A34).block(0, 16, 0, 2, 2, 2).cube(0, 17.2f, -1, 2.4f, 1, 2).c(0x6AA040).cube(-3.6f, 16, -0.5f, 2.8f, 0.5f, 2.4f);
			m.art(0, 11.8f, 5.1f, 0.8f, 0.4f, "g", new int[] {GLOW | 0xFFE66B}, ".gg...gg.", "ggg...ggg", ".........", "....g....", "g.......g", "gggg.gggg", ".ggggggg.", "..g...g..");
		});
		to.add(h, "gift_hat", "Regalo in Testa", "Gift Hat", RARE, m -> gift(m, 0, 8, 0, 8, 6, RED, GOLD));
		to.add(h, "tree_hat", "Alberello di Natale", "Christmas Tree Hat", EPIC, m -> {
			Mesh.Paint leaf = (x, y, z) -> noise((int) Math.floor(x) * 5 + (int) Math.floor(z), (int) Math.floor(y)) > 0.75f ? 0x46B06A : -1;
			m.c(BROWN, Material.WOOD).block(0, 8, 0, 2.4f, 2, 2.4f).paint(leaf).c(0x24804A).block(0, 9.5f, 0, 10, 2, 10).block(0, 11.5f, 0, 8, 1, 8).block(0, 12.5f, 0, 7, 2, 7).block(0, 14.5f, 0, 5, 1, 5).block(0, 15.5f, 0, 4, 2, 4).block(0, 17.5f, 0, 2, 1.4f, 2).paint(null);
			int[] c = {0xFF5A5A, 0xFFD84A, 0x5AB8FF, 0xFF8FD0};
			for (int i = 0; i < 12; i++) {
				int k = i;
				float r = i < 6 ? 5 : i < 10 ? 3.5f : 2;
				float y = i < 6 ? 10 : i < 10 ? 13 : 16;
				m.push().rot(0, i % 4 * 90, 0);
				m.bone((mat, t) -> {
					if ((t * 1.4f + k * 0.29f) % 1 < 0.3f) {
						mat.scale(1.01f, 1, 1.01f);
					}
				});
				m.glow(c[i % 4]).cube((i % 3 - 1) * r * 0.55f - 0.5f, y, r - 0.2f, 1, 1, 0.7f).end().pop();
			}
			m.bone((mat, t) -> mat.rotateY(t * 1.2f));
			m.art(0, 20.4f, 0, 0.55f, 1, "w", new int[] {GLOW | 0xFFE04A}, STAR).end();
		});
		to.add(h, "mushroom_hat", "Cappello a Fungo", "Mushroom Hat", RARE, m -> {
			Mesh.Paint spots = (x, y, z) -> {
				int u = Math.floorMod((int) Math.floor(x + 30), 6);
				int v = Math.floorMod((int) Math.floor(z + 30), 6);
				int w = Math.floorMod((int) Math.floor(y), 5);
				return y > 12.9f ? u < 2 && v < 2 ? WHITE : -1 : (Math.abs(x) > Math.abs(z) ? v : u) < 2 && w < 2 ? WHITE : -1;
			};
			m.c(0xF2E6D0).block(0, 7, 0, 9, 2, 9).paint(spots).c(0xE0303A).block(0, 9, 0, 15, 2.5f, 15).block(0, 11.5f, 0, 12, 1.5f, 12).block(0, 13, 0, 8, 1, 8).paint(null).c(0xE8D4B4).block(0, 8.4f, 0, 13.5f, 0.7f, 13.5f);
		});
		to.add(h, "snowman_hat", "Pupazzo di Neve in Testa", "Snowman Hat", EPIC, m -> {
			m.c(WHITE).block(0, 8, 0, 7, 5, 7).c(BLACK).cube(-0.5f, 11, 3.4f, 1, 1, 0.5f).cube(-0.5f, 9, 3.4f, 1, 1, 0.5f);
			m.mirrored(() -> {
				m.joint(3.4f, 11, 0, t -> a(0, 0, 24 + 14 * s(t, 0.8f, 0)));
				m.c(BROWN, Material.WOOD).cube(3.2f, 10.6f, -0.4f, 4, 0.8f, 0.8f).cube(5.8f, 11.2f, -0.4f, 0.8f, 1.4f, 0.8f).end();
			});
			m.joint(0, 13, 0, t -> a(0, 12 * s(t, 0.25f, 0), 5 * s(t, 0.4f, 0)));
			m.c(RED).block(0, 12.6f, 0, 6, 1.4f, 6).cube(1.2f, 10, 3, 1.6f, 3, 0.8f).c(WHITE).block(0, 14, 0, 5.4f, 4.4f, 5.4f).c(BLACK).mirrored(() -> m.cube(0.9f, 16.2f, 2.6f, 0.9f, 1.2f, 0.4f, 0.9f)).c(ORANGE).cube(-0.5f, 15, 2.6f, 1, 1, 2.4f).c(BLACK).block(0, 18.2f, 0, 7, 0.8f, 7).block(0, 19, 0, 4.6f, 3, 4.6f).c(RED).block(0, 19, 0, 5, 0.9f, 5).end();
		});
		to.add(h, "flower_crown", "Corona di Fiori", "Flower Crown", COMMON, m -> {
			m.c(0x3E8E4E);
			ring(m, 7.4f, 9.6f, 0.8f, 1);
			int[] c = {PINK, WHITE, 0xFFD84A, 0xC59BFF};
			for (int i = 0; i < 12; i++) {
				m.push().rot(0, i / 3 * 90, 0).art((i % 3 - 1) * 3.2f, 7.9f + (i % 2) * 0.6f, 5.1f, 0.6f, 0.7f, "pc", new int[] {c[i % 4], i % 4 == 2 ? ORANGE : 0xFFC93C}, ".pp.", "pccp", "pccp", ".pp.").pop();
			}
		});
		to.add(h, "knight_helmet", "Elmo da Cavaliere", "Knight Helmet", EPIC, m -> {
			m.c(0xB9C3D1).cube(-4.8f, 8, -4.8f, 9.6f, 1.4f, 9.6f).cube(-4.8f, -0.4f, -4.8f, 9.6f, 8.6f, 1).cube(-4.8f, -0.4f, -4, 0.9f, 8.4f, 8.4f).cube(3.9f, -0.4f, -4, 0.9f, 8.4f, 8.4f).cube(-4.8f, -0.4f, 4, 9.6f, 2.6f, 0.9f).block(0, 9.4f, 0, 7, 0.8f, 8);
			m.joint(0, 6.6f, 0, t -> a(-4 + 3 * s(t, 0.2f, 0), 0, 0));
			m.paint((x, y, z) -> y > 7.4f && y < 9 && Math.floorMod((int) Math.floor(x + 20), 2) == 0 ? 0x2A2E38 : -1).c(0x8793A5).cube(-5.2f, 6.6f, 3, 10.4f, 3, 2.8f).paint(null).end();
			m.mirrored(() -> m.c(GOLD).cube(4.6f, 6, -0.4f, 1, 1.8f, 1.8f));
			m.c(GOLD).block(0, 10, 0, 1.6f, 1.2f, 4);
			for (int i = 0; i < 4; i++) {
				int k = i;
				m.joint(0, 11, 1 - i * 1.6f, t -> a(5 * s(t, 0.5f, -k * 0.12f), 0, 0));
				m.c(i % 2 == 0 ? RED : 0xF0484A, Material.FEATHER).cube(-0.9f, 10.6f - Math.max(0, i - 1) * 1.4f, -0.5f - i * 1.9f, 1.8f, new float[] {3.4f, 4.4f, 4.4f, 4}[i], 2.2f);
			}
			m.end().end().end().end();
		});
		to.add(h, "shark_hat", "Squalo Affamato", "Hungry Shark", LEGENDARY, m -> {
			Mesh.Paint two = (x, y, z) -> y < 8.8f ? 0xE8F0F6 : -1;
			m.paint(two).c(0x4F7C9E).cube(-5.2f, 7, -5.5f, 10.4f, 5.5f, 11).cube(-4.6f, 8, 5.4f, 9.2f, 4, 3.4f).paint(null).c(0x3F6A8C).cube(-0.6f, 12.4f, -3, 1.2f, 1.6f, 4).cube(-0.6f, 14, -3, 1.2f, 1.6f, 2.4f);
			for (int i = 0; i < 6; i++) {
				m.c(WHITE).cube(-4.3f + i * 1.5f, 6.8f, 7.8f, 0.9f, 1.3f, 0.8f, 0.5f);
			}
			m.mirrored(() -> {
				m.c(WHITE).cube(4.5f, 9.6f, 5.8f, 0.5f, 1.8f, 1.8f, 0.6f).c(BLACK).cube(4.7f, 9.8f, 6.6f, 0.5f, 1.2f, 1.2f, 0.6f);
				for (int i = 0; i < 3; i++) {
					m.c(0x2F5470).cube(5, 8.8f, 1.6f - i * 1.5f, 0.4f, 2.2f, 0.6f, 0.5f);
				}
				m.joint(5, 9, -1, t -> a(0, 0, -20 + 10 * s(t, 0.6f, 0)));
				m.c(0x3F6A8C).cube(5, 8.4f, -2.4f, 4.6f, 1, 3.2f).end();
			});
			m.joint(0, 9.5f, -5.5f, t -> a(0, 20 * s(t, 0.7f, 0), 0));
			m.paint(two).c(0x4F7C9E).cube(-2, 7.6f, -9, 4, 3.8f, 4).paint(null).c(0x3F6A8C).cube(-0.6f, 10, -11.6f, 1.2f, 4.4f, 3).cube(-0.6f, 7.4f, -11, 1.2f, 2.8f, 2.4f).end();
		});
		to.add(h, "seal_hat", "Foca in Testa", "Sleepy Seal", COMMON, m -> {
			m.bone((mat, t) -> mat.translate(0, 8, 0).scale(1, 1 + 0.025f * s(t, 0.3f, 0), 1).translate(0, -8, 0));
			m.c(0xF2F2EE).cube(-4.5f, 8, -5, 9, 4.6f, 8.5f).cube(-3, 8, -8, 6, 3, 3.4f);
			m.joint(0, 9.5f, 3, t -> a(3 * s(t, 0.3f, 0), 8 * s(t, 0.12f, 0), 0));
			m.c(0xF6F6F2).cube(-3.8f, 8, 2.6f, 7.6f, 5.4f, 4.6f).c(0xE0E0DA).cube(-2, 8.6f, 7, 4, 2.2f, 1);
			m.c(BLACK).cube(-0.6f, 10.2f, 7.7f, 1.2f, 0.8f, 0.5f, 0.6f).mirrored(() -> m.cube(1.6f, 10.8f, 7, 1.4f, 1.6f, 0.4f, 0.8f)).end();
			m.mirrored(() -> {
				m.joint(4.4f, 9, 1.4f, t -> a(0, 0, -34 + 6 * s(t, 0.3f, 0)));
				m.c(0xE4E4DE).cube(4, 8.4f, 0, 4.6f, 1, 2.8f).end();
				m.joint(1.4f, 8.6f, -8, t -> a(8 * s(t, 0.7f, 0), 0, 0));
				m.c(0xE4E4DE).cube(0.4f, 8, -11, 2.4f, 0.9f, 3.4f).end();
			});
			m.end();
		});
		// ------------------------------------------------------------- nuovi
		to.add(h, "camo_bucket_hat", "Pescatore Mimetico", "Camo Bucket Hat", COMMON, m -> bucketHat(m, 0x5A6A3A, 0x3A4428, (x, y, z) -> {
			int k = Math.floorMod((int) Math.floor(x * 0.8f) * 5 + (int) Math.floor(y * 1.3f) * 3 + (int) Math.floor(z * 0.7f) * 7, 6);
			return k == 0 ? 0x3A2A1E : k == 3 ? 0x8A9A5A : -1;
		}));
		to.add(h, "pink_beanie", "Berretto Rosa", "Pink Beanie", COMMON, m -> {
			Mesh.Paint rib = (x, y, z) -> Math.floorMod((int) Math.floor(x) + (int) Math.floor(z), 2) == 0 ? 0xF070A8 : -1;
			m.paint(rib).c(PINK).block(0, 8, 0, 9, 3, 9).block(0, 11, 0, 7, 1.5f, 7).paint(null).c(0xE85A98).block(0, 6, 0, 10, 2.5f, 10);
			m.joint(0, 12.5f, 0, t -> a(5 * s(t, 0.7f, 0), 0, 5 * s(t, 0.6f, 0)));
			m.c(WHITE, Material.FUR).block(0, 12.2f, 0, 3.5f, 3, 3.5f).end();
		});
		to.add(h, "frog_hat", "Cappello Rana", "Frog Hat", COMMON, m -> {
			m.c(0x5AB84A).block(0, 6.5f, 0, 9.4f, 4, 9.4f).block(0, 10.5f, 0, 8, 1, 8).c(0x2E7A34).block(0, 6.5f, 0, 9.8f, 1, 9.8f);
			m.mirrored(() -> m.c(0x5AB84A).cube(1, 10.5f, 1.4f, 3, 2.6f, 3).c(WHITE).cube(1.6f, 11.2f, 4.2f, 1.8f, 1.8f, 0.5f).c(BLACK).cube(2.2f, 11.4f, 4.5f, 0.9f, 1.2f, 0.4f));
			m.c(0xE84A6A, Material.PIXEL).cube(-2, 8, 4.75f, 4, 0.6f, 0.3f, 0.5f);
		});
		to.add(h, "bear_ears", "Orecchie da Orsetto", "Bear Ears", COMMON, m -> {
			headband(m, 0x7A4A2B);
			m.mirrored(() -> {
				m.joint(3, 8.6f, 0, t -> a(0, 0, t % 5 > 4.7f ? -10 : 0));
				m.c(0x7A4A2B).block(3, 8.4f, 0, 3.2f, 3, 1.6f).block(3, 11.2f, 0, 2.2f, 0.6f, 1.6f).c(0xE0B088).block(3, 8.8f, 0.6f, 1.8f, 1.8f, 0.6f).end();
			});
		});
		to.add(h, "fox_ears", "Orecchie da Volpe", "Fox Ears", COMMON, m -> {
			headband(m, 0xE8762A);
			m.mirrored(() -> {
				m.joint(3, 8.4f, 0, t -> a(0, 0, t % 4.4f > 4.1f ? -12 : 0));
				m.push().at(2.8f, 8.4f, 0).rot(0, 0, -10).c(0xE8762A).block(0, 0, 0, 3.6f, 1.6f, 1.4f).block(0, 1.6f, 0, 2.8f, 1.6f, 1.4f).block(0, 3.2f, 0, 1.8f, 1.4f, 1.4f).c(0x2A1A16).block(0, 4.4f, 0, 1.2f, 1, 1.4f)
						.c(WHITE).block(0, 0.4f, 0.6f, 2, 2, 0.6f).pop().end();
			});
		});
		to.add(h, "sport_visor", "Visiera Sportiva", "Sport Visor", COMMON, m -> {
			m.c(WHITE).block(0, 6.8f, 0, 9.2f, 1.6f, 9.2f).c(0x3C82F0).cube(-4, 6.8f, 4.4f, 8, 0.6f, 4.4f).cube(-3, 6.8f, 8.6f, 6, 0.6f, 1);
			m.c(0x3C82F0).cube(-4.7f, 7.2f, -1, 0.2f, 0.8f, 2);
		});
		to.add(h, "green_witch_hat", "Cappello da Strega Verde", "Green Witch Hat", COMMON, m -> pointHat(m, 0x2E6A3A, 0x9A5AE0));
		to.add(h, "disco_ball", "Palla da Discoteca", "Disco Ball", LEGENDARY, m -> {
			int[] c = {0xE9F4FF, 0x9FD0FF, 0xFFC2F0, 0xBFB0FF, 0xFFFFFF};
			m.c(GREY).block(0, 18, 0, 1.6f, 1.2f, 1.6f);
			m.bone((mat, t) -> mat.rotateY(t * 1.6f));
			m.paint((x, y, z) -> c[(int) (noise((int) Math.floor(x + 20) * 13 + (int) Math.floor(z + 20), (int) Math.floor(y)) * 5)]).glow(0xFFFFFF).block(0, 9.5f, 0, 9, 7, 5).block(0, 9.5f, 0, 5, 7, 9).block(0, 8.5f, 0, 5, 9, 5).block(0, 10, 0, 7.5f, 6, 7.5f).block(0, 9, 0, 7, 8, 5).block(0, 9, 0, 5, 8, 7).paint(null).end();
		});
	}

	// ------------------------------------------------------------------ viso

	/** Stanghette degli occhiali. */
	private static void arms(Mesh m, int color) {
		m.c(color).mirrored(() -> m.cube(4.1f, 4.3f, -1.5f, 0.5f, 0.6f, 6.2f, 0.5f));
	}

	private static void faces(Adder to) {
		Slot f = Slot.FACE;
		to.add(f, "round_glasses", "Occhiali Tondi", "Round Glasses", COMMON, m -> {
			arms(m, 0x2B2B36);
			m.art(0, 3.9f, 4.5f, 0.5f, 0.5f, "fg", new int[] {0x2B2B36, 0xCFE8F8}, "...fff.....fff...", "..f...f...f...f..", ".f.....fff.....f.", "ff.....f.f.....ff", ".f.....f.f.....f.", "..f...f...f...f..", "...fff.....fff...");
		});
		to.add(f, "sunglasses", "Occhiali da Sole", "Sunglasses", RARE, m -> {
			arms(m, 0x16161C);
			m.art(0, 3.9f, 4.6f, 0.5f, 0.6f, "kdw", new int[] {0x121218, 0x2E3450, 0xA8C0E8}, "kkkkkkkkkkkkkkkkkk", ".kdddddk..kdddddk.", ".kdwwddk..kdwwddk.", ".kddddwk..kddddwk.", "..kdddk....kdddk..", "...kkk......kkk...");
		});
		to.add(f, "pixel_shades", "Occhiali Pixelati", "Pixel Shades", COMMON, m -> {
			arms(m, 0x0E0E12);
			m.bone((mat, t) -> mat.translate(0, 0.25f * Math.max(0, s(t, 0.2f, 0)), 0));
			m.art(0, 3.9f, 4.7f, 0.62f, 0.5f, "kw", new int[] {0x0E0E12, 0xF4F7FC}, "kkkkkkkkkkkkkkkk", ".kwkwkkk.kwkwkk.", "..kwkwk...kwkw..", "...kkk.....kkk..").end();
		});
		to.add(f, "heart_glasses", "Occhiali a Cuore", "Heart Glasses", RARE, m -> {
			arms(m, 0xE84A94);
			m.art(0, 3.8f, 4.6f, 0.5f, 0.6f, "pdw", new int[] {0xFF8FC7, 0xC8305E, 0xFFE0F0}, ".pp.pp.....pp.pp.", "pddpddp...pddpddp", "pdwdddp...pdwdddp", "pdddddp...pdddddp", ".pdddp.....pdddp.", "..pdp.......pdp..", "...p.........p...");
		});
		to.add(f, "glasses_3d", "Occhiali 3D", "3D Glasses", COMMON, m -> {
			arms(m, WHITE);
			m.art(0, 4, 4.6f, 0.5f, 0.5f, "wrb", new int[] {WHITE, 0xE8323A, 0x2E8CF0}, "wwwwwwwwwwwwwwwwww", "wrrrrrrrwwbbbbbbbw", "wrrrrrrrwwbbbbbbbw", "wrrrrrrrwwbbbbbbbw", "wwwwwwwww.wwwwwwww");
		});
		to.add(f, "monocle", "Monocolo", "Monocle", RARE, m -> {
			m.art(2, 3.8f, 4.5f, 0.5f, 0.6f, "g", new int[] {GOLD}, "..ggg..", ".g...g.", "g.....g", "g.....g", "g.....g", ".g...g.", "..ggg..");
			m.joint(3.6f, 3, 4.5f, t -> a(0, 0, 7 * s(t, 0.6f, 0)));
			for (int i = 0; i < 6; i++) {
				m.c(i % 2 == 0 ? GOLD : 0xD99A14).cube(3.4f + (i % 2) * 0.2f, 2.4f - i * 0.7f, 4.3f, 0.5f, 0.6f, 0.4f, 0.5f);
			}
			m.end();
		});
		to.add(f, "eyepatch", "Benda da Pirata", "Eyepatch", COMMON, m -> {
			m.c(0x1E1E26).cube(-4.3f, 5, -4.3f, 8.6f, 0.6f, 8.6f, 0.6f).cube(0.6f, 2.8f, 4.1f, 2.8f, 2.6f, 0.5f, 0.5f);
			m.art(2, 4, 4.7f, 0.26f, 0.2f, "wb", new int[] {WHITE, BLACK}, SKULL);
		});
		to.add(f, "clown_nose", "Naso da Clown", "Clown Nose", COMMON, m -> m.c(0xE8323A, Material.GLOSS).cube(-1.2f, 1.8f, 4, 2.4f, 2.4f, 2, 0.6f).c(0xFFB0B0).cube(-0.8f, 3.2f, 5.7f, 0.7f, 0.7f, 0.5f, 0.7f));
		to.add(f, "rudolph_nose", "Naso di Rudolph", "Rudolph Nose", RARE, m -> {
			m.bone((mat, t) -> mat.translate(0, 3, 5).scale(1 + 0.12f * s(t, 1, 0)).translate(0, -3, -5));
			m.glow(0xFF3038).cube(-1.2f, 1.8f, 4, 2.4f, 2.4f, 2, 0.6f).glow(0xFFC8C8).cube(-0.8f, 3.2f, 5.7f, 0.7f, 0.7f, 0.5f, 0.7f).end();
		});
		to.add(f, "moustache", "Baffoni", "Moustache", COMMON, m -> m.art(0, 2, 4.5f, 0.5f, 0.8f, "bd", new int[] {0x5A3420, 0x3A2012}, "b...............b", "bb....bbbbb....bb", ".bbbbbbbbbbbbbbb.", "..dbbbbbdbbbbbd..", "....dddd.dddd...."));
		to.add(f, "santa_beard", "Barba di Babbo Natale", "Santa Beard", RARE, m -> {
			m.c(WHITE, Material.FUR).mirrored(() -> m.cube(3.4f, 0, 0.5f, 1.2f, 4, 3.4f)).cube(-4.4f, -1, 3.2f, 8.8f, 2.4f, 1.6f).mirrored(() -> m.cube(2, 1.2f, 3.4f, 2.4f, 1.8f, 1.2f));
			m.joint(0, 0, 4, t -> a(4 * s(t, 0.5f, 0), 0, 0));
			m.c(0xE8ECF4, Material.FUR).cube(-3.5f, -3, 3, 7, 2.2f, 1.8f).cube(-2.4f, -4.8f, 3.2f, 4.8f, 2, 1.5f).cube(-1.2f, -6, 3.4f, 2.4f, 1.4f, 1.2f).end();
			m.c(WHITE, Material.FUR).mirrored(() -> m.cube(0.1f, 1.6f, 4, 2.8f, 1.1f, 1.4f).cube(2.4f, 1.2f, 4, 1.4f, 1, 1.2f));
		});
		to.add(f, "ski_goggles", "Maschera da Sci", "Ski Goggles", RARE, m -> {
			m.c(0x2F6DB5).cube(-4.4f, 3.2f, -4.4f, 8.8f, 1.8f, 8.8f, 0.6f).c(0x1E1E28).cube(-4.4f, 2, 4, 8.8f, 4, 1.2f, 0.5f);
			m.paint((x, y, z) -> Math.floorMod((int) Math.floor((x + y) * 2), 9) < 2 ? 0xFFE0A0 : y > 4.2f ? 0xFFB03C : -1).c(0xF27A1E, Material.GLOSS).cube(-3.8f, 2.6f, 5, 7.6f, 2.8f, 0.4f, 0.4f).paint(null);
		});
		to.add(f, "carnival_mask", "Maschera di Carnevale", "Carnival Mask", EPIC, m -> {
			m.art(0, 4.2f, 4.6f, 0.5f, 0.6f, "pgk", new int[] {0x8A2BC2, GOLD, 0x1E1228}, "g...............g", "gpg...........gpg", "gppggg.ggg.gggppg", "gppppppppppppppg.", ".gpgkkkgpgkkkgpg.", ".gpgkkkgpgkkkgpg.", "..gpggggpggggpg..", "...gggg...gggg...");
			int[] c = {0xE8433C, 0xFFC63C, 0x2E9E5B, 0x3C82F0, 0xE85AB0};
			for (int i = 0; i < 5; i++) {
				int k = i;
				m.joint(3, 5.6f, 4.4f, t -> a(0, 0, 3 * s(t, 0.5f, k * 0.1f)));
				m.c(c[i], Material.FEATHER).push().at(3, 5.6f, 4.3f - i * 0.1f).rot(0, 0, 24 - i * 17).block(0, 0, 0, 0.8f, 2.4f, 0.4f).block(0, 2.4f, 0, 1.4f, 2.6f, 0.4f).block(0, 5, 0, 0.8f, 0.8f, 0.4f).pop().end();
			}
		});
		to.add(f, "cyber_visor", "Visore Cyber", "Cyber Visor", LEGENDARY, m -> {
			m.c(0x1C2030).cube(-4.7f, 2.8f, 2, 9.4f, 3, 3.2f, 0.5f).mirrored(() -> m.cube(4.1f, 3.4f, -2, 0.7f, 1.6f, 4.4f, 0.5f));
			m.glow(0x2BE8FF).cube(-4, 3.5f, 5, 8, 1.5f, 0.4f, 0.5f).mirrored(() -> m.glow(0xFF3CB4).cube(4.6f, 3.9f, -1.6f, 0.4f, 0.6f, 3.6f, 0.6f));
			m.bone((mat, t) -> mat.translate(3.1f * s(t, 0.45f, 0), 0, 0));
			m.glow(0xFFFFFF).cube(-0.8f, 3.5f, 5.1f, 1.6f, 1.5f, 0.5f, 0.5f).end();
		});
		to.add(f, "ninja_mask", "Maschera da Ninja", "Ninja Mask", EPIC, m -> {
			m.c(0x22242E).cube(-4.4f, -0.2f, -4.4f, 8.8f, 3.2f, 8.8f).c(0xC2242E).cube(-4.4f, 5.6f, -4.4f, 8.8f, 1.6f, 8.8f, 0.8f).c(GREY).cube(-2, 5.5f, 4.2f, 4, 1.8f, 0.5f, 0.5f).c(0x3A4050).cube(-0.3f, 5.8f, 4.6f, 0.6f, 1.2f, 0.3f, 0.3f).cube(-0.9f, 6.1f, 4.6f, 1.8f, 0.6f, 0.3f, 0.3f);
			m.mirrored(() -> {
				m.joint(0.5f, 6.4f, -4.4f, t -> a(40 + 14 * s(t, 1, 0), 10, 14));
				m.c(0xC2242E).cube(0, 1.6f, -5, 1.4f, 5, 0.5f, 0.7f).end();
			});
		});
		to.add(f, "star_glasses", "Occhiali a Stella", "Star Glasses", COMMON, m -> {
			arms(m, GOLD);
			m.art(0, 3.8f, 4.6f, 0.5f, 0.6f, "gdw", new int[] {0xFFC63C, 0xFF8A1E, 0xFFF2B0}, "...g.......g...", "..ggg.....ggg..", "ggdwdgg.ggdwdgg", ".gdddg...gdddg.", ".ggdgg...ggdgg.", ".g...g...g...g.");
		});
		to.add(f, "aviator_glasses", "Occhiali da Aviatore", "Aviator Glasses", COMMON, m -> {
			arms(m, 0xC8A050);
			m.art(0, 3.9f, 4.6f, 0.5f, 0.6f, "kdw", new int[] {0xC8A050, 0x3A2E24, 0x8A7050}, "kkkkkkk..kkkkkkk", "kdddwdk..kdddwdk", "kddddwk..kddddwk", "kddddk....kddddk", ".kddk......kddk.", "..kk........kk..");
		});
		to.add(f, "nerd_glasses", "Occhiali da Secchione", "Nerd Glasses", COMMON, m -> {
			arms(m, 0x16161C);
			m.art(0, 3.9f, 4.6f, 0.5f, 0.6f, "kgw", new int[] {0x16161C, 0xCFE8F8, 0xFFFFFF}, "kkkkkkkkkkkkkkkk", "kgwggggkkggwgggk", "kggggggk.kgggggk", "kggggggk.kgggggk", "kkkkkkkk.kkkkkkk");
			m.c(WHITE).cube(-0.6f, 4.2f, 4.9f, 1.2f, 1.2f, 0.4f);
		});
		to.add(f, "bubblegum", "Gomma da Masticare", "Bubble Gum", COMMON, m -> {
			m.bone((mat, t) -> {
				float w = t % 5 / 5;
				// si gonfia piano e scoppia
				float k = w < 0.75f ? 0.25f + w * 1.3f : w < 0.79f ? 1.5f : 0.01f;
				mat.translate(0, 1.6f, 4.2f).scale(k).translate(0, -1.6f, -4.2f);
			});
			m.c(0xFF8AC8, Material.GLOSS).cube(-1.6f, 0.4f, 4.4f, 3.2f, 2.4f, 2.4f, 0.8f).cube(-1.2f, 0, 4.4f, 2.4f, 3.2f, 2.4f, 0.8f).cube(-1.2f, 0.4f, 4.2f, 2.4f, 2.4f, 3, 0.8f).c(0xFFD8F0).cube(-0.9f, 2, 7, 0.8f, 0.8f, 0.4f, 0.8f).end();
		});
	}

	// ------------------------------------------------------------------ ali

	/**
	 * Coppia di ali fatte di una sprite: la colonna 0 è l'attacco, alla riga {@code rootRow}. Si aprono di {@code open}
	 * gradi verso dietro e sbattono di {@code flap}.
	 */
	private static void wings(Mesh m, float y, float open, float flap, float hz, float px, float depth, int w, int h, int rootRow, Mesh.Sprite sprite) {
		m.mirrored(() -> {
			m.joint(0.8f, y, -2.4f, t -> a(0, open + flap * s(t, hz, 0), 3 * s(t, hz, 0.2f)));
			m.sprite(0.6f, y - rootRow * px, -2.9f, px, depth, w, h, sprite).end();
		});
	}

	private static final int[] ARM = {16, 17, 18, 20, 21, 22, 23, 24, 25, 26, 27, 28, 28, 29, 29, 30, 30, 30, 30, 29, 29, 28, 28, 27, 26, 25, 24, 23, 22, 20, 19, 17};

	/** Ala di piume su tre file, 32x32; {@code c}: braccio, copritrici, secondarie, remiganti, punte. */
	private static Mesh.Sprite feathers(boolean glow, int... c) {
		int alpha = glow ? GLOW : 0xFF000000;
		return (i, j) -> {
			int top = ARM[i];
			int d = top - j;
			if (d < 0) {
				return 0;
			}
			if (d < 2) {
				return alpha | c[0];
			}
			float[] len = {0.34f, 0.64f, 1};
			for (int layer = 0; layer < 3; layer++) {
				int fw = 4;
				int x = i + layer * 2;
				float center = Math.floorDiv(x, fw) * fw + 1.5f;
				float dx = Math.abs(x - center);
				float u = Math.clamp((center - layer * 2) / 31, 0, 1);
				float full = 13 + 12 * (float) Math.sin(Math.PI * (0.12 + 0.62 * u));
				float l = full * len[layer] - (dx > 1 ? 2 : 0);
				if (d < l) {
					boolean edge = x % fw == 0;
					int rgb = layer == 2 && d > full * 0.82f ? c[4] : c[1 + layer];
					return alpha | Mesh.shadeOf(rgb, edge ? 0.8f : d > l - 2 ? 0.92f : 1);
				}
			}
			return 0;
		};
	}

	/** Ala a membrana, 34x32: dita che partono dal polso e bordo a festoni. */
	private static Mesh.Sprite membrane(int bone, int claw, java.util.function.IntBinaryOperator skin) {
		float[][] tips = {{33, 27}, {30, 13}, {22, 4}, {12, 2}, {3, 6}, {0, 15}};
		float wx = 12;
		float wy = 28;
		return (i, j) -> {
			if (i >= 11 && i <= 12 && j > 28 && j < 32 || i == 13 && j == 31) {
				return 0xFF000000 | claw;
			}
			float x = i - wx;
			float y = j - wy;
			for (int k = 0; k < tips.length; k++) {
				float tx = tips[k][0] - wx;
				float ty = tips[k][1] - wy;
				float along = Math.clamp((x * tx + y * ty) / (tx * tx + ty * ty), 0, 1);
				float dist = (float) Math.hypot(x - tx * along, y - ty * along);
				if (dist < (k == 5 ? 1.5f : k == 0 ? 1.2f : 0.75f)) {
					return 0xFF000000 | (along > 0.9f && k < 5 ? claw : Mesh.shadeOf(bone, 1 - 0.15f * along));
				}
			}
			float ang = (float) Math.atan2(y, x);
			float r = (float) Math.hypot(x, y);
			for (int k = 0; k + 1 < tips.length; k++) {
				float a0 = angle(tips[k], wx, wy);
				float a1 = angle(tips[k + 1], wx, wy);
				float q = ang > 0.2f ? ang - 6.2832f : ang;
				if (q <= a0 && q >= a1) {
					float t = (q - a0) / (a1 - a0);
					float r0 = (float) Math.hypot(tips[k][0] - wx, tips[k][1] - wy);
					float r1 = (float) Math.hypot(tips[k + 1][0] - wx, tips[k + 1][1] - wy);
					float edge = 1 / ((1 - t) / r0 + t / r1) - 3.6f * (float) Math.sin(Math.PI * t);
					return r < edge ? skin.applyAsInt(i, j) : 0;
				}
			}
			return 0;
		};
	}

	private static float angle(float[] tip, float wx, float wy) {
		float a = (float) Math.atan2(tip[1] - wy, tip[0] - wx);
		return a > 0.2f ? a - 6.2832f : a;
	}

	private static java.util.function.IntBinaryOperator leather(int dark, int light) {
		return (i, j) -> {
			float k = Math.clamp((28 - j) / 26f, 0, 1);
			float v = (float) Math.abs(Math.sin(i * 0.9 + j * 0.35 + Math.sin(j * 0.6)));
			return 0xFF000000 | Mesh.shadeOf(Mesh.mixOf(dark, light, Math.round(k * 5) / 5f), v < 0.12f ? 0.8f : 1);
		};
	}

	private static java.util.function.IntBinaryOperator galaxy(int a, int b) {
		return (i, j) -> {
			float n = noise(i, j);
			if (n > 0.965f) {
				return GLOW | 0xFFFFFF;
			}
			float w = 0.5f + 0.5f * (float) Math.sin(i * 0.28 + Math.sin(j * 0.31) * 1.6);
			return GLOW | Mesh.mixOf(a, b, Math.round(w * 4) / 4f);
		};
	}

	/** Ala d'insetto, 24x36: due lobi con bordo, venature e macchie. */
	private static Mesh.Sprite insect(int edge, boolean glow, boolean lower, int... fill) {
		int alpha = glow ? GLOW : 0xFF000000;
		return (i, j) -> {
			float up = (float) Math.pow(Math.abs((i - 11.5f) * 0.9f + (j - 25) * 0.3f) / 12, 2.3) + (float) Math.pow(Math.abs((j - 25) * 0.95f - (i - 11.5f) * 0.45f) / 10, 2.3);
			float low = lower ? (float) Math.pow(Math.abs(i - 8.5f + (j - 9) * 0.25f) / 8.6f, 2.2) + (float) Math.pow(Math.abs(j - 9) / 9.4f, 2.2) : 2;
			float d = Math.min(up, low);
			if (d > 1) {
				return 0;
			}
			if (d > 0.72f) {
				return (d > 0.82f && (i + j) % 5 == 0 && fill.length > 2 ? alpha | fill[2] : 0xFF000000 | edge);
			}
			float a = (float) Math.atan2(j - 17, i + 1);
			if (Math.abs((a * 5.2f + 20) % 1 - 0.5f) > 0.44f) {
				return 0xFF000000 | edge;
			}
			return alpha | Mesh.mixOf(fill[1], fill[0], Math.round(Math.min(1, d * 1.5f) * 4) / 4f);
		};
	}

	private static void backWings(Adder to) {
		Slot b = Slot.BACK;
		to.add(b, "angel_wings", "Ali d'Angelo", "Angel Wings", LEGENDARY, m -> wings(m, -3.5f, 26, 14, 0.35f, 0.55f, 0.9f, 32, 32, 17, feathers(false, 0xFFFFFF, 0xFFFFFF, 0xEEF3FB, 0xDCE5F2, 0xC8D4E6)));
		to.add(b, "rose_wings", "Ali di Petalo", "Petal Wings", COMMON, m -> wings(m, -3.5f, 26, 14, 0.35f, 0.55f, 0.9f, 32, 32, 17, feathers(false, 0xFFF4F8, 0xFFE4EE, 0xFFC8DC, 0xF7A0C2, 0xE87AA8)));
		to.add(b, "raven_wings", "Ali di Corvo", "Raven Wings", COMMON, m -> wings(m, -3.5f, 26, 16, 0.4f, 0.55f, 0.9f, 32, 32, 17, feathers(false, 0x3A3A4A, 0x30303E, 0x262632, 0x1E1E2A, 0x3A2E5A)));
		to.add(b, "demon_wings", "Ali da Demone", "Demon Wings", LEGENDARY, m -> wings(m, -3.5f, 28, 16, 0.4f, 0.55f, 0.7f, 34, 32, 16, membrane(0x2A1218, 0xE8DCC8, leather(0x3A0E16, 0xC8202E))));
		to.add(b, "shadow_wings", "Ali d'Ombra", "Shadow Wings", COMMON, m -> wings(m, -3.5f, 28, 16, 0.4f, 0.55f, 0.7f, 34, 32, 16, membrane(0x1A1A20, 0x6A6A78, leather(0x202028, 0x3C3C48))));
		to.add(b, "dragon_wings", "Ali di Drago", "Dragon Wings", MYTHIC, m -> wings(m, -3.5f, 26, 18, 0.45f, 0.62f, 0.8f, 34, 32, 16, membrane(0x0E5A3A, 0x7AFFB8, (i, j) -> 0xFF000000 | Mesh.shadeOf(Mesh.mixOf(0x0E4A34, 0x3CD88A, Math.round(Math.clamp((28 - j) / 26f, 0, 1) * 5) / 5f), (i + j % 4 / 2 * 2) % 4 == 0 ? 0.8f : 1))));
		to.add(b, "galaxy_wings", "Ali Galattiche", "Galaxy Wings", COMMON, m -> wings(m, -3.5f, 28, 14, 0.35f, 0.55f, 0.6f, 34, 32, 16, membrane(0x1A1230, 0xC8A0FF, galaxy(0x140E2A, 0x6A2FC0))));
		to.add(b, "butterfly_wings", "Ali di Farfalla", "Butterfly Wings", EPIC, m -> wings(m, -4, 28, 24, 0.55f, 0.55f, 0.5f, 24, 36, 17, insect(0x2A1636, false, true, 0xE8489A, 0xFFD06A, 0xFFFFFF)));
		to.add(b, "monarch_wings", "Ali di Monarca", "Monarch Wings", COMMON, m -> wings(m, -4, 28, 24, 0.55f, 0.55f, 0.5f, 24, 36, 17, insect(0x241610, false, true, 0xF27A1E, 0xFFC24A, 0xFFF4E0)));
		to.add(b, "fairy_wings", "Ali di Fata", "Fairy Wings", EPIC, m -> {
			wings(m, -4, 28, 18, 0.8f, 0.5f, 0.4f, 24, 36, 17, insect(0x5AC8A0, true, true, 0xB8F8DC, 0xE8FFF6, 0xFFFFFF));
			for (int i = 0; i < 6; i++) {
				int k = i;
				m.bone((mat, t) -> {
					float w = (t * 0.35f + k / 6f) % 1;
					mat.translate((k - 2.5f) * 3.6f, 3 - w * 14, -5 - k % 2 * 2).rotateY(t * 2).scale((float) Math.sin(w * Math.PI) + 0.001f);
				});
				m.glow(0xE8FFF6).cube(-0.4f, -0.4f, -0.4f, 0.8f, 0.8f, 0.8f, 0.8f).end();
			}
		});
		to.add(b, "bee_wings", "Ali da Ape", "Bee Wings", RARE, m -> wings(m, -4, 30, 16, 5, 0.42f, 0.4f, 24, 36, 17, insect(0x9AB4CC, false, true, 0xD4E8F8, 0xFFFFFF)));
		to.add(b, "ice_wings", "Ali di Ghiaccio Eterno", "Eternal Ice Wings", MYTHIC, m -> {
			float[][] shards = {{62, 20}, {44, 24}, {27, 26}, {10, 24}, {-8, 20}, {-26, 16}, {-46, 12}};
			wings(m, -3.5f, 26, 12, 0.35f, 0.55f, 0.8f, 30, 36, 14, (i, j) -> {
				for (int k = 0; k < shards.length; k++) {
					double a = Math.toRadians(shards[k][0]);
					float along = (float) (i * Math.cos(a) + (j - 14) * Math.sin(a));
					float side = (float) (-i * Math.sin(a) + (j - 14) * Math.cos(a));
					float u = along / shards[k][1];
					float w = u < 0.6f ? 0.5f + u * 2.4f : 1.94f * (1 - u) / 0.4f;
					if (u >= 0 && u <= 1 && Math.abs(side) < w) {
						return GLOW | (side > w * 0.35f ? 0xF0FCFF : side < -w * 0.35f ? 0x5AB4E8 : 0xA6E6FF);
					}
				}
				return 0;
			});
		});
		to.add(b, "phoenix_wings", "Ali della Fenice", "Phoenix Wings", MYTHIC, m -> {
			wings(m, -3.5f, 24, 18, 0.45f, 0.58f, 0.9f, 32, 32, 17, feathers(true, 0xFFF0A8, 0xFFD84A, 0xFF9A2E, 0xF2601E, 0xC82A1E));
			for (int i = 0; i < 10; i++) {
				int k = i;
				m.bone((mat, t) -> {
					float w = (t * 0.6f + k * 0.37f) % 1;
					mat.translate((k - 4.5f) * 3.2f, -8 + w * 16, -5 - k % 3).rotateY(t * 3 + k).scale(1.2f * (1 - w) + 0.001f);
				});
				m.glow(i % 2 == 0 ? 0xFFD84A : 0xFF7A1E).cube(-0.5f, -0.5f, -0.5f, 1, 1, 1).end();
			}
		});
		to.add(b, "mech_wings", "Ali Meccaniche", "Mech Wings", LEGENDARY, m -> {
			m.c(0x59627A).block(0, -7, -3, 4.4f, 5, 1.8f).glow(0x2BE8FF).cube(-1, -5.4f, -4.2f, 2, 2, 0.5f);
			m.mirrored(() -> {
				m.joint(1.8f, -4, -3, t -> a(0, 22 + 6 * s(t, 0.3f, 0), 0));
				m.c(0x8793A5).push().at(1.8f, -4, -3).rot(0, 0, 34).cube(0, -0.8f, -0.8f, 7, 1.6f, 1.6f).c(0x59627A).cube(6, -1.2f, -1.2f, 2.4f, 2.4f, 2.4f).pop();
				for (int i = 0; i < 6; i++) {
					int k = i;
					// le lame si aprono a ventaglio
					m.joint(8, 0, -3, t -> a(0, 0, (k - 2) * (4 + 4 * s(t, 0.3f, 0))));
					m.push().at(8, 0.3f, -3 - i * 0.15f).rot(0, 0, 20 - i * 24).c(i % 2 == 0 ? 0xB9C3D1 : 0x8793A5).cube(0, -0.9f, -0.3f, 9 - i * 0.7f, 1.8f, 0.6f).cube(9 - i * 0.7f, -0.5f, -0.3f, 1.4f, 1, 0.6f).glow(0x2BE8FF).cube(1.5f, -0.25f, -0.5f, 7 - i * 0.7f, 0.5f, 1, 0.5f).pop().end();
				}
				m.end();
			});
		});
	}

	// ------------------------------------------------------------------ mantelli

	/** Disegno di un mantello di 20x32 pixel; la riga 0 è in basso. */
	private static void cape(Mesh m, int back, Mesh.Sprite art) {
		int parts = 8;
		float px = 0.5f;
		for (int i = 0; i < parts; i++) {
			int k = i;
			float y = -i * 2;
			// appeso al bordo della schiena (z -2), senza spazio in mezzo; in cammino si alza dall'attaccatura
			m.joint(0, y, -2, t -> k == 0 ? a(7 + 2.5f * s(t, 0.35f, 0) + CapeSway.lean, 0, CapeSway.side) : a(1.2f + 2.6f * s(t, 0.35f, -k * 0.09f), 0, 0));
			m.sprite(-5, y - 2, -2.25f, px, 0.5f, 20, 4, (x, j) -> x < 0 || x > 19 || j < 0 || j > 3 ? back : art.at(19 - x, 28 - k * 4 + j));
		}
		for (int i = 0; i < parts; i++) {
			m.end();
		}
	}

	private static boolean in(String[] rows, int x, int y, int px, int py) {
		int r = rows.length - 1 - (y - py);
		return r >= 0 && r < rows.length && x >= px && x < px + rows[r].length() && rows[r].charAt(x - px) != '.';
	}

	private static final String[] FLAKE = {"....ff....", "..f.ff.f..", "...ffff...", "f...ff...f", "ffffffffff", "f...ff...f", "...ffff...", "..f.ff.f..", "....ff...."};
	private static final String[] CROWN = {"c....c....c", "cc..ccc..cc", "ccccccccccc", "ccccccccccc", ".ccccccccc.", "...........", ".ccccccccc."};
	private static final String[] CLOVER = {"..ww...ww..", ".wwww.wwww.", ".wwwwwwwww.", "..wwwwwww..", "....www....", "..wwwwwww..", ".wwwwwwwww.", ".wwww.wwww.", "..ww.w.ww..", ".....w.....", "......w...."};

	private static void capes(Adder to) {
		Slot b = Slot.BACK;
		to.add(b, "red_cape", "Mantello Rosso", "Red Cape", COMMON, m -> cape(m, 0xFF8E1B26, (x, y) -> 0xFF000000 | (y < 2 || x == 0 || x == 19 ? 0x8E1B26 : x % 5 == 2 ? 0xB02832 : 0xC62F38)));
		to.add(b, "santa_cape", "Mantello Natalizio", "Christmas Cape", RARE, m -> {
			cape(m, 0xFF9E2029, (x, y) -> 0xFF000000 | (y < 3 ? WHITE : in(FLAKE, x, y, 5, 13) ? WHITE : x % 5 == 2 ? 0xC02A32 : RED));
			m.c(WHITE, Material.FUR).cube(-5.4f, -1, -3.2f, 10.8f, 2, 1.6f).mirrored(() -> m.cube(4, -0.6f, -2, 1.4f, 1.4f, 4.4f));
			m.c(GOLD).mirrored(() -> m.cube(3.6f, -1.4f, 2, 1.4f, 1.4f, 0.6f));
		});
		to.add(b, "royal_cape", "Mantello Reale", "Royal Cape", EPIC, m -> {
			Mesh.Paint ermine = (x, y, z) -> noise((int) Math.floor(x) * 3, (int) Math.floor(z) + (int) Math.floor(y) * 5) > 0.82f ? BLACK : -1;
			cape(m, 0xFF3A1878, (x, y) -> 0xFF000000 | (y < 3 ? (x % 5 == 2 && y == 1 ? BLACK : WHITE) : in(CROWN, x, y, 4, 13) ? GOLD : x == 1 || x == 18 ? GOLD : x % 5 == 2 ? 0x4A2492 : 0x5A2CB0));
			m.paint(ermine).c(WHITE).cube(-5.6f, -1.6f, -3.4f, 11.2f, 2.6f, 1.8f).mirrored(() -> m.cube(4, -1, -2, 1.8f, 2, 4.6f)).paint(null).c(GOLD).mirrored(() -> m.cube(3.6f, -1.6f, 2, 1.6f, 1.6f, 0.8f)).cube(-3.6f, -1.6f, 2.2f, 7.2f, 0.6f, 0.4f, 0.6f);
		});
		to.add(b, "sunset_cape", "Mantello del Tramonto", "Sunset Cape", COMMON, m -> cape(m, 0xFF2A2348, (x, y) -> {
			int ridge = 9 + Math.round(3 * (float) Math.abs(Math.sin(x * 0.42 + 0.6)) + 2 * (float) Math.sin(x * 0.9));
			int near = 5 + Math.round(2 * (float) Math.sin(x * 0.5 + 2));
			if (y < near) {
				return 0xFF1E1838;
			}
			if (y < ridge) {
				return 0xFF000000 | (y > ridge - 2 ? 0x6A3A6E : 0x4A2A58);
			}
			if (Math.hypot(x - 12.5, y - 18.5) < 4.6) {
				return 0xFF000000 | (y % 3 == 0 && y < 18 ? 0xFF8A4A : 0xFFE07A);
			}
			int[] sky = {0xFF9A4A, 0xF77A5A, 0xE0587A, 0xA84890, 0x6A3C8E, 0x402E70};
			return 0xFF000000 | sky[Math.min(5, (y - 9) / 4)];
		}));
		to.add(b, "blossom_cape", "Mantello dei Ciliegi", "Blossom Cape", COMMON, m -> cape(m, 0xFFB8D4E8, (x, y) -> {
			float branch = 25 - x * 0.55f + 1.4f * (float) Math.sin(x * 0.6);
			float twig = 13 + (x - 9) * 0.7f;
			boolean wood = Math.abs(y - branch) < (x < 8 ? 1.1f : 0.7f) && x < 17 || x > 8 && x < 17 && Math.abs(y - twig) < 0.6f;
			float n = noise(x * 7, y);
			boolean near = Math.abs(y - branch) < 3.4f && x > 2 || x > 9 && Math.abs(y - twig) < 2.6f;
			if (near && n > 0.62f) {
				return 0xFF000000 | (n > 0.9f ? 0xFFFFFF : n > 0.76f ? 0xFF9AC0 : 0xF0709E);
			}
			if (wood) {
				return 0xFF4A3028;
			}
			if (n > 0.975f) {
				return 0xFFFFB0CC;
			}
			return 0xFF000000 | (y < 5 ? 0x9AC0DC : y < 12 ? 0xB8D8EC : y < 20 ? 0xD4E8F4 : 0xECF4FA);
		}));
		to.add(b, "night_cape", "Mantello della Notte", "Night Forest Cape", COMMON, m -> cape(m, 0xFF0A0E1C, (x, y) -> {
			double moon = Math.hypot(x - 14, y - 25);
			if (moon < 3.6 && Math.hypot(x - 15.6, y - 26) > 3) {
				return GLOW | 0xF4F0D0;
			}
			int tree = 0;
			for (int k = 0; k < 4; k++) {
				int cx = 2 + k * 5;
				int top = new int[] {16, 12, 18, 13}[k];
				if (y < top && Math.abs(x - cx) <= (top - y) % 5 * 0.55f + (top - y) * 0.12f) {
					tree = 1;
				}
			}
			if (tree == 1 || y < 2) {
				return 0xFF0C1420;
			}
			return noise(x * 3, y) > 0.965f && y > 14 ? GLOW | 0xFFFFFF : 0xFF000000 | (y < 10 ? 0x2E4A6A : y < 18 ? 0x1E3454 : 0x14223E);
		}));
		to.add(b, "galaxy_cape", "Mantello Galattico", "Galaxy Cape", COMMON, m -> cape(m, 0xFF140E2A, (x, y) -> galaxy(0x120C28, 0x7A2FB8).applyAsInt(x + 3, y + (int) (4 * Math.sin(x * 0.3)))));
		to.add(b, "clover_cape", "Mantello Portafortuna", "Lucky Clover Cape", COMMON, m -> cape(m, 0xFF101412, (x, y) -> 0xFF000000 | (in(CLOVER, x, y, 4, 12) ? 0x3CC86A : x == 0 || x == 19 || y == 0 ? 0x2A7A46 : (x + y) % 7 == 0 ? 0x1E2622 : 0x161B19)));
	}

	// ------------------------------------------------------------------ zaini e oggetti

	private static void sword(Mesh m, int blade, int grip) {
		m.c(blade, Material.METAL).cube(-1, -13, -0.4f, 1, 13, 0.8f).c(Mesh.mixOf(blade, 0xFFFFFF, 0.5f), Material.METAL).cube(0, -13, -0.4f, 1, 13, 0.8f).c(blade).cube(-0.5f, -14.2f, -0.4f, 1, 1.2f, 0.8f);
		m.c(GOLD).cube(-2.5f, 0, -0.8f, 5, 1, 1.6f).c(grip).cube(-0.5f, 1, -0.5f, 1, 3.2f, 1).c(0xE8324F, Material.GLOSS).cube(-0.8f, 4, -0.8f, 1.6f, 1.6f, 1.6f, 0.8f);
	}

	private static void gear(Adder to) {
		Slot b = Slot.BACK;
		to.add(b, "backpack", "Zainetto", "Backpack", COMMON, m -> {
			m.c(0x3C6FC8).cube(-4, -10.5f, -6.4f, 8, 9, 4.4f).cube(-3, -1.5f, -5.8f, 6, 1, 3.4f).c(0x2A5298).cube(-3, -10, -8, 6, 4.4f, 1.8f).c(0x2A5298).cube(-4.2f, -4, -6.6f, 8.4f, 1, 4.6f).c(GOLD).cube(-0.5f, -6.4f, -8.2f, 1, 1.4f, 0.4f, 0.5f);
			m.art(0, -8, -8.2f, 0.35f, 0.3f, "w", new int[] {0xFFE27A}, STAR).c(0x2A5298).mirrored(() -> m.cube(2.2f, -8, 2, 1.2f, 8.4f, 0.5f).cube(2.2f, 0, -2.4f, 1.2f, 0.5f, 4.8f));
		});
		to.add(b, "santa_sack", "Sacco dei Regali", "Santa Sack", RARE, m -> {
			m.c(0x8E5A34).cube(-5, -12, -9, 10, 8, 7).cube(-4, -4, -8, 8, 2, 5).c(0x6E4426).cube(-3, -2, -7.4f, 6, 1, 4).c(GOLD).cube(-3.2f, -2.4f, -7.6f, 6.4f, 0.7f, 4.4f);
			m.art(0, -8, -9.2f, 0.5f, 0.4f, "f", new int[] {WHITE}, FLAKE);
			m.bone((mat, t) -> mat.translate(0, 0.4f * s(t, 0.6f, 0), 0));
			m.c(0x8E5A34).cube(-3.6f, -1.2f, -7.8f, 7.2f, 1, 4.8f).c(RED).cube(-2.8f, -0.8f, -7, 3, 3, 3).c(GOLD).cube(-1.6f, -0.7f, -7.1f, 0.7f, 3.1f, 3.2f).c(GREEN).cube(0.6f, -0.8f, -6, 2.4f, 2.2f, 2.4f).c(WHITE).cube(1, 1, -7, 0.8f, 3, 0.8f, 0.8f).c(RED).cube(1, 3.6f, -7, 2.2f, 0.8f, 0.8f, 0.8f).end();
		});
		to.add(b, "gift_backpack", "Zaino Regalo", "Gift Backpack", RARE, m -> gift(m, 0, -10, -6.6f, 8, 7, 0x2F8F56, RED));
		to.add(b, "jetpack", "Jetpack", "Jetpack", EPIC, m -> {
			m.c(0x59627A).cube(-1.4f, -8, -4.4f, 2.8f, 5, 2);
			m.mirrored(() -> {
				m.c(0xE4E9F2).cube(1, -10, -6.4f, 4, 8, 4).c(RED).cube(1, -8.6f, -6.5f, 4.1f, 1, 4.2f).cube(1, -4.4f, -6.5f, 4.1f, 1, 4.2f).cube(1.5f, -2, -5.9f, 3, 1.6f, 3).cube(2.3f, -0.4f, -5.1f, 1.4f, 1.2f, 1.4f).cube(5, -10.4f, -5, 1.4f, 3.4f, 1.4f).c(0x59627A).cube(1.6f, -11, -5.8f, 2.8f, 1, 2.8f);
				for (int i = 0; i < 3; i++) {
					int k = i;
					m.grow(3, -11, -4.4f, t -> a(1, 0.75f + 0.45f * s(t, 4, k * 0.3f), 1));
					float w = 2.6f - i * 0.8f;
					m.glow(i == 0 ? 0xF2601E : i == 1 ? 0xFFB02E : 0xFFF4B8).cube(3 - w / 2, -15.4f + i * 1.2f, -4.4f - w / 2, w, 4.4f - i * 1.2f, w).end();
				}
			});
		});
		to.add(b, "katana", "Katana", "Katana", RARE, m -> m.push().at(4.4f, 1.6f, -3).rot(0, 0, -38).c(0x1E2230).cube(-0.8f, -15, -0.6f, 1.6f, 14.5f, 1.2f).c(GOLD).cube(-1.4f, -0.6f, -1.1f, 2.8f, 0.7f, 2.2f).cube(-0.9f, -15.4f, -0.7f, 1.8f, 0.8f, 1.4f).paint((x, y, z) -> Math.floorMod((int) Math.floor(y * 2), 3) == 0 ? 0xF2E8E0 : -1).c(0xB8242E).cube(-0.6f, 0, -0.5f, 1.2f, 5, 1, 0.5f).paint(null).c(0xB8242E).cube(-1.2f, -4.4f, -1, 2.4f, 0.8f, 2).cube(0.8f, -8, -0.9f, 0.7f, 3.8f, 0.6f, 0.7f).pop());
		to.add(b, "twin_swords", "Spade Gemelle", "Twin Swords", EPIC, m -> {
			int[] n = {0};
			m.mirrored(() -> {
			m.push().at(4.6f, 1.2f, -3.2f - 0.9f * n[0]++).rot(0, 0, -36);
			sword(m, 0x8CD8E8, 0x5A3A26);
			m.pop();
			});
		});
		to.add(b, "round_shield", "Scudo Rotondo", "Round Shield", RARE, m -> {
			m.art(0, -6, -3, 0.75f, 1, "gwdm", new int[] {0x9AA5B5, 0x9A6336, 0x7A4A2B, GOLD}, "....ggmggmgg....", "..mgwdwwdwwdgm..", ".gwwdwwdwwdwwdg.", ".gwwdwwdwwdwwdg.", "gwdwwdwwdwwdwwdg", "mwdwwdggggdwwdwm", "gwdwwgggggggwdwg", "gwdwwgggmgggwdwg", "gwdwwgggmgggwdwg", "gwdwwgggggggwdwg", "mwdwwdggggdwwdwm", "gwdwwdwwdwwdwwdg", ".gwwdwwdwwdwwdg.", ".gwwdwwdwwdwwdg.", "..mgwdwwdwwdgm..", "....ggmggmgg....");
			m.c(GREY).cube(-1.6f, -7.6f, -4.6f, 3.2f, 3.2f, 1.4f);
		});
		to.add(b, "guitar", "Chitarra", "Guitar", RARE, m -> m.push().at(-1, -7, -3.2f).rot(0, 180, -32).art(0, 4, 0, 0.6f, 1.4f, "bokwn", new int[] {0xD07A2E, 0x8A4A1E, 0x2A1A12, 0xF4F0E4, 0x4A2C1A}, "......nnn......", ".....wnnnw.....", "......nnn......", ".....wnnnw.....", "......nkn......", "......nkn......", "......nwn......", "......nkn......", "......nkn......", "......nwn......", "......nkn......", "......nkn......", "......nwn......", "......nkn......", "......nkn......", "....oonknoo....", "...obbnknbbo...", "..obbbnknbbbo..", "..obbbnknbbbo..", "..obbbbkbbbbo..", "...obbkkkbbo...", "...obkkkkkbo...", "..obbkkkkkbbo..", ".obbbbkkkbbbbo.", "obbbbbbbbbbbbbo", "obbbbbbbbbbbbbo", "obbbnnnnnnnbbbo", "obbbbwwwwwbbbbo", ".obbbbbbbbbbbo.", "..obbbbbbbbbo..", "...ooooooooo...").pop());
		to.add(b, "turtle_shell", "Guscio di Tartaruga", "Turtle Shell", COMMON, m -> {
			Mesh.Paint p = (x, y, z) -> Math.floorMod((int) Math.floor(x + 20) + (Math.floorMod((int) Math.floor(y + 40), 8) < 4 ? 0 : 2), 4) == 0 || Math.floorMod((int) Math.floor(y + 40), 4) == 0 ? 0x226A38 : -1;
			m.c(0xE4D08A).cube(-5, -11.5f, -3.4f, 10, 11, 1.4f).paint(p).c(0x3C9A52).cube(-4.5f, -11, -5, 9, 10, 1.8f).cube(-3.5f, -10, -6.4f, 7, 8, 1.6f).cube(-2, -8, -7.2f, 4, 4, 1).paint(null);
		});
		to.add(b, "quiver", "Faretra", "Quiver", COMMON, m -> {
			m.push().at(2, -5, -4.2f).rot(0, 0, -28).c(0x7A4A2B).cube(-1.8f, -7, -1.8f, 3.6f, 11, 3.6f).c(GOLD).cube(-2, 3, -2, 4, 1, 4).cube(-2, -7.4f, -2, 4, 1, 4).c(0x5A3420).cube(-2, -2, -2, 4, 0.8f, 4);
			int[] c = {RED, WHITE, 0x3C82F0};
			for (int i = 0; i < 3; i++) {
				m.c(0xC8A070).cube(-1.2f + i, 4, -0.8f + i % 2, 0.4f, 2.6f, 0.4f, 0.5f).c(c[i]).cube(-1.6f + i, 5.4f, -0.8f + i % 2, 1.2f, 2, 0.4f, 0.4f);
			}
			m.pop();
		});
		to.add(b, "surfboard", "Tavola da Surf", "Surfboard", RARE, m -> m.push().at(0, -4, -3.2f).rot(0, 0, 12).sprite(-3, -12, 0, 0.75f, 1, 8, 32, (i, j) -> {
			float w = j < 4 ? 2 + j * 0.5f : j > 22 ? 4 - (j - 22) * 0.36f : 4;
			if (Math.abs(i - 3.5f) > w) {
				return 0;
			}
			return 0xFF000000 | (Math.abs(i - 3.5f) < 1 ? WHITE : j % 12 == 4 || j % 12 == 5 ? 0xFFD84A : Math.abs(i - 3.5f) > w - 1 ? 0x1E8A98 : 0x2CB4C4);
		}).pop());
		to.add(b, "snowboard", "Snowboard", "Snowboard", RARE, m -> m.push().at(0, -4, -3.2f).rot(0, 0, -16).sprite(-3, -12, 0, 0.75f, 0.9f, 8, 32, (i, j) -> {
			if ((j == 0 || j == 31) && (i < 2 || i > 5) || (j == 1 || j == 30) && (i == 0 || i == 7)) {
				return 0;
			}
			return 0xFF000000 | (j > 13 && j < 18 ? 0xE85A8C : (i + j) % 8 == 0 || (i - j + 64) % 8 == 0 ? 0x9A6AF0 : 0x6A3DD0);
		}).c(BLACK).cube(-2.6f, -5, -1.2f, 5.2f, 1.6f, 0.8f).cube(-2.6f, 4, -1.2f, 5.2f, 1.6f, 0.8f).pop());
		to.add(b, "candy_cane", "Bastoncino di Zucchero", "Candy Cane", COMMON, m -> m.push().at(1, -5, -3.2f).rot(0, 0, 24).paint((x, y, z) -> Math.floorMod((int) Math.floor(x + y + 60), 4) < 2 ? RED : -1).c(WHITE).cube(-1, -8, -1, 2, 14, 2).cube(0, 6, -1, 5, 2, 2).cube(4, 3, -1, 2, 4, 2).paint(null).c(GREEN).cube(-1.6f, 0, -1.4f, 3.2f, 1.4f, 2.8f).push().at(0, 0.7f, -1.6f).rot(0, 0, 20).cube(0, -0.8f, -0.6f, 3, 1.8f, 0.8f).pop().push().at(0, 0.7f, -1.6f).rot(0, 0, -20).cube(-3, -0.8f, -0.6f, 3, 1.8f, 0.8f).pop().pop());
		to.add(b, "teddy_bear", "Orsetto", "Teddy Bear", COMMON, m -> {
			// abbracciato alla schiena, guarda indietro
			m.push().at(0, -10, -4.6f).rot(0, 180, 0).c(0xB07A48, Material.FUR).block(0, 0, 0, 6, 5.5f, 4).c(0xE8C89A).cube(-2, 0.6f, 1.8f, 4, 4, 0.5f).mirrored(() -> m.c(0xB07A48, Material.FUR).cube(1, -0.6f, 0.6f, 2.4f, 2.4f, 3.6f).c(0xE8C89A).cube(1.4f, -0.2f, 4, 1.6f, 1.6f, 0.4f, 0.8f));
			m.mirrored(() -> {
				m.joint(3, 4.6f, 0, t -> a(0, 0, 18 + 12 * s(t, 0.5f, 0)));
				m.c(0xB07A48, Material.FUR).cube(2.8f, 3, -1, 3.6f, 2, 2).end();
			});
			m.joint(0, 5.5f, 0, t -> a(0, 10 * s(t, 0.2f, 0), 5 * s(t, 0.35f, 0)));
			m.c(0xB07A48, Material.FUR).block(0, 5.5f, 0.2f, 6.6f, 5.4f, 5).mirrored(() -> m.c(0xB07A48, Material.FUR).cube(2, 10, -0.6f, 2.2f, 2.2f, 1.4f).c(0xE8C89A).cube(2.5f, 10.3f, 0.6f, 1.2f, 1.2f, 0.4f, 0.6f).c(BLACK).cube(1.2f, 8.2f, 2.6f, 1, 1.2f, 0.4f, 0.6f)).c(0xE8C89A).cube(-1.4f, 6, 2.6f, 2.8f, 2, 1).c(BLACK).cube(-0.6f, 7.2f, 3.4f, 1.2f, 0.8f, 0.4f, 0.6f).end();
			m.c(RED).cube(-0.7f, 4.6f, 2.2f, 1.4f, 1.4f, 0.8f, 0.7f).mirrored(() -> m.cube(0.7f, 4.4f, 2.2f, 1.6f, 1.8f, 0.6f, 0.6f)).pop();
		});
		to.add(b, "devil_tail", "Coda da Diavoletto", "Devil Tail", COMMON, m -> {
			for (int i = 0; i < 6; i++) {
				int k = i;
				float y = -11 - i * 0.2f;
				float z = -2 - i * 1.9f;
				m.joint(0, y, z, t -> a((k < 3 ? -24 : 26) + 4 * s(t, 0.45f, -k * 0.1f), 9 * s(t, 0.4f, -k * 0.12f), 0));
				m.c(0x2A1A22).cube(-0.7f, y - 0.7f, z - 2.2f, 1.4f, 1.4f, 2.5f);
			}
			m.c(0xC8323E).cube(-0.5f, -14, -15.4f, 1, 4, 1.4f).cube(-0.5f, -13.2f, -16.8f, 1, 2.4f, 1.4f).cube(-0.5f, -12.5f, -18, 1, 1, 1.2f);
			for (int i = 0; i < 6; i++) {
				m.end();
			}
		});
	}

	static void register(Adder to) {
		hats(to);
		faces(to);
		backWings(to);
		gear(to);
		capes(to);
	}
}
