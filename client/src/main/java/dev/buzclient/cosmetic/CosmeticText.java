package dev.buzclient.cosmetic;

import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;

/**
 * Lingua per nomi e rarità dei cosmetici. Ogni versione del gioco la imposta all'avvio: così i modelli non dipendono
 * da Minecraft e la 1.8.9 usa gli stessi file.
 */
public final class CosmeticText {
	/** Vero se il gioco è in italiano. */
	public static BooleanSupplier italian = () -> false;
	/** Traduce una chiave delle lingue del gioco. */
	public static UnaryOperator<String> translate = key -> key;

	private CosmeticText() {
	}
}
