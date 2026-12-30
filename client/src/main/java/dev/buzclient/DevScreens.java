package dev.buzclient;

import dev.buzclient.core.hud.HudModule;
import dev.buzclient.gui.AccountScreen;
import dev.buzclient.gui.BuzMenuScreen;
import dev.buzclient.gui.BuzTitleScreen;
import dev.buzclient.gui.HudEditorScreen;
import dev.buzclient.mixin.ConfirmScreenAccessor;
import dev.buzclient.mixin.CreateWorldScreenInvoker;
import dev.buzclient.core.module.Module;
import dev.buzclient.core.setting.ModeSetting;
import dev.buzclient.core.setting.Setting;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.server.IntegratedServer;

/**
 * Solo per sviluppo e test visivi, attivo unicamente con la variabile d'ambiente {@code BUZ_DEBUG_SCREEN}:
 * <ul>
 *   <li>{@code menu}, {@code menu:<id modulo>}, {@code hud}, {@code account}: apre quella schermata;</li>
 *   <li>{@code cycle}: mostra in sequenza tutte le schermate e salva uno screenshot di ognuna
 *       in {@code screenshots/buz-debug-*.png};</li>
 *   <li>{@code world}: crea un mondo di prova, attiva tutti i moduli HUD, prepara armatura, effetti,
 *       scoreboard e bossbar con i comandi del server integrato e salva gli screenshot;</li>
 *   <li>{@code music}: screenshot del widget musica su titolo, HUD (scheda e compatto), menu di pausa e
 *       impostazioni. Legge soltanto: non invia comandi alle app che stanno suonando.</li>
 * </ul>
 */
final class DevScreens {
	private static final String MODE = System.getenv("BUZ_DEBUG_SCREEN");
	private static final int STEP_TICKS = 50;
	private static final List<String> WORLD_SETUP = List.of(
			"gamemode survival @a",
			"time set 1000",
			"item replace entity @a armor.head with diamond_helmet",
			"item replace entity @a armor.chest with iron_chestplate[damage=200]",
			"item replace entity @a armor.legs with diamond_leggings[damage=480]",
			"item replace entity @a armor.feet with golden_boots[damage=80]",
			"item replace entity @a weapon.mainhand with diamond_sword",
			"give @a arrow 48",
			"give @a ender_pearl 9",
			"give @a golden_apple 4",
			"give @a splash_potion 3",
			"give @a cobblestone 96",
			"effect give @a speed 95 1",
			"effect give @a strength 9 0",
			"effect give @a fire_resistance infinite 0",
			"scoreboard objectives add buz dummy {\"text\":\"BuzClient\",\"color\":\"gold\"}",
			"scoreboard objectives setdisplay sidebar buz",
			"scoreboard players set Kills buz 7",
			"scoreboard players set Deaths buz 2",
			"scoreboard players set Coins buz 1250",
			"bossbar add buz:test {\"text\":\"Test Boss\"}",
			"bossbar set buz:test players @a",
			"bossbar set buz:test value 62",
			"bossbar set buz:test color purple");

	private static final Deque<String> queue = new ArrayDeque<>();
	private static BuzTitleScreen title;
	private static String current;
	private static int ticks;
	private static boolean started;
	private static int worldTicks = -1;
	private static int titleTicks;

	private DevScreens() {
	}

	private static Screen create(String what, BuzTitleScreen parent) {
		if (what.startsWith("menu:")) {
			return new BuzMenuScreen(parent, BuzClient.get().modules().get(what.substring(5)));
		}
		return switch (what) {
			case "title" -> parent;
			case "menu" -> new BuzMenuScreen(parent);
			case "hud" -> new HudEditorScreen(parent);
			case "account" -> new AccountScreen(parent);
			case "friends" -> dev.buzclient.gui.FriendsSideScreen.debug();
			case "multiplayer" -> new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(parent);
			default -> null;
		};
	}

	static void tick(Minecraft mc) {
		if (MODE == null) {
			return;
		}
		if ("notify".equals(MODE)) {
			if (notifyTicks == 0 && (!(mc.gui.screen() instanceof BuzTitleScreen) || mc.gui.overlay() != null)) {
				return;
			}
			// notifiche: una di sistema di Minecraft, un progresso finto, la musica e un amico
			switch (++notifyTicks) {
				case 60 -> net.minecraft.client.gui.components.toasts.SystemToast.add(mc.gui.toastManager(), net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId.WORLD_BACKUP,
						net.minecraft.network.chat.Component.literal("World backup"), net.minecraft.network.chat.Component.literal("Saved in backups folder"));
				case 64 -> dev.buzclient.gui.Notifications.show("adv", "Advancement Made!", "Diamonds!", dev.buzclient.gui.UiIcons.LOGO);
				case 68 -> dev.buzclient.gui.Notifications.show("music-track", "Blinding Lights", "The Weeknd · Spotify", dev.buzclient.gui.UiIcons.NOTE);
				case 72 -> dev.buzclient.gui.Notifications.show("friend", "Friends", "Steve is online", dev.buzclient.gui.UiIcons.LOGO);
				case 82 -> shot(mc, "notify");
				// come "Annulla" nella creazione del mondo: setScreen(null) senza mondo deve tornare al menu di BuzClient
				case 84 -> mc.gui.setScreen(null);
				case 86 -> BuzClient.LOG.info("[misura] dopo setScreen(null): {}", mc.gui.screen() == null ? "null" : mc.gui.screen().getClass().getSimpleName());
				case 90 -> mc.stop();
				default -> {
				}
			}
			return;
		}
		if ("advent".equals(MODE)) {
			tickAdvent(mc);
			return;
		}
		if ("reload".equals(MODE)) {
			tickReload(mc);
			return;
		}
		if ("clicktest".equals(MODE)) {
			clickTest(mc);
			return;
		}
		if ("world".equals(MODE) || "music".equals(MODE) || "look".equals(MODE) || "party".equals(MODE) || "pets".equals(MODE) || "syncwatch".equals(MODE) || "fixcheck".equals(MODE) || "brightcheck".equals(MODE) || "packtest".equals(MODE) || "vanilla".equals(MODE) || "pausefx".equals(MODE) || "site".equals(MODE) || "bench".equals(MODE)) {
			tickWorld(mc);
			return;
		}
		if (!started) {
			if (!(mc.gui.screen() instanceof BuzTitleScreen t) || mc.gui.overlay() != null) {
				return;
			}
			started = true;
			title = t;
			if ("cycle".equals(MODE)) {
				queue.addAll(List.of("title", "menu", "menu:fps", "menu:client", "hud", "account"));
			} else {
				queue.add(MODE);
			}
			ticks = STEP_TICKS;
		}
		if ("cycle".equals(MODE) && "menu:fps".equals(current) && ticks == 2) {
			shot(mc, "closing");
		}
		if ("cycle".equals(MODE) && "menu".equals(current) && ticks == 10) {
			// solo movimento del mouse: evidenzia la prima card
			var w = mc.getWindow();
			int px = (w.getGuiScaledWidth() - Math.clamp(w.getGuiScaledWidth() - 30, 340, 580)) / 2;
			int py = (w.getGuiScaledHeight() - Math.clamp(w.getGuiScaledHeight() - 30, 210, 330)) / 2;
			moveMouse(mc, w.handle(), (px + 150.0) * w.getScreenWidth() / w.getGuiScaledWidth(),
					(py + 70.0) * w.getScreenHeight() / w.getGuiScaledHeight(), 0, 0);
		}
		if ("cycle".equals(MODE) && "menu".equals(current)) {
			// clic sulla prima card e poi sulla freccia indietro, con uno scatto a metà delle due transizioni
			switch (ticks) {
				case 38 -> click(mc, 150, 70);
				case 39 -> shot(mc, "nav-open");
				case 45 -> click(mc, 121, 41);
				case 46 -> shot(mc, "nav-back");
				default -> {
				}
			}
		}
		if ("friends".equals(MODE) && "friends".equals(current) && ticks == 160) {
			shot(mc, "friends");
		}
		if ("friends".equals(MODE) && "friends".equals(current) && ticks == 175) {
			mc.stop();
		}
		if (("cycle".equals(MODE) || "multiplayer".equals(MODE)) && current != null && ticks == STEP_TICKS - 15) {
			shot(mc, current);
		}
		if (++ticks < STEP_TICKS || queue.isEmpty()) {
			return;
		}
		ticks = 0;
		current = queue.poll();
		Screen s = create(current, title);
		if (s == null) {
			BuzClient.LOG.warn("[BuzClient] BUZ_DEBUG_SCREEN sconosciuta: {}", current);
			return;
		}
		mc.gui.setScreen(s);
	}

	/** Clic simulato a una posizione relativa al pannello del menu. */
	private static void click(Minecraft mc, double x, double y) {
		var w = mc.getWindow();
		int px = (w.getGuiScaledWidth() - Math.clamp(w.getGuiScaledWidth() - 30, 340, 580)) / 2;
		int py = (w.getGuiScaledHeight() - Math.clamp(w.getGuiScaledHeight() - 30, 210, 330)) / 2;
		moveMouse(mc, w.handle(), (px + x) * w.getScreenWidth() / w.getGuiScaledWidth(),
				(py + y) * w.getScreenHeight() / w.getGuiScaledHeight(), 0, 0);
		pressMouse(mc, w.handle(), new net.minecraft.client.input.MouseButtonInfo(dev.buzclient.render.MouseButtons.INPUT_LEFT, 0), 1);
		pressMouse(mc, w.handle(), new net.minecraft.client.input.MouseButtonInfo(dev.buzclient.render.MouseButtons.INPUT_LEFT, 0), 0);
	}

	private static void move(Minecraft mc, double x, double y) {
		var w = mc.getWindow();
		moveMouse(mc, w.handle(), x * w.getScreenWidth() / w.getGuiScaledWidth(), y * w.getScreenHeight() / w.getGuiScaledHeight(), 0, 0);
	}

	private static void clickAt(Minecraft mc, double x, double y) {
		move(mc, x, y);
		pressMouse(mc, mc.getWindow().handle(), new net.minecraft.client.input.MouseButtonInfo(dev.buzclient.render.MouseButtons.INPUT_LEFT, 0), 1);
		pressMouse(mc, mc.getWindow().handle(), new net.minecraft.client.input.MouseButtonInfo(dev.buzclient.render.MouseButtons.INPUT_LEFT, 0), 0);
	}

	private static int advent;
	private static int eggs;

	/** Neve, guardaroba e schermate di caricamento. */
	private static void tickAdvent(Minecraft mc) {
		if (mc.gui.overlay() != null) {
			if (++eggs == 12 || eggs == 50) {
				shot(mc, "egg-startup-" + eggs);
			}
			return;
		}
		if (advent == 0 && !(mc.gui.screen() instanceof BuzTitleScreen)) {
			return;
		}
		int w = mc.getWindow().getGuiScaledWidth();
		int h = mc.getWindow().getGuiScaledHeight();
		switch (++advent) {
			case 2 -> title = (BuzTitleScreen) mc.gui.screen();
			case 30 -> shot(mc, "advent-title");
			case 31 -> move(mc, w / 2.0 - 30, h / 2.0 + 17);
			case 34, 37, 42 -> shot(mc, "advent-snow-" + advent);
			case 230 -> mc.gui.setScreen(new BuzMenuScreen(title).debugWardrobe(3, dev.buzclient.cosmetic.Cosmetics.get("obsidian_dragon")));
			case 260 -> shot(mc, "wardrobe-pet");
			case 261 -> mc.gui.setScreen(new BuzMenuScreen(title).debugWardrobe(2, dev.buzclient.cosmetic.Cosmetics.get("phoenix_wings")));
			case 290 -> shot(mc, "wardrobe-back");
			case 291 -> mc.gui.setScreen(new BuzMenuScreen(title).debugWardrobe(5, dev.buzclient.cosmetic.Emotes.get("take_the_l")));
			case 320, 323, 326 -> shot(mc, "wardrobe-emote-" + advent);
			case 330 -> mc.gui.setScreen(new dev.buzclient.gui.EmoteWheelScreen(new net.minecraft.client.KeyMapping("buz.debug", 5, net.minecraft.client.KeyMapping.Category.MISC)));
			case 350 -> shot(mc, "wheel");
			case 351 -> mc.gui.setScreen(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.literal("...")));
			case 380, 440 -> shot(mc, "egg-message-" + advent);
			case 441 -> dev.buzclient.gui.LoadingEggs.debug = 1;
			case 460 -> shot(mc, "egg-world");
			case 461 -> dev.buzclient.gui.LoadingEggs.debug = 2;
			case 480 -> shot(mc, "egg-connect");
			case 490 -> mc.stop();
			default -> {
			}
		}
	}

	/** In un mondo: cosmetici, armatura e balletti visti in terza persona. */
	private static final String[][] OUTFITS = {
			{"ice_crown", "angel_wings", "penguin", "snow_aura", "santa_beard"},
			{"bucket_hat_daisy", "sunset_cape", "baby_dragon", "pixel_shades"},
			{"astronaut_helmet", "jetpack", "ufo"},
			{"knight_helmet", "twin_swords", "spirit_fox"},
			{"gold_crown", "phoenix_wings", "sunglasses", "phoenix_chick"},
			{"shark_hat", "teddy_bear", "panda"},
			{"wizard_hat", "royal_cape", "orange_cat", "moustache"},
			{"reindeer_antlers", "butterfly_wings", "red_panda", "rudolph_nose"}};
	private static final String[] DANCES = {"take_the_l", "twerk", "running_man", "cossack", "boxing", "floss_like"};

	private static void tickParty(Minecraft mc) {
		var wardrobe = BuzClient.get().wardrobe();
		var emotes = BuzClient.get().emotes();
		var zoom = (dev.buzclient.module.visual.ZoomModule) BuzClient.get().modules().get("zoom");
		int t = worldTicks;
		// i tasti premuti per sbaglio sulla finestra di prova non devono rovinare le foto
		if (mc.gui.screen() != null) {
			mc.gui.setScreen(null);
		}
		mc.mouseHandler.releaseMouse();
		net.minecraft.client.KeyMapping.releaseAll();
		if (mc.player != null) {
			mc.player.setYRot(0);
			mc.player.setXRot(0);
		}
		if (t == 10) {
			server(mc, "time set 1000");
			BuzClient.get().modules().get("now_playing").setEnabled(false);
			BuzClient.get().modules().get("lyrics_karaoke").setEnabled(false);
			zoom.setEnabled(true);
		}
		// vestiti: davanti, poi dietro
		int o = (t - 30) / 12;
		if (t >= 30 && o < OUTFITS.length) {
			int k = (t - 30) % 12;
			dev.buzclient.cosmetic.EmotePlayer.debugWorn = java.util.Arrays.stream(OUTFITS[o]).map(dev.buzclient.cosmetic.Cosmetics::get).toList();
			mc.options.setCameraType(k < 6 ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.THIRD_PERSON_BACK);
			zoom.debugHold(true);
			if (k == 5 || k == 11) {
				shot(mc, "outfit-" + o + (k == 5 ? "a" : "b"));
			}
		}
		// balletti: quattro momenti ciascuno
		int e = (t - 140) / 30;
		if (t >= 140 && e < DANCES.length) {
			int k = (t - 140) % 30;
			if (k == 0) {
				dev.buzclient.cosmetic.EmotePlayer.debugWorn = java.util.List.of();
				zoom.debugHold(false);
				emotes.stop();
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				emotes.play(dev.buzclient.cosmetic.Emotes.get(DANCES[e]));
			}
			if (k == 12 || k == 15 || k == 18 || k == 21) {
				shot(mc, "dance-" + e + "-" + k);
			}
		}
		switch (t) {
			case 325 -> {
				zoom.debugHold(false);
				emotes.stop();
			}
			case 350 -> shot(mc, "zoom-off");
			case 351 -> zoom.debugHold(true);
			case 370 -> {
				shot(mc, "zoom-on");
				zoom.scrolled(4);
			}
			case 385 -> {
				shot(mc, "zoom-scroll");
				zoom.debugHold(false);
			}
			case 390 -> {
				server(mc, "item replace entity @a armor.chest with diamond_chestplate");
				server(mc, "item replace entity @a armor.legs with diamond_leggings");
			}
			case 400 -> {
				emotes.play(dev.buzclient.cosmetic.Emotes.get("twerk"));
				started5 = System.currentTimeMillis();
			}
			case 430 -> shot(mc, "dance-armor");
			case 520 -> mc.stop();
			default -> {
			}
		}
		if (started5 != 0 && !emotes.playing()) {
			BuzClient.LOG.info("[prova] balletto finito da solo dopo {} ms, camera={}", System.currentTimeMillis() - started5, mc.options.getCameraType());
			started5 = 0;
		}
	}

	private static long started5;

	private static int notifyTicks;
	private static final String[] PETS = {"parrot", "penguin", "fox", "slime", "shark_pup", "turtle"};

	/** Animaletti da fermi, in cammino e in salto, di lato e da dietro; poi la piroetta del drago. */
	/** Solo prove: pack del server messa e tolta come all'entrata e all'uscita da un server; misura i blocchi del gioco. */
	private static long lastTick;
	private static long reloadStart;

	private static void tickPackTest(Minecraft mc) {
		mc.options.pauseOnLostFocus = false;
		long now = System.nanoTime();
		int t = worldTicks;
		if (lastTick != 0 && t > 30 && now - lastTick > 100_000_000L) {
			BuzClient.LOG.info("[PACKTEST] blocco di {} ms al tick {}", (now - lastTick) / 1_000_000, t);
		}
		lastTick = now;
		var repo = mc.getResourcePackRepository();
		String id = "file/test-server-pack.zip";
		if (t == 60 || t == 360) {
			repo.reload();
			java.util.List<String> sel = new java.util.ArrayList<>(repo.getSelectedIds());
			if (t == 60) {
				sel.add(id);
			} else {
				sel.remove(id);
			}
			repo.setSelected(sel);
			reloadStart = now;
			String what = t == 60 ? "messa" : "tolta";
			BuzClient.LOG.info("[PACKTEST] pack {}: ricarico", what);
			mc.reloadResourcePacks().thenRun(() -> BuzClient.LOG.info("[PACKTEST] pack {}: ricaricata in {} ms", what, (System.nanoTime() - reloadStart) / 1_000_000));
		}
		if (t == 660) {
			mc.stop();
		}
	}

	/** Solo prove: aureola tonda, mantello attaccato in cammino e da accovacciati, drago fuori dalla testa. */
	private static boolean spinShot;

	/** Fullbright di notte (spento e acceso) e Toggle Sprint: un tocco del tasto e si corre andando avanti. */
	private static void tickBrightCheck(Minecraft mc) {
		mc.options.pauseOnLostFocus = false;
		int t = worldTicks;
		if (mc.gui.screen() != null) {
			mc.gui.setScreen(null);
		}
		mc.mouseHandler.releaseMouse();
		if (t == 10) {
			server(mc, "time set 18000");
			server(mc, "gamerule doDaylightCycle false");
		}
		if (t < 40 || mc.player == null) {
			return;
		}
		mc.player.setXRot(10);
		var fb = BuzClient.get().modules().get("fullbright");
		fb.setEnabled(t >= 80);
		switch (t) {
			case 70 -> shot(mc, "bright-off");
			case 110 -> shot(mc, "bright-on");
			case 155 -> net.minecraft.client.KeyMapping.click(mc.options.keySprint.getDefaultKey());
			default -> {
			}
		}
		mc.options.keyUp.setDown(t >= 125 && t < 175);
		if (t == 150 || t == 170) {
			org.slf4j.LoggerFactory.getLogger("BuzClient/Dev").info("toggle sprint check: sprinting={} keyDown={}",
					mc.player.isSprinting(), mc.options.keySprint.isDown());
		}
	}

	private static void tickFixCheck(Minecraft mc) {
		mc.options.pauseOnLostFocus = false;
		int t = worldTicks;
		if (mc.gui.screen() != null) {
			mc.gui.setScreen(null);
		}
		mc.mouseHandler.releaseMouse();
		net.minecraft.client.KeyMapping.releaseAll();
		if (t == 10) {
			server(mc, "time set 1000");
			server(mc, "execute as @a at @s run fill ~-4 150 ~-4 ~4 150 ~150 minecraft:smooth_stone");
			server(mc, "execute as @a at @s run tp @s ~ 151 ~");
		}
		if (t < 40 || mc.player == null) {
			return;
		}
		mc.player.setXRot(0);
		mc.player.setYRot(0);
		dev.buzclient.cosmetic.EmotePlayer.debugWorn = java.util.stream.Stream.of(t < 250 ? "flame_crown" : "halo", "little_angel")
				.map(dev.buzclient.cosmetic.Cosmetics::get).toList();
		boolean front = t < 70 || t >= 250;
		mc.options.setCameraType(front ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.THIRD_PERSON_BACK);
		mc.options.keyUp.setDown(t >= 75 && t < 200);
		mc.options.keyShift.setDown(t >= 150 && t < 200);
		switch (t) {
			case 60 -> shot(mc, "fix-front");
			case 110 -> shot(mc, "fix-walk0");
			case 117 -> shot(mc, "fix-walk1");
			case 124 -> shot(mc, "fix-walk2");
			case 175 -> shot(mc, "fix-crouch0");
			case 182 -> shot(mc, "fix-crouch1");
			case 215 -> shot(mc, "fix-back");
			case 270 -> shot(mc, "fix-halo");
			default -> {
			}
		}
		// piroetta del drago: ogni 20 secondi, verso la fine
		float c = dev.buzclient.cosmetic.CosmeticLayer.clock() % 20;
		if (t > 280 && !spinShot && c > 19.1f && c < 19.3f) {
			mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
			mc.player.setYHeadRot(50);
			shot(mc, "fix-spin");
			spinShot = true;
		}
	}

	private static void tickPets(Minecraft mc) {
		mc.options.pauseOnLostFocus = false;
		int t = worldTicks;
		if (mc.gui.screen() != null) {
			mc.gui.setScreen(null);
		}
		mc.mouseHandler.releaseMouse();
		net.minecraft.client.KeyMapping.releaseAll();
		var zoom = (dev.buzclient.module.visual.ZoomModule) BuzClient.get().modules().get("zoom");
		if (t == 10) {
			server(mc, "time set 1000");
			server(mc, "execute as @a at @s run fill ~-4 150 ~-4 ~4 150 ~150 minecraft:smooth_stone");
			server(mc, "execute as @a at @s run tp @s ~ 151 ~");
			zoom.setEnabled(true);
		}
		int i = (t - 40) / 60;
		if (t < 40 || mc.player == null) {
			return;
		}
		mc.player.setXRot(0);
		if (i < PETS.length) {
			int k = (t - 40) % 60;
			dev.buzclient.cosmetic.EmotePlayer.debugWorn = java.util.List.of(dev.buzclient.cosmetic.Cosmetics.get(PETS[i]));
			boolean front = k < 12 || k >= 34;
			mc.options.setCameraType(front ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.THIRD_PERSON_BACK);
			mc.player.setYRot(0);
			zoom.debugHold(true);
			mc.options.keyUp.setDown(k >= 14 && k < 56);
			mc.options.keyJump.setDown(k >= 39 && k < 42);
			String n = switch (k) {
				case 11 -> "still";
				case 28 -> "walk0";
				case 31 -> "walk1";
				case 38 -> "walk2";
				case 43 -> "jump0";
				case 49 -> "jump1";
				default -> null;
			};
			if (n != null) {
				shot(mc, "pet-" + i + "-" + n);
			}
			return;
		}
		// balletti col pappagallo e col pinguino, il secondo col cappello
		int k = t - 40 - PETS.length * 60;
		zoom.debugHold(true);
		dev.buzclient.cosmetic.EmotePlayer.debugWorn = (k < 40 ? java.util.stream.Stream.of("parrot") : java.util.stream.Stream.of("penguin", "santa_hat"))
				.map(dev.buzclient.cosmetic.Cosmetics::get).toList();
		if (k == 0) {
			mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
		}
		if (k == 10 || k == 54) {
			BuzClient.get().emotes().play(dev.buzclient.cosmetic.Emotes.get(k == 10 ? "twerk" : "take_the_l"));
		}
		if (k == 12 || k == 20 || k == 26 || k == 32 || k == 38 || k == 60 || k == 66 || k == 72) {
			shot(mc, "spin-" + spins++);
		}
		if (k == 35 || k == 80) {
			BuzClient.get().emotes().stop();
		}
		if (k == 85) {
			BuzClient.LOG.info("[prova] visuale dopo il balletto: {}", mc.options.getCameraType());
		}
		if (k > 90) {
			mc.stop();
		}
	}

	private static int spins;

	/** Nasconde o mostra l'HUD, come F1. */
	private static void hideHud(Minecraft mc, boolean hide) {
		//? if >=26.1 {
		if (mc.gui.hud.isHidden() != hide) {
			mc.gui.hud.toggle();
		}
		//?} else
		/*mc.options.hideGui = hide;*/
	}

	private static final int BENCH_WARMUP = Integer.getInteger("buz.bench.warmup", 400);
	private static final int BENCH_PHASE = 130;
	/** Moduli HUD accesi in ogni fase del benchmark: come un giocatore vero, nessuno, tutti. */
	private static final List<String> BENCH_USER = List.of("fps", "keystrokes", "armor", "effects", "totem_pops", "memory", "now_playing", "lyrics_karaoke");
	private static final String[] BENCH = System.getProperty("buz.bench.phases", "off,user,all,third,cosmetics,rd10,off,inventory").split(",");

	/** Misura gli FPS nello stesso punto di un mondo di prova, con HUD spento, normale e tutto acceso. */
	private static void tickBench(Minecraft mc) {
		mc.options.pauseOnLostFocus = false;
		if (mc.player == null) {
			return;
		}
		if (mc.gui.screen() != null && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen)) {
			mc.gui.setScreen(null);
		}
		mc.mouseHandler.releaseMouse();
		mc.player.setYRot(45);
		mc.player.setXRot(12);
		if (worldTicks == 5) {
			// senza input Minecraft scende a 30 FPS dopo un minuto
			mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
			mc.options.framerateLimit().set(260);
			mc.options.enableVsync().set(false);
			mc.options.renderDistance().set(18);
			server(mc, "gamemode spectator @a");
			server(mc, "time set 6000");
			server(mc, "weather clear");
			server(mc, "gamerule advance_time false");
			at(mc, "tp @s 0 100 0 45 12");
			server(mc, "effect give @a minecraft:slow_falling infinite 0 true");
			benchHud("off");
		}
		int t = worldTicks - BENCH_WARMUP;
		if (t < 0) {
			return;
		}
		int phase = t / BENCH_PHASE;
		if (t == 100 || t % BENCH_PHASE == 100 && ("cosmetics".equals(BENCH[Math.min(phase, BENCH.length - 1)]) || phase == BENCH.length - 1)) {
			shot(mc, "bench-" + BENCH[phase]);
		}
		if (t % BENCH_PHASE == 0 && phase > 0) {
			var r = BuzClient.get().stats().frames().compute();
			BuzClient.LOG.info("[bench] {} media {} 1%low {} min {}", BENCH[phase - 1], r.avg(), r.low1(), r.min());
			if (phase == BENCH.length) {
				mc.stop();
				return;
			}
		}
		if (t % BENCH_PHASE == 0) {
			String what = BENCH[phase];
			benchHud(what);
			boolean worn = "cosmetics".equals(what) || "inventory".equals(what);
			if ("inventory".equals(what)) {
				mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
			}
			boolean third = worn || "third".equals(what);
			server(mc, "inventory".equals(what) ? "gamemode survival @a" : third ? "gamemode creative @a" : "gamemode spectator @a");
			mc.player.getAbilities().flying = true;
			mc.options.setCameraType(third ? net.minecraft.client.CameraType.THIRD_PERSON_BACK : net.minecraft.client.CameraType.FIRST_PERSON);
			dev.buzclient.cosmetic.EmotePlayer.debugWorn = worn ? java.util.stream.Stream.of("fox", "santa_hat", "flame_crown").map(dev.buzclient.cosmetic.Cosmetics::get).filter(java.util.Objects::nonNull).toList() : null;
			mc.options.renderDistance().set("rd10".equals(what) ? 10 : 18);
		}
	}

	private static void benchHud(String what) {
		for (HudModule m : BuzClient.get().modules().ofType(HudModule.class)) {
			m.setEnabled("all".equals(what) || !"off".equals(what) && BENCH_USER.contains(m.id()));
		}
	}

	/** Comandi del server, relativi al giocatore. */
	private static void at(Minecraft mc, String cmd) {
		server(mc, "execute as @a at @s run " + cmd);
	}

	/**
	 * Screenshot per il sito: un'isola d'erba con ciliegi al tramonto, il giocatore con un animaletto, l'HUD pulito e
	 * il menu delle mod. Finestra grande con BUZ_DEV_SIZE.
	 */
	private static void tickSite(Minecraft mc) {
		mc.options.pauseOnLostFocus = false;
		int t = worldTicks;
		var p = mc.player;
		if (p == null) {
			return;
		}
		if (mc.gui.screen() != null && !(mc.gui.screen() instanceof BuzMenuScreen)) {
			mc.gui.setScreen(null);
		}
		mc.mouseHandler.releaseMouse();
		switch (t) {
			case 10 -> {
				for (HudModule m : BuzClient.get().modules().ofType(HudModule.class)) {
					m.setEnabled(false);
				}
				server(mc, "gamemode creative @a");
				server(mc, "weather clear");
				server(mc, "gamerule doDaylightCycle false");
				server(mc, "gamerule advance_time false");
				server(mc, "time set 11300");
				at(mc, "tp @s ~ 130 ~ 0 0");
			}
			case 30 -> {
				at(mc, "fill ~-34 126 ~-34 ~34 127 ~34 minecraft:dirt");
				at(mc, "fill ~-34 128 ~-34 ~34 128 ~34 minecraft:moss_block");
				for (int y = 129; y < 147; y += 6) {
					at(mc, "fill ~-34 " + y + " ~-34 ~34 " + (y + 5) + " ~34 minecraft:air");
				}
				at(mc, "fillbiome ~-34 110 ~-34 ~34 170 ~34 minecraft:cherry_grove");
			}
			case 40 -> {
				int[][] trees = {{-9, -16}, {8, -19}, {-20, -10}, {21, -12}, {0, -27}, {-14, -26}, {15, -28}, {-25, 4}, {26, 2}, {-27, -20}, {28, -22}};
				for (int[] tr : trees) {
					at(mc, "place feature minecraft:cherry ~" + tr[0] + " 129 ~" + tr[1]);
				}
				for (int[] f : new int[][] {{-3, -5}, {4, -6}, {-9, -1}, {9, -2}, {0, -12}, {-6, 4}, {6, 5}, {-12, -12}, {12, -10}}) {
					at(mc, "place feature minecraft:flower_cherry ~" + f[0] + " 129 ~" + f[1]);
				}
				// petali rosa sparsi sul muschio
				java.util.Random r = new java.util.Random(7);
				for (int i = 0; i < 160; i++) {
					int x = r.nextInt(57) - 28, z = r.nextInt(57) - 28;
					if (Math.abs(x) < 2 && Math.abs(z) < 2) {
						continue;
					}
					at(mc, "setblock ~" + x + " 129 ~" + z + " minecraft:pink_petals[flower_amount=" + (1 + r.nextInt(4)) + ",facing=" + new String[] {"north", "south", "east", "west"}[r.nextInt(4)] + "] keep");
				}
				at(mc, "tp @s ~ 129 ~ 0 0");
				mc.options.fov().set(50);
			}
			default -> {
			}
		}
		if (t < 120) {
			return;
		}
		p.setXRot(t < 185 ? 8 : -6);
		var hud = new String[] {"fps", "keystrokes", "armor", "cps"};
		switch (t) {
			case 120 -> {
				hideHud(mc, true);
				p.setYRot(0);
				mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
				dev.buzclient.cosmetic.EmotePlayer.debugWorn = java.util.stream.Stream.of("fox").map(dev.buzclient.cosmetic.Cosmetics::get).toList();
			}
			case 150 -> shot(mc, "site-fox");
			case 155 -> dev.buzclient.cosmetic.EmotePlayer.debugWorn = java.util.stream.Stream.of("penguin", "santa_hat").map(dev.buzclient.cosmetic.Cosmetics::get).toList();
			case 180 -> shot(mc, "site-penguin");
			case 185 -> {
				p.setYRot(180);
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
			}
			case 215 -> shot(mc, "site-scene");
			case 220 -> {
				hideHud(mc, false);
				for (String id : hud) {
					BuzClient.get().modules().get(id).setEnabled(true);
				}
			}
			case 250 -> shot(mc, "site-hud");
			case 255 -> mc.gui.setScreen(new BuzMenuScreen(null));
			case 290 -> shot(mc, "site-menu");
			case 300 -> mc.stop();
			default -> {
			}
		}
	}

	private static void shot(Minecraft mc, String name) {
		Screenshot.grab(mc.gameDirectory, "buz-debug-" + name.replace(':', '-') + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> { });
	}

	private static void tickWorld(Minecraft mc) {
		if (!started) {
			if (!(mc.gui.screen() instanceof BuzTitleScreen t) || mc.gui.overlay() != null) {
				return;
			}
			if ("music".equals(MODE)) {
				// lascia tempo al bridge di collegarsi e mandare la copertina
				titleTicks++;
				if (titleTicks == 100) {
					shot(mc, "music-title");
				}
				if (titleTicks < 110) {
					return;
				}
			}
			started = true;
			title = t;
			if ("world".equals(MODE)) {
				for (HudModule m : BuzClient.get().modules().ofType(HudModule.class)) {
					m.setEnabled(true);
				}
				BuzClient.get().modules().get("saturation").setEnabled(true);
			}
			if ("bench".equals(MODE)) {
				// un mondo normale: quello di prova è piatto e non dice niente sugli FPS veri
				CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(t));
				return;
			}
			CreateWorldScreen.testWorld(mc, () -> mc.gui.setScreen(t));
			return;
		}
		if (worldTicks < 0) {
			if (mc.gui.screen() instanceof CreateWorldScreen create) {
				if ("bench".equals(MODE)) {
					create.getUiState().setSeed("buzbench");
				}
				((CreateWorldScreenInvoker) create).buzclient$create();
				return;
			}
			if (mc.gui.screen() instanceof ConfirmScreen confirm) {
				// avviso "funzionalità sperimentali" del mondo di prova
				((ConfirmScreenAccessor) confirm).buzclient$callback().accept(true);
				return;
			}
			if (mc.player == null || mc.gui.screen() != null) {
				return;
			}
			worldTicks = 0;
		}
		worldTicks++;
		if ("vanilla".equals(MODE)) {
			tickVanilla(mc);
			return;
		}
		if ("party".equals(MODE)) {
			tickParty(mc);
			return;
		}
		if ("pets".equals(MODE)) {
			tickPets(mc);
			return;
		}
		if ("bench".equals(MODE)) {
			tickBench(mc);
			return;
		}
		if ("site".equals(MODE)) {
			tickSite(mc);
			return;
		}
		if ("brightcheck".equals(MODE)) {
			tickBrightCheck(mc);
			return;
		}
		if ("fixcheck".equals(MODE)) {
			tickFixCheck(mc);
			return;
		}
		if ("packtest".equals(MODE)) {
			tickPackTest(mc);
			return;
		}
		if ("syncwatch".equals(MODE)) {
			// solo prove: il balletto ricevuto da Sync si vede sul giocatore locale (BUZ_DEBUG_SYNC_AS)
			mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
			if (mc.player != null) {
				mc.player.setXRot(0);
			}
			if (worldTicks % 40 == 0 && worldTicks <= 400) {
				shot(mc, "syncwatch-" + worldTicks);
			}
			return;
		}
		if ("look".equals(MODE)) {
			tickLook(mc);
			return;
		}
		if ("music".equals(MODE)) {
			tickMusic(mc);
			return;
		}
		if ("pausefx".equals(MODE)) {
			// menu ESC: a metà apertura, aperto, a metà chiusura
			switch (worldTicks) {
				case 40 -> mc.gui.setScreen(new PauseScreen(true));
				case 41 -> shot(mc, "pausefx-open");
				case 60 -> shot(mc, "pausefx-full");
				case 70 -> mc.gui.setScreen(null);
				case 71 -> shot(mc, "pausefx-close");
				case 80 -> mc.stop();
				default -> {
				}
			}
			return;
		}
		IntegratedServer server = mc.getSingleplayerServer();
		if (worldTicks == 40 && server != null) {
			server.execute(() -> {
				for (String cmd : WORLD_SETUP) {
					server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
				}
			});
		}
		if (worldTicks == 115) {
			mc.gui.toastManager().clear();
		}
		if (worldTicks == 120) {
			shot(mc, "world-hud");
		}
		if (worldTicks == 140) {
			mc.gui.setScreen(new HudEditorScreen(null));
		}
		if (worldTicks == 180) {
			shot(mc, "world-editor");
		}
		if (worldTicks == 200) {
			mc.gui.setScreen(new BuzMenuScreen(null, BuzClient.get().modules().get("keystrokes")));
		}
		if (worldTicks == 230) {
			shot(mc, "world-keystrokes");
		}
		if (worldTicks == 250) {
			mc.gui.setScreen(new BuzMenuScreen(null));
		}
		if (worldTicks == 280) {
			shot(mc, "world-menu");
		}
	}

	private static net.minecraft.world.phys.Vec3 from;

	/** Prova di freelook e velocità di volo: scrive nel log angoli e blocchi percorsi. */
	private static void tickLook(Minecraft mc) {
		var look = (dev.buzclient.module.visual.FreelookModule) BuzClient.get().modules().get("freelook");
		Module flight = BuzClient.get().modules().get("flight_speed");
		var p = mc.player;
		if (worldTicks >= 50 && worldTicks < 290) {
			// a ogni tick: se la finestra perde il focus Minecraft rilascia tutti i tasti
			p.getAbilities().flying = true;
			mc.options.keyUp.setDown(worldTicks <= 170);
			mc.options.keyJump.setDown(worldTicks > 170);
		}
		switch (worldTicks) {
			case 20 -> {
				look.setEnabled(true);
				flight.setEnabled(false);
				flight.settings().forEach(Setting::reset);
				shot(mc, "look-before");
				BuzClient.LOG.info("[prova] prima: giocatore yaw={} camera={} tipo={}", p.getYRot(), cameraYaw(mc), mc.options.getCameraType());
				look.debugHold(true);
			}
			case 25 -> look.turn(900, 100);
			case 30 -> {
				shot(mc, "look-active");
				BuzClient.LOG.info("[prova] durante: giocatore yaw={} camera={} tipo={}", p.getYRot(), cameraYaw(mc), mc.options.getCameraType());
				look.debugHold(false);
			}
			case 35 -> {
				BuzClient.LOG.info("[prova] dopo: giocatore yaw={} camera={} tipo={}", p.getYRot(), cameraYaw(mc), mc.options.getCameraType());
				server(mc, "gamemode creative @a");
				server(mc, "tp @a ~ ~40 ~");
			}
			case 50 -> p.onUpdateAbilities();
			case 90, 150, 210, 270 -> from = p.position();
			case 110, 170, 230, 290 -> {
				var d = p.position().subtract(from);
				BuzClient.LOG.info("[prova] volo tick {}: mod={} modo={} orizzontale={} verticale={} blocchi/s", worldTicks, flight.isEnabled(),
						mc.gameMode.getPlayerMode(), d.horizontalDistance(), d.y);
				switch (worldTicks) {
					case 110 -> flight.setEnabled(true);
					case 170 -> {
					}
					case 230 -> server(mc, "gamemode survival @a");
					default -> {
						mc.options.keyJump.setDown(false);
						mc.gui.setScreen(new BuzMenuScreen(null, look));
					}
				}
			}
			case 320 -> {
				shot(mc, "look-settings");
				mc.gui.setScreen(new BuzMenuScreen(null));
			}
			case 350 -> shot(mc, "look-menu");
			default -> {
			}
		}
	}

	private static void server(Minecraft mc, String cmd) {
		IntegratedServer server = mc.getSingleplayerServer();
		if (server != null) {
			server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd));
		}
	}

	/** Menu di Minecraft nello stile di BuzClient: ESC, multiplayer, opzioni e video. */
	private static void tickVanilla(Minecraft mc) {
		switch (worldTicks) {
			case 40 -> mc.gui.setScreen(new PauseScreen(true));
			case 70 -> shot(mc, "vanilla-pause");
			case 80 -> mc.gui.setScreen(new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(new PauseScreen(true)));
			case 120 -> shot(mc, "vanilla-multiplayer");
			case 130 -> mc.gui.setScreen(new net.minecraft.client.gui.screens.options.OptionsScreen(new PauseScreen(true), mc.options));
			case 160 -> shot(mc, "vanilla-options");
			case 170 -> mc.gui.setScreen(new net.minecraft.client.gui.screens.options.VideoSettingsScreen(new PauseScreen(true), mc, mc.options));
			case 200 -> shot(mc, "vanilla-video");
			case 210 -> mc.stop();
			default -> {
			}
		}
	}

	private static long measureStart;
	private static int reloads;
	private static java.util.concurrent.CompletableFuture<Void> reloading;

	/** Misura: tempo fino al titolo, poi tre ricaricamenti completi delle risorse (come F3+T). */
	private static void tickReload(Minecraft mc) {
		if (!started) {
			if (!(mc.gui.screen() instanceof BuzTitleScreen) || mc.gui.overlay() != null) {
				return;
			}
			started = true;
			BuzClient.LOG.info("[misura] titolo dopo {} ms dall'avvio della JVM",
					System.currentTimeMillis() - java.lang.management.ManagementFactory.getRuntimeMXBean().getStartTime());
		}
		if (reloading != null && !reloading.isDone()) {
			return;
		}
		if (reloading != null) {
			BuzClient.LOG.info("[misura] ricaricamento {} in {} ms", reloads, System.currentTimeMillis() - measureStart);
			reloading = null;
		}
		if (reloads == 3) {
			mc.stop();
			return;
		}
		reloads++;
		measureStart = System.currentTimeMillis();
		reloading = mc.reloadResourcePacks();
	}

	private static void tickMusic(Minecraft mc) {
		Module np = BuzClient.get().modules().get("now_playing");
		Setting<?> layout = np.setting("layout");
		switch (worldTicks) {
			case 20 -> {
				np.setEnabled(true);
				BuzClient.get().modules().get("lyrics_karaoke").setEnabled(true);
				IntegratedServer server = mc.getSingleplayerServer();
				if (server != null) {
					server.execute(() -> server.getCommands().performPrefixedCommand(
							server.createCommandSourceStack().withSuppressedOutput(), "time set 1000"));
				}
			}
			case 115 -> mc.gui.toastManager().clear();
			case 120 -> shot(mc, "music-hud");
			case 130 -> mc.gui.setScreen(new PauseScreen(true));
			case 140 -> {
				// solo movimento del mouse, nessun clic: non manda comandi al lettore
				double[] at = ((dev.buzclient.module.music.NowPlayingModule) np).debugNextButton(mc);
				var w = mc.getWindow();
				moveMouse(mc, w.handle(), at[0] * w.getScreenWidth() / w.getGuiScaledWidth(),
						at[1] * w.getScreenHeight() / w.getGuiScaledHeight(), 0, 0);
			}
			case 165 -> shot(mc, "music-pause");
			case 175 -> {
				mc.gui.setScreen(null);
				((ModeSetting) layout).set("compact");
			}
			case 200 -> {
				mc.gui.toastManager().clear();
				shot(mc, "music-compact");
			}
			case 210 -> {
				((ModeSetting) layout).set("card");
				mc.gui.setScreen(new BuzMenuScreen(null, np));
			}
			case 245 -> shot(mc, "music-menu");
			case 255 -> mc.gui.setScreen(new HudEditorScreen(null));
			case 290 -> shot(mc, "music-editor");
			case 300 -> mc.gui.setScreen(new BuzMenuScreen(null));
			case 340 -> mc.gui.setScreen(null);
			case 342 -> shot(mc, "closing-world");
			case 360 -> shot(mc, "closed-world");
			default -> {
			}
		}
	}

	private static int clickTicks;

	/** Simula un clic vero (MouseHandler) sul pulsante "Giocatore singolo" e registra cosa succede. */
	private static void clickTest(Minecraft mc) {
		if (!(mc.gui.screen() instanceof BuzTitleScreen) && clickTicks == 0) {
			return;
		}
		clickTicks++;
		if (clickTicks == 60) {
			var w = mc.getWindow();
			Screen s = mc.gui.screen();
			double gx = s.width / 2.0;
			double gy = s.height / 2.0 + 17; // primo pulsante
			double px = gx * w.getScreenWidth() / w.getGuiScaledWidth();
			double py = gy * w.getScreenHeight() / w.getGuiScaledHeight();
			BuzClient.LOG.info("[clicktest] screen={} overlay={} gui={}x{} click gui=({},{})", s.getClass().getSimpleName(),
					mc.gui.overlay(), s.width, s.height, gx, gy);
			moveMouse(mc, w.handle(), px, py, 0, 0);
			pressMouse(mc, w.handle(), new net.minecraft.client.input.MouseButtonInfo(dev.buzclient.render.MouseButtons.INPUT_LEFT, 0), 1);
			pressMouse(mc, w.handle(), new net.minecraft.client.input.MouseButtonInfo(dev.buzclient.render.MouseButtons.INPUT_LEFT, 0), 0);
			BuzClient.LOG.info("[clicktest] dopo il clic: screen={}", mc.gui.screen() == null ? null : mc.gui.screen().getClass().getSimpleName());
		}
		if (clickTicks == 80) {
			shot(mc, "clicktest");
			mc.stop();
		}
	}

	// ---------------------------------------------------------------- mouse finto per le prove automatiche

	private static void moveMouse(Minecraft mc, long window, double x, double y, double dx, double dy) {
		//? if >=26.1 {
		mc.mouseHandler.onMove(window, x, y, dx, dy);
		//?} else
		/*((dev.buzclient.mixin.MouseHandlerInvoker) mc.mouseHandler).buzclient$onMove(window, x, y);*/
	}

	private static void pressMouse(Minecraft mc, long window, net.minecraft.client.input.MouseButtonInfo button, int action) {
		//? if >=26.1 {
		mc.mouseHandler.onButton(window, button, action);
		//?} else
		/*((dev.buzclient.mixin.MouseHandlerInvoker) mc.mouseHandler).buzclient$onButton(window, button, action);*/
	}

	private static float cameraYaw(Minecraft mc) {
		//? if >=26.1 {
		return mc.gameRenderer.mainCamera().yRot();
		//?} else
		/*return mc.gameRenderer.getMainCamera().yRot();*/
	}
}
