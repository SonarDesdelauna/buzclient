package dev.buzclient.cosmetic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class CollectionTest {
	@Test
	void hundredCosmeticsAndHundredEmotes() {
		assertTrue(Cosmetics.all().size() >= 100);
		assertEquals(111, Emotes.all().size());
		Set<String> ids = new HashSet<>();
		if (System.getenv("BUZ_SHEET") != null) {
			Cosmetics.all().stream().sorted(java.util.Comparator.comparingInt(c -> -c.mesh().quadCount())).limit(14).forEach(c -> System.out.println("QUADS " + c.id() + " " + c.mesh().quadCount() + " parti " + c.mesh().parts().size()));
		}
		Set<String> names = new HashSet<>();
		Cosmetics.all().forEach(c -> {
			assertTrue(ids.add(c.id()), c.id());
			assertTrue(names.add(c.italian()), c.italian());
			assertTrue(c.mesh().quadCount() > 0 && c.mesh().quadCount() < 40000, c.id() + " " + c.mesh().quadCount());
		});
		Emotes.all().forEach(e -> {
			assertTrue(ids.add("emote:" + e.id()), e.id());
			assertTrue(names.add("emote:" + e.italian()), e.italian());
		});
		for (Rarity r : Rarity.values()) {
			assertTrue(Cosmetics.all().stream().anyMatch(c -> c.rarity() == r));
			assertTrue(Emotes.all().stream().anyMatch(e -> e.rarity() == r));
		}
	}

	@Test
	void posesAreFiniteAndTouchTheGround() {
		Pose pose = new Pose();
		for (Emote e : Emotes.all()) {
			for (float t = 0; t < 12; t += 0.05f) {
				pose.solve(e, t);
				for (int i = 0; i < Pose.PARTS; i++) {
					for (int k = 0; k < 3; k++) {
						assertTrue(Float.isFinite(pose.pos[i][k]) && Float.isFinite(pose.rot[i][k]), e.id());
					}
				}
			}
		}
	}

	/** Con BUZ_SHEET=cartella salva le icone di tutta la collezione, per guardarle. */
	@Test
	void contactSheet() throws Exception {
		String dir = System.getenv("BUZ_SHEET");
		if (dir == null) {
			return;
		}
		sheet(new ArrayList<>(Cosmetics.all()), new File(dir, "cosmetics.png"));
		sheet(new ArrayList<>(Emotes.all()), new File(dir, "emotes.png"));
		String[] pets = {"baby_dragon", "orange_cat", "panda", "phoenix_chick", "owl", "penguin", "angel_wings", "butterfly_wings"};
		BufferedImage strip = new BufferedImage(1440, pets.length * 144, BufferedImage.TYPE_INT_RGB);
		for (int i = 0; i < pets.length; i++) {
			for (int f = 0; f < 10; f++) {
				draw(strip, MeshRaster.icon(Cosmetics.get(pets[i]), f * 0.52f + 0.4f, 144), 144, f, i, 0x343C50);
			}
		}
		ImageIO.write(strip, "png", new File(dir, "motion.png"));
		// ogni balletto in 8 fotogrammi, due balletti per riga
		List<Emote> all = new ArrayList<>(Emotes.all());
		int s = 96;
		for (int page = 0; page * 26 < all.size(); page++) {
			BufferedImage img = new BufferedImage(16 * s, 13 * s, BufferedImage.TYPE_INT_RGB);
			for (int i = page * 26; i < Math.min(all.size(), page * 26 + 26); i++) {
				int at = i - page * 26;
				for (int f = 0; f < 8; f++) {
					float beats = all.get(i).bpm() / 12;
					draw(img, MeshRaster.frame(all.get(i), (f + 0.45f) * 60 / all.get(i).bpm() * (beats > 8.5f || beats < 7 ? beats / 8 : 1), s), s, at % 2 * 8 + f, at / 2, at % 2 == at / 2 % 2 ? 0x2A3040 : 0x343C50);
				}
			}
			ImageIO.write(img, "png", new File(dir, "dances" + page + ".png"));
		}
	}

	/** Con BUZ_FOCUS=cartella;id1,id2 salva quei cosmetici grandi in 4 istanti (emote:id per i balletti). */
	@Test
	void focus() throws Exception {
		String env = System.getenv("BUZ_FOCUS");
		if (env == null) {
			return;
		}
		String[] parts = env.split(";");
		String[] ids = parts[1].split(",");
		int s = 256;
		BufferedImage img = new BufferedImage(4 * s, ids.length * s, BufferedImage.TYPE_INT_RGB);
		for (int i = 0; i < ids.length; i++) {
			for (int f = 0; f < 4; f++) {
				int[] px;
				String id = ids[i];
				if (id.startsWith("emote:")) {
					Emote e = Emotes.all().stream().filter(x -> x.id().equals(id.substring(6))).findFirst().orElseThrow();
					px = MeshRaster.frame(e, (f + 0.45f) * 60 / e.bpm() * 2, s);
				} else {
					px = MeshRaster.icon(Cosmetics.get(ids[i]), f * 0.7f + 0.4f, s);
				}
				draw(img, px, s, f, i, (i + f) % 2 == 0 ? 0x2A3040 : 0x343C50);
			}
		}
		ImageIO.write(img, "png", new File(parts[0], "focus.png"));
	}

	private static void draw(BufferedImage img, int[] px, int s, int x, int y, int bg) {
		for (int k = 0; k < px.length; k++) {
			int a = px[k] >>> 24;
			int out = 0;
			for (int c = 0; c < 24; c += 8) {
				out |= ((px[k] >> c & 255) * a + (bg >> c & 255) * (255 - a)) / 255 << c;
			}
			img.setRGB(x * s + k % s, y * s + k / s, out);
		}
	}

	private static void sheet(List<? extends Collectible> items, File file) throws Exception {
		int s = 128;
		int cols = 12;
		BufferedImage img = new BufferedImage(cols * s, (items.size() + cols - 1) / cols * s, BufferedImage.TYPE_INT_RGB);
		for (int i = 0; i < items.size(); i++) {
			int[] px = MeshRaster.icon(items.get(i), s);
			draw(img, px, s, i % cols, i / cols, (i / cols + i % cols) % 2 == 0 ? 0x2A3040 : 0x343C50);
		}
		ImageIO.write(img, "png", file);
	}
}
