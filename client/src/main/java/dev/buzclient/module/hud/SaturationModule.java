package dev.buzclient.module.hud;

import dev.buzclient.core.module.Category;
import dev.buzclient.core.module.Module;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.ColorSetting;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Mostra la saturazione sopra la barra della fame di Minecraft (riempimento dorato da destra)
 * e, a scelta, il valore numerico di fame e saturazione accanto alla barra.
 */
public final class SaturationModule extends Module {
	private static final int ICONS = 10;

	private final ColorSetting color;
	private final BoolSetting showNumbers;

	public SaturationModule() {
		super("saturation", Category.HUD, false);
		this.color = add(new ColorSetting("overlay_color", "buzclient.setting.overlay_color", 0x99FFD23C));
		this.showNumbers = add(new BoolSetting("show_numbers", "buzclient.setting.show_numbers", false));
	}

	/** Quanto dell'icona {@code index} (0 = la più a destra) è coperto dalla saturazione, da 0 a 1. */
	static float iconFill(float saturation, int index) {
		return Math.clamp((saturation - index * 2f) / 2f, 0f, 1f);
	}

	/** Chiamato dall'elemento HUD agganciato dopo la barra della fame. */
	public void render(GuiGraphicsExtractor g, Minecraft mc) {
		if (!isEnabled() || mc.player == null || mc.gameMode == null || !mc.gameMode.canHurtPlayer()
				|| mc.gui.hud.isHidden() || !(mc.getCameraEntity() instanceof Player player)) {
			return;
		}
		// con una cavalcatura che ha vita, Minecraft mostra la sua vita al posto della fame
		Entity vehicle = player.getVehicle();
		if (vehicle instanceof LivingEntity living && living.showVehicleHealth()) {
			return;
		}
		float saturation = player.getFoodData().getSaturationLevel();
		int xRight = g.guiWidth() / 2 + 91;
		int y = g.guiHeight() - 39;
		int c = color.argb();
		for (int i = 0; i < ICONS; i++) {
			float fill = iconFill(saturation, i);
			if (fill <= 0f) {
				break;
			}
			int x = xRight - i * 8 - 9;
			int w = Math.max(1, Math.round(7 * fill));
			// riempie da destra verso sinistra, dentro il bordo dell'icona
			g.fill(x + 8 - w, y + 1, x + 8, y + 8, c);
		}
		if (showNumbers.get()) {
			String s = String.format(Locale.ROOT, "%d | %.1f", player.getFoodData().getFoodLevel(), saturation);
			g.text(dev.buzclient.gui.Theme.font(), s, xRight + 3, y + 1, 0xFFFFFFFF, true);
		}
	}
}
