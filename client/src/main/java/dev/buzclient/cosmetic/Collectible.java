package dev.buzclient.cosmetic;

/** Oggetto della collezione: un cosmetico o un balletto. */
public sealed interface Collectible permits Cosmetic, Emote {
	String id();

	String italian();

	String english();

	Rarity rarity();

	default String displayName() {
		return CosmeticText.italian.getAsBoolean() ? italian() : english();
	}
}
