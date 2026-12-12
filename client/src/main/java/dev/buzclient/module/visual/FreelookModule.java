package dev.buzclient.module.visual;

import com.mojang.blaze3d.platform.InputConstants;
import dev.buzclient.core.module.Category;
import dev.buzclient.core.module.Module;
import dev.buzclient.core.setting.KeySetting;
import dev.buzclient.core.setting.ModeSetting;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Freelook: con il tasto premuto la telecamera passa in terza persona e gira attorno al giocatore, che continua
 * a guardare (e a camminare) nella stessa direzione. Cambia solo la telecamera: al server non arriva nulla.
 */
public final class FreelookModule extends Module {
	private static final List<String> MODES = List.of("hold", "toggle");
	/** Server che non permettono il freelook: lì resta spento, per non far rischiare sanzioni. */
	private static final List<String> BLOCKED = List.of("hypixel.net", "hypixel.io");

	private static FreelookModule instance;

	private final KeySetting key;
	private final ModeSetting mode;

	private boolean active;
	private boolean keyWasDown;
	private CameraType previousCamera;
	private float yaw;
	private float pitch;
	/** Solo per i test visivi in sviluppo: simula il tasto tenuto premuto. */
	private boolean debugHold;

	public FreelookModule() {
		super("freelook", Category.VISUAL, true);
		instance = this;
		this.key = add(new KeySetting("freelook_key", "buzclient.setting.freelook_key", InputConstants.KEY_LALT));
		this.mode = add(new ModeSetting("freelook_mode", "buzclient.setting.freelook_mode", "hold", MODES));
	}

	public static FreelookModule get() {
		return instance;
	}

	/** Il freelook sta usando questo tasto? Serve a non far partire anche altre funzioni. */
	public static boolean usesKey(int code) {
		return instance != null && instance.isEnabled() && instance.key.get() == code;
	}

	public boolean active() {
		return active;
	}

	public float yaw() {
		return yaw;
	}

	public float pitch() {
		return pitch;
	}

	public void debugHold(boolean value) {
		debugHold = value;
	}

	/** Chiamato a ogni fotogramma, prima di posizionare la telecamera. */
	public void update(Minecraft mc) {
		boolean usable = isEnabled() && mc.player != null && mc.gui.screen() == null && mc.getCameraEntity() == mc.player
				&& !mc.player.isSleeping() && !mc.player.isDeadOrDying();
		if (!usable) {
			stop(mc);
			// un tasto già premuto quando si chiude un menu non deve far ripartire il freelook da solo
			keyWasDown = true;
			return;
		}
		boolean down = debugHold || key.get() != KeySetting.NONE && InputConstants.isKeyDown(key.get());
		boolean pressed = down && !keyWasDown;
		keyWasDown = down;
		if (active && mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
			// visuale cambiata con F5: vince la scelta del giocatore
			active = false;
			return;
		}
		if ("toggle".equals(mode.get())) {
			if (pressed) {
				if (active) {
					stop(mc);
				} else {
					start(mc);
				}
			}
		} else if (pressed) {
			start(mc);
		} else if (!down) {
			stop(mc);
		}
	}

	private void start(Minecraft mc) {
		if (blockedHere(mc)) {
			//? if >=26.1 {
			mc.player.sendOverlayMessage(Component.translatable("buzclient.freelook.blocked"));
			//?} else
			/*mc.player.displayClientMessage(Component.translatable("buzclient.freelook.blocked"), true);*/
			return;
		}
		active = true;
		previousCamera = mc.options.getCameraType();
		yaw = mc.player.getYRot();
		pitch = mc.player.getXRot();
		mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
	}

	private void stop(Minecraft mc) {
		if (!active) {
			return;
		}
		active = false;
		if (mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
			mc.options.setCameraType(previousCamera);
		}
	}

	@Override
	protected void onDisable() {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && mc.options != null) {
			stop(mc);
		}
	}

	/** Movimento del mouse, con la stessa sensibilità della visuale normale. */
	public void turn(double dx, double dy) {
		yaw += (float) dx * 0.15f;
		pitch = Mth.clamp(pitch + (float) dy * 0.15f, -90f, 90f);
	}

	private static boolean blockedHere(Minecraft mc) {
		ServerData server = mc.isLocalServer() ? null : mc.getCurrentServer();
		return server != null && isBlocked(server.ip);
	}

	static boolean isBlocked(String address) {
		String host = address.toLowerCase(Locale.ROOT).trim();
		int port = host.indexOf(':');
		if (port >= 0) {
			host = host.substring(0, port);
		}
		if (host.endsWith(".")) {
			host = host.substring(0, host.length() - 1);
		}
		for (String b : BLOCKED) {
			if (host.equals(b) || host.endsWith("." + b)) {
				return true;
			}
		}
		return false;
	}
}
