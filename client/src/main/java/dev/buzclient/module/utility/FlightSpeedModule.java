package dev.buzclient.module.utility;

import dev.buzclient.core.module.Category;
import dev.buzclient.core.module.Module;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Velocità di volo in creativa e spettatore. In sopravvivenza e avventura non fa nulla, nemmeno se il server
 * concede il volo: lì sarebbe un vantaggio scorretto.
 */
public final class FlightSpeedModule extends Module {
	private static FlightSpeedModule instance;

	private final NumberSetting horizontal;
	private final NumberSetting vertical;
	private final BoolSetting onlySprinting;

	public FlightSpeedModule() {
		super("flight_speed", Category.UTILITY, false);
		instance = this;
		this.horizontal = add(new NumberSetting("flight_horizontal", "buzclient.setting.flight_horizontal", 2, 0.25, 8, 0.25));
		this.vertical = add(new NumberSetting("flight_vertical", "buzclient.setting.flight_vertical", 2, 0.25, 8, 0.25));
		this.onlySprinting = add(new BoolSetting("flight_only_sprinting", "buzclient.setting.flight_only_sprinting", false));
	}

	private static boolean applies(Object player) {
		FlightSpeedModule m = instance;
		return m != null && m.isEnabled() && player instanceof LocalPlayer p && p == Minecraft.getInstance().player
				&& p.getAbilities().flying && (p.isCreative() || p.isSpectator())
				&& (!m.onlySprinting.get() || p.isSprinting());
	}

	/** Moltiplicatore della velocità orizzontale per questo giocatore, 1 = normale. */
	public static float horizontal(Object player) {
		return applies(player) ? instance.horizontal.getFloat() : 1f;
	}

	public static float vertical(Object player) {
		return applies(player) ? instance.vertical.getFloat() : 1f;
	}
}
