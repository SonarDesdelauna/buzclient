package dev.buzclient.cosmetic;

import java.util.Locale;

/** Grado di cosmetici e balletti, dal più comune al più raro. */
public enum Rarity {
	COMMON(0xFF9FB0C3), RARE(0xFF3FA7FF), EPIC(0xFFB45CFF), LEGENDARY(0xFFFFB627), MYTHIC(0xFFFF4163);

	public final int color;

	Rarity(int color) {
		this.color = color;
	}

	public String label() {
		return CosmeticText.translate.apply("buzclient.rarity." + name().toLowerCase(Locale.ROOT));
	}
}
