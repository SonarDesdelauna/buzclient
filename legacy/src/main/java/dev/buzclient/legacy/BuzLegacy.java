package dev.buzclient.legacy;

import dev.buzclient.legacy.hud.Hud;
import dev.buzclient.legacy.hud.HudEditorScreen;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** BuzClient ridotto per la 1.8.9: HUD PvP, zoom, toggle sprint ed editor della HUD. */
public final class BuzLegacy implements ClientModInitializer {
	public static final Logger LOG = LogManager.getLogger("BuzClient");
	public static final String CATEGORY = "BuzClient";
	public static final KeyBinding ZOOM = new KeyBinding("buzclient.key.zoom", 46, CATEGORY); // C
	public static final KeyBinding TOGGLE_SPRINT = new KeyBinding("buzclient.key.sprint", 34, CATEGORY); // G
	public static final KeyBinding HUD_EDITOR = new KeyBinding("buzclient.key.hud", 54, CATEGORY); // Shift destro
	public static final KeyBinding WARDROBE = new KeyBinding("buzclient.key.wardrobe", 48, CATEGORY); // B

	private static Config config;
	private static boolean keysAdded;
	private static boolean zoomSmoothed;
	private static boolean DEBUG_HUD = "hud".equals(System.getenv("BUZ_DEBUG_SCREEN"));
	private static int debugShots;
	private static final boolean DEBUG_TAB = System.getenv("BUZ_DEBUG_TAB") != null;
	private static boolean DEBUG_WORLD = "world".equals(System.getenv("BUZ_DEBUG_SCREEN")) || "pvp".equals(System.getenv("BUZ_DEBUG_SCREEN"));
	private static final boolean DEBUG_PVP = "pvp".equals(System.getenv("BUZ_DEBUG_SCREEN"));
	private static int pvpTicks;
	private static int stateTicks;

	@Override
	public void onInitializeClient() {
		config = Config.load();
		dev.buzclient.cosmetic.LegacyCosmetics.init();
		dev.buzclient.legacy.sync.LegacySync.get().start();
		LOG.info("[BuzClient] 1.8.9 avviato");
	}

	public static Config config() {
		return config;
	}

	/** Alla fine di ogni tick del gioco. */
	public static void tick(MinecraftClient mc) {
		if (!keysAdded && mc.options != null) {
			// i tasti vanno nell'elenco delle opzioni per comparire in Controlli e venire salvati
			mc.options.allKeys = ArrayUtils.addAll(mc.options.allKeys, ZOOM, TOGGLE_SPRINT, HUD_EDITOR, WARDROBE);
			mc.options.load();
			keysAdded = true;
		}
		// solo per i test in sviluppo: BUZ_DEBUG_SCREEN=hud apre l'editor appena compare il menu
		if (DEBUG_HUD && mc.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen) {
			DEBUG_HUD = false;
			mc.setScreen(new HudEditorScreen());
		}
		if (DEBUG_PVP && ++stateTicks % 300 == 0) {
			System.out.println("[BuzDebug] screen=" + mc.currentScreen + " player=" + mc.player + " pvp=" + pvpTicks);
			shot(mc, "pvp-state-" + stateTicks / 300);
		}
		if (DEBUG_WORLD) {
			debugWorld(mc);
		} else if (DEBUG_PVP && (mc.player != null || pvpTicks > 0)) {
			debugPvp(mc);
		}
		if (debugShots > 0 && ++debugShots % 60 == 0) {
			// solo test: foto del guardaroba, poi del giocatore visto da davanti
			net.minecraft.client.util.ScreenshotUtils.saveScreenshot(mc.runDirectory, "buz-" + debugShots + ".png", mc.width, mc.height, mc.getFramebuffer());
			mc.setScreen(null);
			mc.options.perspective = 2;
			mc.player.pitch = 0;
			mc.player.abilities.flying = true;
			mc.player.updatePosition(mc.player.x, 6, mc.player.z);
			if (debugShots >= 180) {
				debugShots = 0;
			}
		}
		while (HUD_EDITOR.wasPressed()) {
			if (mc.currentScreen == null) {
				mc.setScreen(new dev.buzclient.legacy.ui.BuzMenuScreen());
			}
		}
		while (WARDROBE.wasPressed()) {
			if (mc.currentScreen == null) {
				mc.setScreen(new WardrobeScreen());
			}
		}
		Pvp.tick(mc);
		dev.buzclient.cosmetic.LegacyCosmetics.tick(mc);
		dev.buzclient.legacy.sync.LegacySync.get().tick(mc);
		while (TOGGLE_SPRINT.wasPressed()) {
			config.sprintToggled = !config.sprintToggled;
			config.save();
		}
		if (config.sprintToggled && config.enabled("togglesprint") && mc.player != null && mc.currentScreen == null
				&& mc.options.forwardKey.isPressed() && !mc.player.isSneaking()) {
			// come tenere premuto il tasto: valgono le regole normali (fame, cibo in mano, ecc.)
			KeyBinding.setKeyPressed(mc.options.sprintKey.getCode(), true);
		}
		// lo zoom muove la visuale in modo morbido, come con OptiFine
		boolean zooming = zooming(mc);
		if (zooming != zoomSmoothed) {
			mc.options.smoothCameraEnabled = zooming;
			zoomSmoothed = zooming;
		}
	}

	/** Solo per i test in sviluppo: crea un mondo piatto in creativa e mette armatura ed effetti finti per vedere la HUD. */
	private static void debugWorld(MinecraftClient mc) {
		if (mc.currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen) {
			net.minecraft.world.level.LevelInfo info = new net.minecraft.world.level.LevelInfo(1L,
					net.minecraft.world.level.LevelInfo.GameMode.CREATIVE, false, false, net.minecraft.world.level.LevelGeneratorType.FLAT);
			mc.startIntegratedServer("buz-test", "buz-test", info);
		} else if (mc.player != null && mc.player.ticksAlive > 40) {
			DEBUG_WORLD = false;
			mc.player.inventory.armor[3] = new net.minecraft.item.ItemStack(net.minecraft.item.Items.DIAMOND_HELMET);
			mc.player.inventory.armor[2] = new net.minecraft.item.ItemStack(net.minecraft.item.Items.DIAMOND_CHESTPLATE);
			net.minecraft.item.ItemStack legs = new net.minecraft.item.ItemStack(net.minecraft.item.Items.IRON_LEGGINGS);
			legs.setDamage(170);
			mc.player.inventory.armor[1] = legs;
			mc.player.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(1, 1800, 1));
			mc.player.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(5, 900, 0));
			config.sprintToggled = true;
			if (System.getenv("BUZ_DEBUG_WARDROBE") != null) {
				mc.setScreen(new WardrobeScreen());
				debugShots = 1;
			}
		}
	}

	/** Solo test: notte, poi Fullbright e mirino acceso, poi la schermata Opzioni PvP; una foto per ognuno. */
	private static void debugPvp(MinecraftClient mc) {
		int t = ++pvpTicks;
		if (t == 1) {
			mc.getServer().getWorld(0).setTimeOfDay(18000);
			config.fullbright = false;
			config.crosshair = 0;
			mc.player.pitch = 50;
		}
		if (t < 200) {
			// in volo sopra il mondo piatto, così sotto c'è il terreno da guardare
			mc.player.abilities.flying = true;
			mc.player.updatePosition(mc.player.x, 6, mc.player.z);
			mc.player.velocityY = 0;
		}
		if (t == 200) {
			shot(mc, "pvp-night");
			config.fullbright = true;
			config.crosshair = 3;
			config.crosshairColor = 0xFF55FF55;
		}
		if (t == 240) {
			shot(mc, "pvp-fullbright");
			mc.setScreen(new dev.buzclient.legacy.ui.BuzMenuScreen());
		}
		if (t == 270) {
			shot(mc, "pvp-settings");
			mc.world.disconnect();
			mc.connect(null);
		}
		if (t == 330 && mc.world == null) {
			mc.setScreen(new net.minecraft.client.gui.screen.TitleScreen());
		}
		if (t == 360) {
			shot(mc, "pvp-title");
			mc.scheduleStop();
			config.fullbright = false;
			config.crosshair = 0;
			config.crosshairColor = 0xFFFFFFFF;
			config.save();
			mc.scheduleStop();
		}
	}

	private static void shot(MinecraftClient mc, String name) {
		net.minecraft.client.util.ScreenshotUtils.saveScreenshot(mc.runDirectory, "buz-" + name + ".png", mc.width, mc.height, mc.getFramebuffer());
	}

	public static boolean zooming(MinecraftClient mc) {
		return mc.currentScreen == null && config.enabled("zoom") && ZOOM.isPressed();
	}

	public static void renderHud(MinecraftClient mc) {
		if (!(mc.currentScreen instanceof HudEditorScreen)) {
			Hud.render(mc, false);
		}
		// solo test: in single player la lista Tab non compare, la si disegna a mano
		if (DEBUG_TAB && mc.world != null && debugShots >= 150) {
			net.minecraft.client.util.Window w = new net.minecraft.client.util.Window(mc);
			mc.inGameHud.getPlayerListWidget().tick(true);
			mc.inGameHud.getPlayerListWidget().render(w.getWidth(), mc.world.getScoreboard(), null);
		}
	}
}
