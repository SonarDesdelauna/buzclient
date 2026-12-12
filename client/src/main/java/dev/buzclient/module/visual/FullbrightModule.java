package dev.buzclient.module.visual;

import dev.buzclient.core.module.Category;
import dev.buzclient.core.module.Module;

/** Fullbright: illumina tutto, come la Visione notturna, senza cambiare la luminosità del gioco. */
public final class FullbrightModule extends Module {
	private static FullbrightModule instance;
	private static boolean last;

	public FullbrightModule() {
		super("fullbright", Category.VISUAL, false);
		instance = this;
	}

	public static boolean active() {
		return instance != null && instance.isEnabled();
	}

	/** Vero una volta quando lo stato cambia, per far ricalcolare la luce. */
	public static boolean changed(boolean now) {
		boolean c = now != last;
		last = now;
		return c;
	}
}
