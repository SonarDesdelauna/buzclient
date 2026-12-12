package dev.buzclient.gui;

import dev.buzclient.Today;
import dev.buzclient.render.Render2D;
import java.util.Map;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.ServerReconfigScreen;

/**
 * Easter egg delle schermate di caricamento, cinque per ognuna. Sono disegnati a pixel con semplici rettangoli, così
 * funzionano anche mentre il gioco sta ancora caricando le texture; non rallentano né trattengono il caricamento.
 */
public final class LoadingEggs {
	/** Colori usati nei disegni: una lettera, un colore; il punto è trasparente. */
	private static final Map<Character, Integer> PALETTE = Map.ofEntries(
			Map.entry('w', 0xFFFFFF), Map.entry('k', 0x1B1B24), Map.entry('g', 0x4FAE45), Map.entry('G', 0x2F7A30), Map.entry('y', 0xFFC93C),
			Map.entry('o', 0xF08A24), Map.entry('r', 0xD8323A), Map.entry('R', 0x8E1B26), Map.entry('b', 0x3C82F0), Map.entry('B', 0x234A94),
			Map.entry('n', 0x7A4A2B), Map.entry('N', 0x4A2C1A), Map.entry('s', 0xE9B892), Map.entry('a', 0x9AA5B5), Map.entry('A', 0x5C6678),
			Map.entry('c', 0x52E0D8), Map.entry('C', 0x1E8F8C), Map.entry('p', 0xFF8FC7), Map.entry('v', 0xC25CFF), Map.entry('l', 0xC8E6FF));

	private static final String[] CREEPER = {"gGggggGg", "ggggGggg", "gkkggkkg", "gkkggkkg", "gggkkggg", "ggkkkkgg", "ggkkkkgg", "ggkggkgg", "gGgggggg", "ggggGggg", "gggggggG"};
	private static final String[] BEE_1 = {"...ll.....", "...lll....", "..kykyk...", ".ykykyky..", "kykykyykw.", ".ykykyyky.", "..kykyk..."};
	private static final String[] BEE_2 = {"..........", "..lllll...", "..kykyk...", ".ykykyky..", "kykykyykw.", ".ykykyyky.", "..kykyk..."};
	private static final String[] CAT = {"k...k.......k", "kkkkk......k.", "kgkgk......k.", "kkpkkkkkkkkk.", ".kkkkkkkkkkk.", "...kkkkkkkkk.", "...k.k..k.k.."};
	private static final String[] CAT_ASLEEP = {"k...k........", "kkkkkkkkkkk..", "kNkNkkkkkkkk.", "kkpkkkkkkkkkk", ".kkkkkkkkkkk."};
	private static final String[] CHICKEN_1 = {"..www....", ".wkwoo...", ".wwwrr...", "..wwwwwww", "..wwwwwww", "..wwwwww.", "...o..o..", "..oo.oo.."};
	private static final String[] CHICKEN_2 = {"..www....", ".wkwoo...", ".wwwrr...", "..wwwwwww", "..wwwwwww", "..wwwwww.", "....oo...", "...oooo.."};
	private static final String[] EGG = {".w.", "www", "www"};
	private static final String[] SLEIGH = {"n.n..........................", ".nn............rr............", ".nnn..........rrrw...........", "nkn.n.........wss............", "rnnnn.yyyyyyyy.www..bbb.gyg..", ".nnnnnn.......rrrrr.byb.yyy..",
			".nnnnnn....r.rrrrrrrbbb.gyg..", ".n.n.nn....rrrrrrrrrrrrrrrr..", ".n.n.n.n....RrrrrrrrrrrrrrR..", "............y..y......y..y...", "..........yyyyyyyyyyyyyyyyyy."};
	private static final String[] SLIME = {".gggggggg.", "gggggggggg", "gkkggggkkg", "gkkggggkkg", "gggggggggg", "gggggkkggg", "gggggggggg", ".gggggggg."};
	private static final String[] SLIME_FLAT = {"..gggggggggg..", "ggkkggggggkkgg", "gggggggkkggggg", "gggggggggggggg"};
	private static final String[] EYE = {"...CCCCC...", ".CCcccccCC.", ".CcccccccC.", "CcccccccccC", "CcccccccccC", "CcccccccccC", "CcccccccccC", "CcccccccccC", ".CcccccccC.", ".CCcccccCC.", "...CCCCC..."};
	private static final String[] PUPIL = {".k.", "kkk", "kkk", "kkk", ".k."};
	private static final String[] HEROBRINE = {"NNNNNNNN", "NNNNNNNN", "NssssssN", "ssssssss", "swwsswws", "sssnnsss", "ssnssnss", "ssnnnnss", "cccsscCc", "cccccCcc", "ccccccCc", "cccCcccc"};
	private static final String[] MINER_UP = {"....nnaa..", ".NNNN..aa.", ".Nsss...a.", ".ssks..n..", "..ss..n...", ".cccssn...", ".ccc......", ".ccc......", ".BBB......", ".B.B......", ".A.A......"};
	private static final String[] MINER_DOWN = {"..........", ".NNNN.....", ".Nsss.....", ".ssks.....", "..ss......", ".cccssnnna", ".ccc....aa", ".ccc...aa.", ".BBB......", ".B.B......", ".A.A......"};
	private static final String[] ORE = {"aaAaaaaa", "accaaaAa", "aacaacca", "aaaaaaca", "Aaccaaaa", "aaacaaAa", "aAaaacca", "aaaaaaaa"};
	private static final String[] DIAMOND = {".ccccc.", "cwcccCc", "ccccCCc", ".cccCc.", "..cCc..", "...c..."};
	private static final String[] PIGEON_1 = {"........aaa..", "..aa...aakay.", "..aaaaaaaaa..", "...aaaaaaa...", "....aaaaa....", "......wwwww..", "......wrrrw..", "......wwwww.."};
	private static final String[] PIGEON_2 = {"....aa..aaa..", "....aaaaakay.", "..aaaaaaaaa..", "aa.aaaaaaa...", "....aaaaa....", "......wwwww..", "......wrrrw..", "......wwwww.."};
	private static final String[] SNAIL = {"...nnnn...w.w", "..nNNNNn..s.s", ".nNnnnNn..sss", ".nNnNnNn..sks", ".nNnNNNn.ssss", "..nnnnn.sssss", "ssssssssssss."};
	private static final String[] PC = {"AAAAAAAAA", "AkkkkkkkA", "AkgkkkkkA", "AkkgkkkkA", "AkgkgggkA", "AkkkkkkkA", "AAAAAAAAA", "...AAA...", ".AAAAAAA."};
	private static final String[] ENDERMAN = {"kkkkkkkk", "kkkkkkkk", "kkkkkkkk", "vpvkkvpv", "kkkkkkkk", "kkkkkkkk", "..kkkk..", "kkkkkkkk", "k.kkkk.k", "k.kkkk.k", "k..kk..k"};
	private static final String[] TNT = {"rrRrrrRrrr", "rrRrrrRrrr", "wwwwwwwwww", "kkkwkwkkkw", "wkwwkkwkww", "wkwwkwwkww", "wwwwwwwwww", "rrRrrrRrrr", "rrRrrrRrrr"};
	private static final String[] GLASS = {"nnnnnnnnn", ".lyyyyyl.", ".llyyyll.", "..llyll..", "...lyl...", "..ll.ll..", ".ll...ll.", ".lllllll.", "nnnnnnnnn"};
	private static final String[] DANCE_1 = {"y........", "y........", "yy.ssss..", "..ssksks.", "...ssss..", "....bb..s", "....bbbb.", "....bb...", "...B..BBB", "...B.....", "...k....."};
	private static final String[] DANCE_2 = {"y........", "y........", "yy.ssss..", "..ssksks.", "...ssss..", ".s..bb...", "..bbbb...", "....bb...", "BBB..B...", ".....B...", ".....k..."};
	private static final String[] GHOST = {"..wwwww..", ".wwwwwww.", "wwkwwwkww", "wwkwwwkww", "wwwwwwwww", "wwwwkwwww", "wwwwwwwww", "wwwwwwwww", "w.ww.ww.w"};

	private static final String[] TIPS_IT = {
			"Sto contando i blocchi. Uno alla volta.", "Non scavare mai dritto sotto i piedi. Di nuovo.", "I creeper volevano solo un abbraccio.",
			"Convinco le galline a collaborare...", "Herobrine rimosso. Forse.", "Nascondo i diamanti dove non scavi.",
			"Il totem era nell'altra mano.", "Lucido i cristalli dell'End...", "Chi legge questo ha perso il gioco.", "Incarto gli ultimi regali..."};
	private static final String[] TIPS_EN = {
			"Counting blocks. One at a time.", "Never dig straight down. Again.", "Creepers just wanted a hug.",
			"Negotiating with the chickens...", "Removed Herobrine. Maybe.", "Hiding diamonds where you never dig.",
			"The totem was in the other hand.", "Polishing the End crystals...", "You just lost the game.", "Feeding the network packets."};

	/** Quanto Herobrine è visibile: sparisce quando ci si avvicina e torna con calma. */
	private static float herobrine = 1;
	private static long lastFrame;

	/** Solo per le prove visive: 1 = mondo, 2 = server, qualunque sia la schermata aperta. */
	public static int debug;

	private LoadingEggs() {
	}

	public static void register() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (isLoading(screen)) {
				ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> draw(g, s, mx, my));
			}
		});
	}

	private static boolean isLoading(Screen s) {
		return s instanceof LevelLoadingScreen || s instanceof ConnectScreen || s instanceof ServerReconfigScreen
				|| s instanceof GenericMessageScreen || s instanceof ProgressScreen;
	}

	private static double time() {
		return System.currentTimeMillis() % 86_400_000L / 1000.0;
	}

	// ------------------------------------------------------------------ disegno a pixel

	private static int width(String[] art) {
		return art[0].length();
	}

	/** Disegno con l'angolo in alto a sinistra in (x, y); {@code px} è il lato di un pixel. */
	private static void art(GuiGraphicsExtractor g, String[] art, float x, float y, float px, boolean flip, float alpha) {
		int a = Math.round(255 * Math.clamp(alpha, 0, 1));
		if (a <= 3) {
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(Render2D.snap(x), Render2D.snap(y));
		g.pose().scale(px, px);
		for (int row = 0; row < art.length; row++) {
			String line = art[row];
			int n = line.length();
			for (int c = 0; c < n; ) {
				char ch = line.charAt(c);
				int end = c + 1;
				while (end < n && line.charAt(end) == ch) {
					end++;
				}
				if (ch != '.') {
					g.fill(flip ? n - end : c, row, flip ? n - c : end, row + 1, a << 24 | PALETTE.get(ch));
				}
				c = end;
			}
		}
		g.pose().popMatrix();
	}

	private static void dot(GuiGraphicsExtractor g, double x, double y, float size, int rgb, float alpha) {
		int a = Math.round(255 * Math.clamp(alpha, 0, 1));
		g.pose().pushMatrix();
		g.pose().translate((float) x, (float) y);
		g.pose().scale(size, size);
		g.fill(0, 0, 1, 1, a << 24 | rgb);
		g.pose().popMatrix();
	}

	private static boolean near(double mx, double my, double x, double y, double d) {
		return Math.hypot(mx - x, my - y) < d;
	}

	private static float px(int h) {
		return Math.max(2, Math.round(h / 190f));
	}

	private static float mod(double v, double size) {
		return (float) (v - Math.floor(v / size) * size);
	}

	// ------------------------------------------------------------------ avvio del gioco (logo Mojang)

	/** La barra di avanzamento va da {@code barX0} a {@code barX1}, con il bordo alto a {@code barY}. */
	public static void drawStartup(GuiGraphicsExtractor g, int w, int h, int mx, int my, int barX0, int barX1, int barY, float progress, float alpha) {
		double t = time();
		float p = px(h);
		// 1. il ballerino fa la L in cima alla barra
		float dx = barX0 + (barX1 - barX0) * progress;
		float hop = (float) Math.abs(Math.sin(t * 7)) * 3;
		String[] dance = (int) (t * 7 / Math.PI) % 2 == 0 ? DANCE_1 : DANCE_2;
		art(g, dance, dx - width(dance) * p / 2, barY - dance.length * p - hop, p, false, alpha);
		// 2. il creeper spunta dal basso e si abbassa se ci si avvicina
		float cx = w * 0.12f;
		float up = Math.clamp((float) Math.sin(t * 0.8) * 1.6f + 0.5f, 0, 1);
		if (near(mx, my, cx + 4 * p, h, 70)) {
			up *= 0.15f;
		}
		art(g, CREEPER, cx, h - CREEPER.length * p * 1.5f * up, p * 1.5f, false, alpha);
		// 3. l'ape attraversa lo schermo lasciando la scia
		float bx = mod(t * 46, w + 160) - 80;
		for (int i = 0; i < 12; i++) {
			double q = bx - 8 - i * 7;
			dot(g, q, h * 0.2 + 12 * Math.sin(q * 0.045) + 8, 2, 0xFFFFFF, alpha * (0.7f - i * 0.055f));
		}
		art(g, t * 18 % 2 < 1 ? BEE_1 : BEE_2, bx, h * 0.2f + 12 * (float) Math.sin(bx * 0.045), p, false, alpha);
		// 4. a dicembre passa la slitta, altrimenti una gallina che depone le uova
		if (Today.get().getMonthValue() == 12) {
			float sx = w + 40 - mod(t * 34 + 90, w + 260);
			art(g, SLEIGH, sx, h * 0.08f + 6 * (float) Math.sin(t * 1.5), p, false, alpha);
		} else {
			chicken(g, w, h, t, p, alpha);
		}
		// 5. il gatto dorme nell'angolo e si sveglia col mouse
		cat(g, w - 18 * p, h, mx, my, t, p, alpha);
	}

	private static void chicken(GuiGraphicsExtractor g, int w, int h, double t, float p, float alpha) {
		float x = mod(t * 20, w + 60) - 30;
		for (int i = 1; i < 6; i++) {
			float ex = (float) Math.floor(x / 46) * 46 - i * 46 + 30;
			art(g, EGG, ex, h - 3 * p, p, false, alpha);
		}
		art(g, t * 6 % 2 < 1 ? CHICKEN_1 : CHICKEN_2, x, h - 8 * p, p, true, alpha);
	}

	private static void cat(GuiGraphicsExtractor g, float x, int h, int mx, int my, double t, float p, float alpha) {
		boolean awake = near(mx, my, x + 6 * p, h - 4 * p, 60);
		String[] cat = awake ? CAT : CAT_ASLEEP;
		art(g, cat, x, h - cat.length * p, p, false, alpha);
		if (awake) {
			return;
		}
		for (int i = 0; i < 3; i++) {
			float q = mod(t * 0.5 + i / 3.0, 1);
			float zx = x + 2 * p + q * 14 + 3 * (float) Math.sin(q * 9);
			float zy = h - cat.length * p - 6 - q * 26;
			float s = 0.8f + q;
			float a = alpha * (1 - q);
			dot(g, zx, zy, s, 0xFFFFFF, a);
			dot(g, zx + s, zy, s, 0xFFFFFF, a);
			dot(g, zx + 2 * s, zy, s, 0xFFFFFF, a);
			dot(g, zx + s, zy + s, s, 0xFFFFFF, a);
			dot(g, zx, zy + 2 * s, s, 0xFFFFFF, a);
			dot(g, zx + s, zy + 2 * s, s, 0xFFFFFF, a);
			dot(g, zx + 2 * s, zy + 2 * s, s, 0xFFFFFF, a);
		}
	}

	// ------------------------------------------------------------------ altre schermate

	private static void draw(GuiGraphicsExtractor g, Screen s, int mx, int my) {
		double t = time();
		float p = px(s.height);
		if (s instanceof LevelLoadingScreen || debug == 1) {
			drawWorld(g, s.width, s.height, mx, my, t, p);
		} else if (s instanceof ConnectScreen || s instanceof ServerReconfigScreen || debug == 2) {
			drawConnect(g, s.width, s.height, mx, my, t, p);
		} else {
			drawMessage(g, s.width, s.height, mx, my, t, p);
		}
	}

	private static void tip(GuiGraphicsExtractor g, int w, int y, double t, int offset) {
		String[] tips = Minecraft.getInstance().options.languageCode.startsWith("it") ? TIPS_IT : TIPS_EN;
		double slot = t / 3.5;
		float q = mod(slot, 1);
		float a = Math.min(1, Math.min(q, 1 - q) * 8);
		Font font = Theme.font();
		String tip = tips[(int) ((long) slot * 7 + offset) % tips.length];
		Render2D.label(g, font, tip, w / 2f, y, 1f, 0f, Math.round(230 * a) << 24 | 0xFFE9B0);
	}

	/** Caricamento del mondo. */
	private static void drawWorld(GuiGraphicsExtractor g, int w, int h, int mx, int my, double t, float p) {
		// 1. l'occhio dell'End segue il mouse
		float ex = w - 16 - 11 * p;
		float ey = 16 + 3 * (float) Math.sin(t * 1.6);
		art(g, EYE, ex, ey, p, false, 1);
		double a = Math.atan2(my - ey - 5.5 * p, mx - ex - 5.5 * p);
		double d = Math.min(2.6, Math.hypot(my - ey - 5.5 * p, mx - ex - 5.5 * p) / 30);
		art(g, PUPIL, ex + (4 + (float) (Math.cos(a) * d)) * p, ey + (3 + (float) (Math.sin(a) * d)) * p, p, false, 1);
		// 2. Herobrine sparisce se lo si avvicina
		long now = System.currentTimeMillis();
		float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
		lastFrame = now;
		boolean seen = near(mx, my, 14 + 4 * p, h * 0.42, 80);
		herobrine = Math.clamp(herobrine + (seen ? -dt * 5 : dt * 0.25f), 0, 1);
		art(g, HEROBRINE, 14, h * 0.42f - 6 * p, p, false, herobrine * 0.6f);
		// 3. il minatore picchia sul minerale, che alla fine molla un diamante
		double cycle = t % 4.5;
		boolean hit = cycle < 3 && cycle * 4 % 1 > 0.5;
		float gy = h - 11 * p;
		art(g, hit ? MINER_DOWN : MINER_UP, 18, gy, p, false, 1);
		float ox = 18 + 11 * p;
		if (cycle < 3) {
			art(g, ORE, ox + (hit ? 1 : 0), h - 8 * p, p, false, 1);
			int cracks = (int) (cycle * 4);
			for (int i = 0; i < cracks; i++) {
				dot(g, ox + (i * 5 % 8) * p, h - (1 + i * 3 % 8) * p, p, 0x15151C, 0.8f);
			}
		} else {
			float q = (float) (cycle - 3);
			art(g, DIAMOND, ox, h - 7 * p - 16 * (float) Math.abs(Math.sin(q * 4)) * Math.max(0, 1 - q), p, false, Math.min(1, (1.5f - q) * 4));
		}
		// 4. lo slime saltella lungo il bordo
		float sx = mod(-t * 24, w + 40) - 20;
		float jump = (float) Math.sin(t * 5);
		String[] slime = jump < 0 ? SLIME_FLAT : SLIME;
		art(g, slime, sx - width(slime) * p / 2 + 5 * p, h - slime.length * p - Math.max(0, jump) * 18, p, false, 0.92f);
		// 5. frasi
		tip(g, w, Math.round(h - 8 * p - 32), t, 0);
	}

	/** Collegamento a un server. */
	private static void drawConnect(GuiGraphicsExtractor g, int w, int h, int mx, int my, double t, float p) {
		// 1. due computer e un cavo con i pacchetti, che il gatto ogni tanto tira
		float y = h - 10 * p;
		float x0 = 14;
		float x1 = w - 14 - 9 * p;
		art(g, PC, x0, y, p, false, 1);
		art(g, PC, x1, y, p, true, 1);
		float from = x0 + 9 * p;
		float cx = from + (x1 - from) * 0.3f;
		float pull = Math.max(0, (float) Math.sin(t * 0.9)) * 8;
		for (float x = from; x < x1; x += 3) {
			float sag = pull * Math.max(0, 1 - Math.abs(x - cx) / 50);
			dot(g, x, h - 4 - sag, 3, 0x2A3040, 1);
		}
		for (int i = 0; i < 5; i++) {
			float q = mod(t * 0.28 + i / 5.0, 1);
			float x = from + (x1 - from) * q;
			float sag = pull * Math.max(0, 1 - Math.abs(x - cx) / 50);
			dot(g, x, h - 5 - sag, 4, i % 2 == 0 ? 0x55E08A : 0xFFC93C, 1);
		}
		art(g, CAT, cx - 2 * p, h - 7 * p - pull, p, false, 1);
		// 2. il piccione viaggiatore
		float bx = mod(t * 40, w + 120) - 60;
		art(g, t * 9 % 2 < 1 ? PIGEON_1 : PIGEON_2, bx, h * 0.12f + 8 * (float) Math.sin(t * 2), p, false, 1);
		// 3. la lumaca del ping: se la si guarda si ferma
		float lx = mod(t * 3.2, w + 60) - 30;
		art(g, SNAIL, lx, h - 11 * p - 7 * p, p, false, 1);
		String ping = near(mx, my, lx + 6 * p, h - 14 * p, 40) ? "999 ms" : "ping";
		Render2D.label(g, Theme.font(), ping, lx + 6 * p, h - 18 * p - 7, 1f, 0f, 0xFFDDE1EA);
		// 4. l'enderman si teletrasporta, soprattutto se lo si fissa
		int jumpSlot = (int) (t / 4);
		if (near(mx, my, enderX(jumpSlot, w), h * 0.45, 46)) {
			jumpSlot++;
		}
		float enx = enderX(jumpSlot, w);
		art(g, ENDERMAN, enx - 4 * p, h * 0.45f - 5 * p, p, false, 0.95f);
		for (int i = 0; i < 8; i++) {
			float q = mod(t * 0.9 + i / 8.0, 1);
			dot(g, enx + Math.sin(i * 2.4 + t) * 8 * p, h * 0.45 + (0.5 - q) * 16 * p, p * 0.7f, 0xC25CFF, 1 - q);
		}
		// 5. frasi
		tip(g, w, 16, t, 3);
	}

	private static float enderX(int slot, int w) {
		float q = mod(slot * 0.618, 1) * 0.16f + 0.05f;
		return slot % 2 == 0 ? w * q : w * (1 - q);
	}

	/** Salvataggio, uscita dal mondo e altri messaggi. */
	private static void drawMessage(GuiGraphicsExtractor g, int w, int h, int mx, int my, double t, float p) {
		// 1. la clessidra che si capovolge
		float turn = mod(t / 3, 1);
		g.pose().pushMatrix();
		g.pose().translate(w / 2f, h * 0.24f);
		g.pose().rotate((float) Math.PI * Math.clamp((turn - 0.8f) * 5, 0, 1));
		art(g, GLASS, -4.5f * p, -4.5f * p, p, false, 1);
		g.pose().popMatrix();
		// 2. il gatto che dorme
		cat(g, w - 18 * p, h, mx, my, t, p, 1);
		// 3. la TNT: la miccia finisce ma escono coriandoli
		float ty = h - 9 * p;
		double fuse = t % 6;
		if (fuse < 4) {
			art(g, TNT, 20, ty, p, false, 1);
			dot(g, 20 + 5 * p, ty - 3 * p, p, 0x3A3A44, 1);
			dot(g, 20 + 5 * p, ty - 2 * p, p, 0x3A3A44, 1);
			dot(g, 20 + 5 * p, ty - p, p, 0x3A3A44, 1);
			if (t * 10 % 2 < 1) {
				dot(g, 20 + 4.5f * p, ty - (4 - (float) fuse * 0.8f) * p, p * 2, 0xFFC93C, 1);
			}
		} else {
			float q = (float) (fuse - 4) / 2;
			int[] colors = {0xFF5D6E, 0xFFC63C, 0x55E08A, 0x5AB8FF, 0xFF85D8};
			for (int i = 0; i < 26; i++) {
				double a = -Math.PI * (i + 0.5) / 26;
				double v = 60 + 50 * mod(i * 0.618, 1);
				dot(g, 20 + 5 * p + Math.cos(a) * v * q, ty + 4 * p + Math.sin(a) * v * q * 1.4 + 70 * q * q, p, colors[i % 5], 1 - q);
			}
		}
		// 4. il fantasma di BuzClient scappa dal mouse
		float gx = w * 0.82f + 20 * (float) Math.sin(t * 0.7);
		float gy = h * 0.3f + 14 * (float) Math.sin(t * 1.1);
		double away = Math.max(0, 90 - Math.hypot(mx - gx, my - gy));
		double a = Math.atan2(gy - my, gx - mx);
		art(g, GHOST, gx + (float) (Math.cos(a) * away) - 4 * p, gy + (float) (Math.sin(a) * away) - 4 * p, p, false, 0.75f);
		// 5. frasi
		tip(g, w, h - 24, t, 6);
	}
}
