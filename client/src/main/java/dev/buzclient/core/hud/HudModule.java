package dev.buzclient.core.hud;

import dev.buzclient.core.module.Category;
import dev.buzclient.core.module.Module;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.ColorSetting;
import dev.buzclient.core.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Modulo che disegna un elemento sull'HUD. Le sottoclassi implementano solo dimensioni e contenuto;
 * posizione, scala, sfondo e colore del testo sono gestiti qui in modo uniforme.
 */
public abstract class HudModule extends Module {
	/** Spaziatura interna fra bordo dello sfondo e contenuto, in pixel GUI. */
	protected static final int PADDING = 3;

	private final HudPosition position;
	protected final NumberSetting scale;
	protected final BoolSetting background;
	protected final ColorSetting backgroundColor;
	protected final ColorSetting textColor;
	protected final BoolSetting shadow;

	/** Vero mentre l'editor HUD è aperto: i moduli mostrano dati di esempio se non hanno dati reali. */
	private static boolean editing;

	public static boolean editing() {
		return editing;
	}

	public static void setEditing(boolean value) {
		editing = value;
	}

	protected HudModule(String id, boolean enabledByDefault, HudPosition defaultPosition) {
		this(id, enabledByDefault, defaultPosition, true);
	}

	protected HudModule(String id, boolean enabledByDefault, HudPosition defaultPosition, boolean backgroundByDefault) {
		this(id, Category.HUD, enabledByDefault, defaultPosition, backgroundByDefault);
	}

	protected HudModule(String id, Category category, boolean enabledByDefault, HudPosition defaultPosition,
			boolean backgroundByDefault) {
		super(id, category, enabledByDefault);
		this.position = defaultPosition;
		this.scale = add(new NumberSetting("scale", "buzclient.setting.scale", 1.0, 0.5, 3.0, 0.05));
		this.background = add(new BoolSetting("background", "buzclient.setting.background", backgroundByDefault));
		this.backgroundColor = add(new ColorSetting("background_color", "buzclient.setting.background_color", 0x8C14161E));
		this.textColor = add(new ColorSetting("text_color", "buzclient.setting.text_color", 0xFFFFFFFF));
		this.shadow = add(new BoolSetting("shadow", "buzclient.setting.shadow", true));
	}

	public final HudPosition position() {
		return position;
	}

	/**
	 * Se falso l'elemento non viene disegnato in gioco (es. nessun effetto attivo). Nell'editor HUD
	 * viene sempre disegnato, con dati di esempio.
	 */
	public boolean shouldRender(Minecraft mc) {
		return true;
	}

	/** Vero se il modulo disegna da sé lo sfondo (es. angoli arrotondati) invece del rettangolo standard. */
	protected boolean customBackground() {
		return false;
	}

	/** Larghezza del contenuto (senza padding e senza scala). */
	public abstract int contentWidth(Minecraft mc);

	/** Altezza del contenuto (senza padding e senza scala). */
	public abstract int contentHeight(Minecraft mc);

	/** Disegna il contenuto con origine (0,0) in alto a sinistra. {@code preview} = disegno nell'editor HUD. */
	protected abstract void renderContent(GuiGraphicsExtractor g, Minecraft mc, boolean preview);

	/** Font dei testi dell'elemento: Inter rasterizzato alla sua scala, così resta nitido a ogni dimensione. */
	protected net.minecraft.client.gui.Font font() {
		return dev.buzclient.gui.Theme.hud(scale.getFloat());
	}

	/** Dimensioni finali sullo schermo, in pixel GUI, incluse scala e padding. */
	public final int scaledWidth(Minecraft mc) {
		return Math.round((contentWidth(mc) + PADDING * 2) * scale.getFloat());
	}

	public final int scaledHeight(Minecraft mc) {
		return Math.round((contentHeight(mc) + PADDING * 2) * scale.getFloat());
	}

	/** Disegna l'elemento nella sua posizione. Chiamato da {@link HudRenderer}. */
	public final void render(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
		int screenW = mc.getWindow().getGuiScaledWidth();
		int screenH = mc.getWindow().getGuiScaledHeight();
		int x = position.resolveX(screenW, scaledWidth(mc));
		int y = position.resolveY(screenH, scaledHeight(mc));
		float s = scale.getFloat();

		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(s, s);
		if (background.get() && !customBackground()) {
			g.fill(0, 0, contentWidth(mc) + PADDING * 2, contentHeight(mc) + PADDING * 2, backgroundColor.argb());
		}
		g.pose().translate(PADDING, PADDING);
		renderContent(g, mc, preview);
		g.pose().popMatrix();
	}
}
