package dev.buzclient.module.visual;

import com.mojang.blaze3d.platform.InputConstants;
import dev.buzclient.core.module.Category;
import dev.buzclient.core.module.Module;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.KeySetting;
import dev.buzclient.core.setting.ModeSetting;
import dev.buzclient.core.setting.NumberSetting;
import java.util.List;
import net.minecraft.client.Minecraft;

/** Zoom: stringe il campo visivo finché il tasto è premuto. La rotellina cambia l'ingrandimento. */
public final class ZoomModule extends Module {
	private static final double MAX = 30;
	private static ZoomModule instance;

	private final KeySetting key;
	private final ModeSetting mode;
	private final NumberSetting level;
	private final BoolSetting smooth;
	private final BoolSetting scroll;
	private final BoolSetting slowMouse;

	private boolean active;
	private boolean keyWasDown;
	/** Ingrandimento scelto per questo zoom, anche con la rotellina. */
	private double target = 1;
	private double current = 1;
	private long last = System.nanoTime();
	/** Solo per i test visivi in sviluppo: simula il tasto tenuto premuto. */
	private boolean debugHold;

	public ZoomModule() {
		super("zoom", Category.VISUAL, true);
		instance = this;
		this.key = add(new KeySetting("zoom_key", "buzclient.setting.zoom_key", InputConstants.KEY_C));
		this.mode = add(new ModeSetting("zoom_mode", "buzclient.setting.zoom_mode", "hold", List.of("hold", "toggle")));
		this.level = add(new NumberSetting("zoom_level", "buzclient.setting.zoom_level", 4, 1.5, 10, 0.5));
		this.smooth = add(new BoolSetting("zoom_smooth", "buzclient.setting.zoom_smooth", true));
		this.scroll = add(new BoolSetting("zoom_scroll", "buzclient.setting.zoom_scroll", true));
		this.slowMouse = add(new BoolSetting("zoom_slow_mouse", "buzclient.setting.zoom_slow_mouse", true));
	}

	public static ZoomModule get() {
		return instance;
	}

	public void debugHold(boolean value) {
		debugHold = value;
	}

	/** Chiamato a ogni fotogramma, prima di calcolare il campo visivo. */
	public void update(Minecraft mc) {
		boolean usable = isEnabled() && mc.player != null && mc.gui.screen() == null;
		boolean down = usable && (debugHold || key.get() != KeySetting.NONE && InputConstants.isKeyDown(key.get()));
		if (!usable) {
			active = false;
			// un tasto già premuto quando si chiude un menu non deve far ripartire lo zoom da solo
			keyWasDown = true;
		} else {
			boolean pressed = down && !keyWasDown;
			keyWasDown = down;
			boolean before = active;
			active = "toggle".equals(mode.get()) ? active ^ pressed : pressed || active && down;
			if (active && !before) {
				target = level.get();
			}
		}
		long now = System.nanoTime();
		double dt = Math.min(0.1, (now - last) / 1e9);
		last = now;
		current = step(current, active ? target : 1, smooth.get() ? dt : Double.POSITIVE_INFINITY);
	}

	/** Si avvicina in scala logaritmica: passare da 1x a 2x e da 4x a 8x dura uguale. */
	static double step(double current, double target, double dt) {
		double next = current * Math.pow(target / current, 1 - Math.exp(-dt * 16));
		return Math.abs(next / target - 1) < 0.002 ? target : next;
	}

	public float fov(float fov) {
		return current == 1 ? fov : zoomed(fov, current);
	}

	/** Campo visivo che ingrandisce davvero {@code zoom} volte ciò che sta al centro. */
	static float zoomed(float fov, double zoom) {
		return (float) Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(fov) / 2) / zoom));
	}

	/** Moltiplicatore del movimento del mouse: zoomando la mira resta precisa. */
	public double mouse() {
		return slowMouse.get() ? 1 / current : 1;
	}

	/** Rotellina durante lo zoom; false se deve cambiare slot come sempre. */
	public boolean scrolled(double amount) {
		if (!active || !scroll.get()) {
			return false;
		}
		target = Math.clamp(target * Math.pow(1.2, amount), 1.2, MAX);
		return true;
	}

	@Override
	protected void onDisable() {
		active = false;
		current = 1;
	}
}
