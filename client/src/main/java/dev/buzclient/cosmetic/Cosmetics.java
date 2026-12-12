package dev.buzclient.cosmetic;

import static dev.buzclient.cosmetic.Rarity.COMMON;
import static dev.buzclient.cosmetic.Rarity.EPIC;
import static dev.buzclient.cosmetic.Rarity.LEGENDARY;
import static dev.buzclient.cosmetic.Rarity.MYTHIC;
import static dev.buzclient.cosmetic.Rarity.RARE;

import dev.buzclient.cosmetic.Cosmetic.Slot;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** I cosmetici di BuzClient: modelli originali costruiti da codice. */
public final class Cosmetics {
	private static final Map<String, Cosmetic> ALL = new LinkedHashMap<>();

	private static final int RED = 0xD8323A;
	private static final int WHITE = 0xF4F7FC;
	private static final int GOLD = 0xFFC63C;
	private static final int GREEN = 0x2E9E5B;
	private static final int ICE = 0xA6E6FF;

	/** Materiale di base di ogni modello; quelli non elencati sono lisci. */
	private static final Map<Material, List<String>> MATERIALS = Map.ofEntries(
			Map.entry(Material.VELVET, List.of("santa_hat", "elf_hat", "wizard_hat", "witch_hat", "santa_cape", "red_cape", "royal_cape", "santa_sack", "pirate_hat")),
			Map.entry(Material.KNIT, List.of("beanie")),
			Map.entry(Material.CLOTH, List.of("cap", "chef_hat", "graduation_cap", "backpack", "ninja_mask", "eyepatch", "propeller_cap", "quiver", "party_hat")),
			Map.entry(Material.LEATHER, List.of("cowboy_hat", "demon_wings", "dragon_wings")),
			Map.entry(Material.STRAW, List.of("sombrero")),
			Map.entry(Material.FUR, List.of("bunny_ears", "cat_ears", "reindeer_antlers", "santa_beard", "moustache", "teddy_bear", "black_cat", "fox", "mini_santa")),
			Map.entry(Material.GLOSS, List.of("headphones", "miner_helmet", "astronaut_helmet", "sunglasses", "heart_glasses", "glasses_3d", "clown_nose", "ski_goggles", "cyber_visor", "surfboard", "snowboard", "candy_cane", "jetpack", "robot", "round_glasses", "katana", "twin_swords", "slime")),
			Map.entry(Material.METAL, List.of("knight_helmet", "viking_helmet", "gold_crown", "mech_wings")),
			Map.entry(Material.FEATHER, List.of("angel_wings", "phoenix_wings", "parrot", "owl", "carnival_mask")),
			Map.entry(Material.SCALES, List.of("baby_dragon", "turtle_shell")),
			Map.entry(Material.WOOD, List.of("guitar", "round_shield", "devil_horns")),
			Map.entry(Material.PAPER, List.of("gift_hat", "gift_backpack", "gift_aura")));

	private static Material material(String id) {
		return MATERIALS.entrySet().stream().filter(e -> e.getValue().contains(id)).map(Map.Entry::getKey).findFirst().orElse(Material.SMOOTH);
	}

	private Cosmetics() {
	}

	public static Collection<Cosmetic> all() {
		return ALL.values();
	}

	public static Cosmetic get(String id) {
		return id == null ? null : ALL.get(id);
	}

	private static void add(Slot slot, String id, String it, String en, Rarity rarity, Consumer<Mesh> model) {
		Material material = material(id);
		java.util.function.Supplier<Mesh> builder = () -> {
			Mesh mesh = new Mesh(material);
			model.accept(mesh);
			return mesh.build();
		};
		if (ALL.put(id, new Cosmetic(id, it, en, rarity, slot, builder)) != null) {
			throw new IllegalStateException("cosmetico doppio: " + id);
		}
	}

	static {
		Outfits.register(Cosmetics::add);
		Pets.register((id, it, en, r, model) -> add(Slot.SHOULDER, id, it, en, r, model));
		auras();
	}

	/** Costruisce in sottofondo i modelli non ancora pronti, dopo l'avvio, a bassa priorità. */
	public static void warmUp() {
		Thread t = new Thread(() -> ALL.values().forEach(Cosmetic::mesh), "BuzClient-Cosmetici");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		t.start();
	}

	private static void gift(Mesh m, float x, float y, float z, float s, int paper, int ribbon) {
		m.push().at(x, y, z).scale(s, s, s);
		m.c(paper, Material.PAPER).box(0, 0, 0, 4, 3, 4).box(0, 1.7f, 0, 4.5f, 0.9f, 4.5f);
		m.c(ribbon, Material.GLOSS).box(0, 0.25f, 0, 0.9f, 3.9f, 4.62f, 0.06f).box(0, 0.25f, 0, 4.62f, 3.9f, 0.9f, 0.06f);
		// fiocco con due anse e due code
		m.mirrored(() -> m.tube(0.35f, 0.1f, 2.4f, 0, 0.3f, 1.1f, 3.5f, 0, 0.5f, 2, 3.3f, 0, 0.55f, 1.6f, 2.5f, 0, 0.45f, 0.1f, 2.4f, 0, 0.3f)
				.tube(0.3f, 0.1f, 2.4f, 0.1f, 0.3f, 0.9f, 2.45f, 0.9f, 0.4f, 1.3f, 2.3f, 1.8f, 0.42f));
		m.ball(0, 2.5f, 0, 0.5f, 0.45f, 0.5f).pop();
	}

	private static void aura(String id, String it, String en, Rarity r, Consumer<Mesh> model) {
		add(Slot.AURA, id, it, en, r, model);
	}

	/** {@code n} oggetti che girano attorno al giocatore, ognuno alla sua altezza. */
	private static void orbit(Mesh m, int n, float radius, float low, float high, float turns, java.util.function.BiConsumer<Mesh, Integer> item) {
		for (int i = 0; i < n; i++) {
			int k = i;
			float y = low + (high - low) * ((i * 0.618f) % 1);
			m.part((mat, t) -> mat.rotateY(t * turns * 6.2832f + k * 6.2832f / n).translate(0, y + (float) Math.sin(t * 1.7f + k * 1.9f) * 1.6f, radius).rotateY(t * 1.5f + k));
			item.accept(m, i);
		}
	}

	private static void auras() {
		aura("snow_aura", "Vortice di Neve", "Snow Swirl", RARE, m -> orbit(m, 14, 11, 2, 30, 0.14f, (b, i) -> b.glow(i % 3 == 0 ? ICE : 0xFFFFFF).star(0, 0, 0, 6, 1.1f + i % 3 * 0.35f, 0.3f, 0.25f)));
		aura("star_aura", "Pioggia di Stelle", "Starfall", EPIC, m -> orbit(m, 12, 11, 3, 31, 0.18f, (b, i) -> b.glow(i % 2 == 0 ? 0xFFE066 : 0xFFF4C2).star(0, 0, 0, 5, 1.5f, 0.65f, 0.5f)));
		aura("heart_aura", "Cuori Volanti", "Flying Hearts", RARE, m -> orbit(m, 9, 10.5f, 5, 30, 0.13f, (b, i) -> b.glow(i % 2 == 0 ? 0xFF4F8B : 0xFF9AC2).heart(0, 0, 0, 1.4f, 0.7f)));
		aura("fire_ring", "Anello di Fuoco", "Ring of Fire", LEGENDARY, m -> {
			for (int k = 0; k < 2; k++) {
				int w = k;
				m.part((mat, t) -> mat.rotateY(t * (w == 0 ? 0.9f : -1.3f)).scale(1, 1 + 0.25f * (float) Math.sin(t * 8 + w), 1));
				for (int i = 0; i < 18; i++) {
					double a = i * Math.PI / 9;
					float r = 11 - k * 1.2f;
					m.glow(k == 0 ? 0xFF4A1C : 0xFFC22E).cone((float) Math.cos(a) * r, 0.2f, (float) Math.sin(a) * r, 1.3f - k * 0.4f, 0, 2.6f + i % 3 * 1.3f, 5);
				}
			}
		});
		aura("ice_ring", "Cerchio di Ghiaccio", "Ice Circle", EPIC, m -> {
			m.spinning(0, 0, 0.06f);
			for (int i = 0; i < 16; i++) {
				m.push().rot(0, i * 22.5f, 0).at(0, 0, 10.5f).rot(22, 0, i % 2 == 0 ? 10 : -10).glow(i % 2 == 0 ? 0x8ADFFF : 0xD8F6FF).cone(0, 0, 0, 1, 0, 2.5f + i % 4 * 1.1f, 5).pop();
			}
		});
		aura("rune_circle", "Cerchio Runico", "Rune Circle", MYTHIC, m -> {
			m.spinning(0, 0, 0.08f).glow(0xB45CFF).torus(0, 0.4f, 0, 13, 0.3f).torus(0, 0.4f, 0, 10, 0.2f);
			for (int i = 0; i < 12; i++) {
				m.push().rot(0, i * 30, 0).at(0, 0.5f, 11.5f).rot(-90, 0, 0).glow(0xFF85F3).box(0, 0, 0, 0.35f, 2, 0.2f).rot(0, 0, i * 47).box(0, 0.3f, 0, 0.3f, 1.4f, 0.2f).pop();
			}
			m.spinning(0, 0, -0.12f).glow(0xFF4163);
			for (int i = 0; i < 6; i++) {
				double a = i * Math.PI / 3;
				double b = a + Math.PI * 2 / 3;
				m.rod((float) Math.cos(a) * 9.8f, 0.4f, (float) Math.sin(a) * 9.8f, (float) Math.cos(b) * 9.8f, 0.4f, (float) Math.sin(b) * 9.8f, 0.18f, 0.18f);
			}
			orbit(m, 6, 12.5f, 8, 26, 0.16f, (b, i) -> b.glow(i % 2 == 0 ? 0xB45CFF : 0xFF4163).cone(0, 0, 0, 0.9f, 0, 1.8f, 4).push().rot(180, 0, 0).cone(0, 0, 0, 0.9f, 0, 1.8f, 4).pop());
		});
		aura("music_aura", "Note Musicali", "Music Notes", RARE, m -> orbit(m, 9, 11, 6, 31, 0.15f, (b, i) -> {
			int[] c = {0x5AB8FF, 0xFF85D8, 0xFFD84A, 0x55E08A};
			b.glow(c[i % 4]).ball(0, 0, 0, 0.9f, 0.65f, 0.5f).box(0.75f, 1.6f, 0, 0.25f, 3.2f, 0.25f).push().at(1.3f, 2.8f, 0).rot(0, 0, -30).box(0, 0, 0, 1.4f, 0.6f, 0.25f).pop();
		}));
		aura("planet_aura", "Sistema Solare", "Solar System", LEGENDARY, m -> orbit(m, 6, 13, 8, 28, 0.1f, (b, i) -> {
			int[] c = {0xE8A44A, 0x4A90E8, 0xD8573C, 0x9AE6C0, 0xC59BFF, 0xF2E0B0};
			b.glow(c[i]).sphere(0, 0, 0, 1.2f + i % 3 * 0.45f);
			if (i % 3 == 2) {
				b.push().rot(20, 0, 15).glow(0xF7E7C4).torus(0, 0, 0, 3, 0.2f).pop();
			}
		}));
		aura("gift_aura", "Regali in Orbita", "Orbiting Gifts", EPIC, m -> orbit(m, 7, 12, 5, 27, 0.12f, (b, i) -> {
			int[] c = {RED, 0x2F6FB7, GREEN, 0x8A49B8};
			gift(b, 0, 0, 0, 0.65f, c[i % 4], i % 2 == 0 ? GOLD : WHITE);
		}));
		aura("firefly_aura", "Lucciole", "Fireflies", COMMON, m -> orbit(m, 12, 10, 2, 30, 0.07f, (b, i) -> b.glow(0xE9FF7A).sphere(0, 0, 0, 0.4f + i % 3 * 0.12f)));
		aura("crystal_aura", "Cristalli dell'End", "End Crystals", LEGENDARY, m -> orbit(m, 5, 12.5f, 10, 24, 0.12f, (b, i) -> {
			b.glow(0xFF6FD8).push().rot(45, 45, 0).box(0, 0, 0, 1.7f, 1.7f, 1.7f).pop();
			b.glow(0xC9A6FF);
			for (int k = 0; k < 4; k++) {
				b.push().rot(0, k * 90, 0).box(1.7f, 1.7f, 0, 0.25f, 0.25f, 3.6f).box(1.7f, -1.7f, 0, 0.25f, 0.25f, 3.6f).box(1.7f, 0, 1.7f, 0.25f, 3.6f, 0.25f).pop();
			}
		}));
		aura("rainbow_aura", "Arcobaleno Supremo", "Supreme Rainbow", MYTHIC, m -> {
			int[] c = {0xFF4B4B, 0xFF9A3C, 0xFFE04A, 0x4BE07A, 0x4AA8FF, 0xA35CFF};
			for (int i = 0; i < 6; i++) {
				int k = i;
				m.part((mat, t) -> mat.translate(0, 16 + 12 * (float) Math.sin(t * 1.1f + k * 0.35f), 0).rotateX(0.22f * (float) Math.sin(t * 0.9f + k * 0.4f)).rotateZ(0.22f * (float) Math.cos(t * 0.9f + k * 0.4f)));
				m.glow(c[i]).torus(0, 0, 0, 10.5f + i * 0.25f, 0.32f);
			}
			orbit(m, 6, 13.5f, 4, 30, 0.2f, (b, i) -> b.glow(0xFFFFFF).star(0, 0, 0, 4, 1.4f, 0.35f, 0.3f));
		});
	}
}
