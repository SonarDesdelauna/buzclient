package dev.buzclient.core.module;

/** Categorie mostrate nella sidebar del menu. */
public enum Category {
	HUD("hud"),
	PVP("pvp"),
	VISUAL("visual"),
	UTILITY("utility"),
	MUSIC("music"),
	PERFORMANCE("performance"),
	/** Impostazioni del client stesso: mostrate nella scheda "Impostazioni", non nella griglia delle mod. */
	CLIENT("client");

	/** Categorie visibili come filtri nella griglia delle mod. */
	public static final Category[] MOD_CATEGORIES = {HUD, PVP, VISUAL, UTILITY, MUSIC, PERFORMANCE};

	private final String id;

	Category(String id) {
		this.id = id;
	}

	public String id() {
		return id;
	}

	public String translationKey() {
		return "buzclient.category." + id;
	}
}
