package dev.buzclient.gui;

import dev.buzclient.BuzClient;
import dev.buzclient.module.client.ClientSettingsModule;
import dev.buzclient.render.Colors;

/** Palette della GUI di BuzClient: neri e grigi. L'accento (bianco di base) è personalizzabile dalle impostazioni. */
public final class Theme {
	public static final int TEXT = 0xFFF2F2F2;
	public static final int MUTED = 0xFFA6A6A6;
	public static final int FAINT = 0xFF737373;
	public static final int SURFACE = 0x14FFFFFF;
	public static final int SURFACE_HOVER = 0x24FFFFFF;
	public static final int SURFACE_ACTIVE = 0x33FFFFFF;
	public static final int EDGE = 0x1CFFFFFF;
	public static final int ON = 0xFF4ADE80;
	public static final int OFF = 0xFFEF4444;
	public static final int SHADOW = 0x80000000;
	public static final int DEFAULT_ACCENT = 0xFFEDEDED;

	private Theme() {
	}

	private static ClientSettingsModule settings() {
		BuzClient c = BuzClient.get();
		return c == null ? null : c.clientSettings();
	}

	public static int accent() {
		ClientSettingsModule s = settings();
		return s == null ? DEFAULT_ACCENT : Colors.withAlpha(s.accent.argb(), 255);
	}

	/** Sfondo dei pannelli: nero quasi opaco, opacità regolabile. */
	public static int panel() {
		ClientSettingsModule s = settings();
		float opacity = s == null ? 0.92f : s.menuOpacity.getFloat();
		return Colors.withAlpha(0x0A0A0B, Math.round(255 * opacity));
	}

	public static int header() {
		return Colors.withAlpha(0x111112, Colors.alpha(panel()));
	}

	/** Sfondo scuro dei piccoli riquadri (avvisi, etichette sopra i moduli). */
	public static final int TOOLTIP = 0xE0121213;

	private static final int MAX_DENSITY = 8;
	private static final java.util.Map<Integer, net.minecraft.network.chat.FontDescription> INTER = new java.util.HashMap<>();
	private static final java.util.Map<Float, net.minecraft.client.gui.Font> DENSITY_FONTS = new java.util.HashMap<>();

	/**
	 * Densità disponibile più vicina a {@code pxPerUnit} (pixel fisici per unità di testo): passi di 0,25 fino a 4,
	 * poi di 0,5. Ogni densità ha il suo file in {@code assets/buzclient/font}.
	 */
	public static float density(float pxPerUnit) {
		float q = pxPerUnit < 4 ? Math.round(pxPerUnit * 4) / 4f : Math.round(pxPerUnit * 2) / 2f;
		return Math.clamp(q, 1f, MAX_DENSITY);
	}

	private static net.minecraft.network.chat.FontDescription inter(float density) {
		return INTER.computeIfAbsent(Math.round(density * 100), k -> new net.minecraft.network.chat.FontDescription.Resource(
				net.minecraft.resources.Identifier.fromNamespaceAndPath("buzclient", "inter_" + k)));
	}

	public static boolean interEnabled() {
		ClientSettingsModule s = settings();
		return s == null || s.interFont.get();
	}

	/** Inter rasterizzato a una densità precisa (vedi {@link #density}), per testo disegnato 1:1 sui pixel fisici. */
	public static net.minecraft.client.gui.Font fontAtDensity(float density) {
		return DENSITY_FONTS.computeIfAbsent(density, d -> createFont(() -> d));
	}

	/**
	 * Font dell'interfaccia di BuzClient: Inter (OFL) con ripiego sul font di Minecraft per i simboli mancanti.
	 * Il testo di gioco (chat, HUD vanilla) resta invariato. Si può disattivare dalle impostazioni.
	 */
	public static net.minecraft.client.gui.Font font() {
		return font(1f);
	}

	/**
	 * Font per testo disegnato con scala {@code textScale}. I caratteri vengono rasterizzati alla dimensione
	 * esatta in pixel fisici (GUI scale × scala del testo), così ogni pixel del carattere cade su un pixel dello schermo.
	 */
	public static net.minecraft.client.gui.Font font(float textScale) {
		if (!interEnabled()) {
			return net.minecraft.client.Minecraft.getInstance().font;
		}
		return fontAtDensity(density(net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale() * textScale));
	}

	private static net.minecraft.client.gui.Font createFont(java.util.function.Supplier<Float> density) {
		return new net.minecraft.client.gui.Font(new net.minecraft.client.gui.Font.Provider() {
			private net.minecraft.client.gui.Font.Provider base() {
				// letto ogni volta: dopo un ricaricamento delle risorse il font di Minecraft cambia
				return ((dev.buzclient.mixin.FontAccessor) net.minecraft.client.Minecraft.getInstance().font).buzclient$provider();
			}

			@Override
			public net.minecraft.client.gui.GlyphSource glyphs(net.minecraft.network.chat.FontDescription d) {
				if (!net.minecraft.network.chat.FontDescription.DEFAULT.equals(d)) {
					return base().glyphs(d);
				}
				return base().glyphs(inter(density.get()));
			}

			@Override
			public net.minecraft.client.gui.font.glyphs.EffectGlyph effect() {
				return base().effect();
			}
		});
	}

	/** Testo di Minecraft con Inter: solo se Inter è acceso e lo è anche "testo nitido in tutto il gioco". */
	public static boolean smoothGameFont() {
		ClientSettingsModule s = settings();
		return s != null && s.interFont.get() && s.smoothGameFont.get();
	}

	/** Inter alla densità della scala della GUI, per il testo di Minecraft. */
	public static net.minecraft.network.chat.FontDescription gameFont() {
		return inter(density(net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale()));
	}

	/** Vero per i font Inter di BuzClient (non per quello di Minecraft). */
	public static boolean isInter(net.minecraft.client.gui.Font font) {
		return DENSITY_FONTS.containsValue(font);
	}

	/** Font dell'HUD: Inter nitido alla scala dell'elemento, o quello di Minecraft se Inter è spento. */
	public static net.minecraft.client.gui.Font hud(float scale) {
		return font(scale);
	}

	public static boolean blur() {
		ClientSettingsModule s = settings();
		return s == null || s.blur.get();
	}

	public static boolean animations() {
		ClientSettingsModule s = settings();
		return s == null || s.animations.get();
	}
}
