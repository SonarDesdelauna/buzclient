package dev.buzclient.gui;

import dev.buzclient.BuzClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Icone originali dei pulsanti (bianche, colorate al disegno). Si rigenerano con {@code tools/make_mod_icons.py}. */
public final class UiIcons {
	/** Logo ridotto per le dimensioni piccole: quello da 256 px rimpicciolito risulta sgranato. */
	public static final Identifier LOGO = ui("logo");
	public static final Identifier CLOSE = ui("close");
	public static final Identifier BACK = ui("back");
	public static final Identifier LEFT = ui("left");
	public static final Identifier RIGHT = ui("right");
	public static final Identifier EDIT = ui("edit");
	public static final Identifier SETTINGS = ui("settings");
	public static final Identifier LANGUAGE = ui("language");
	public static final Identifier THEME = ui("theme");

	public static final Identifier PLAY = ui("play");
	public static final Identifier PAUSE = ui("pause");
	public static final Identifier NEXT = ui("next");
	public static final Identifier PREVIOUS = ui("previous");
	public static final Identifier SHUFFLE = ui("shuffle");
	public static final Identifier REPEAT = ui("repeat");
	public static final Identifier REPEAT_ONE = ui("repeat_one");
	public static final Identifier NOTE = BuzClient.id("textures/mods/now_playing.png");
	/** Disco e anello pieni: un solo quad invece di decine di rettangoli. */
	public static final Identifier DISC = ui("disc");
	public static final Identifier RING = ui("ring");

	/** Lato in pixel dei file PNG. */
	private static final int TEXTURE_SIZE = 48;

	private UiIcons() {
	}

	private static Identifier ui(String name) {
		return BuzClient.id("textures/icons/" + name + ".png");
	}

	/** Disegna l'icona centrata esattamente su (cx, cy), lato {@code size} pixel GUI. */
	public static void draw(GuiGraphicsExtractor g, Identifier icon, float cx, float cy, int size, int color) {
		draw(g, icon, cx, cy, size, color, 1f, 0f);
	}

	/** Come sopra, ingrandita di {@code scale} e ruotata di {@code angle} radianti attorno al centro. */
	public static void draw(GuiGraphicsExtractor g, Identifier icon, float cx, float cy, int size, int color, float scale, float angle) {
		if ((color >>> 24) == 0 || scale <= 0) {
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		if (angle != 0) {
			g.pose().rotate(angle);
		}
		g.pose().scale(scale, scale);
		g.pose().translate(-size / 2f, -size / 2f);
		g.blit(RenderPipelines.GUI_TEXTURED, icon, 0, 0, 0f, 0f, size, size, TEXTURE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE, color);
		g.pose().popMatrix();
	}
}
