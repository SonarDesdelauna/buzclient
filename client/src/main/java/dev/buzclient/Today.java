package dev.buzclient;

import java.time.LocalDate;
import net.fabricmc.loader.api.FabricLoader;

/** Data di oggi per temi e calendario. In sviluppo si può fingerne un'altra con {@code BUZ_DEBUG_DATE=2026-12-25}. */
public final class Today {
	private static final LocalDate FAKE = fake();

	private Today() {
	}

	private static LocalDate fake() {
		String v = System.getenv("BUZ_DEBUG_DATE");
		return v != null && FabricLoader.getInstance().isDevelopmentEnvironment() ? LocalDate.parse(v) : null;
	}

	public static LocalDate get() {
		return FAKE != null ? FAKE : LocalDate.now();
	}
}
