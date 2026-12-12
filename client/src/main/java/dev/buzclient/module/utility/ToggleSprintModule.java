package dev.buzclient.module.utility;

import dev.buzclient.core.module.Category;
import dev.buzclient.core.module.Module;
import dev.buzclient.core.setting.BoolSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Toggle Sprint: premi una volta il tasto dello scatto e si corre sempre quando si va avanti, senza tenerlo premuto;
 * ripremilo per tornare normale. Fa solo quello che farebbe il tasto tenuto giù: il gioco decide come sempre
 * se si può correre (fame, accovacciati, ecc.).
 */
public final class ToggleSprintModule extends Module {
	private static ToggleSprintModule instance;

	private final BoolSetting startOn;
	private final BoolSetting notify;

	/** Corsa sempre attiva in questo momento. */
	private boolean on;
	private boolean started;
	/** Il tasto lo stiamo tenendo giù noi: da rilasciare quando serve. */
	private boolean holding;

	public ToggleSprintModule() {
		super("toggle_sprint", Category.UTILITY, true);
		instance = this;
		this.startOn = add(new BoolSetting("toggle_sprint_start_on", "buzclient.setting.toggle_sprint_start_on", true));
		this.notify = add(new BoolSetting("toggle_sprint_notify", "buzclient.setting.toggle_sprint_notify", true));
	}

	public static ToggleSprintModule get() {
		return instance;
	}

	/** Chiamato alla fine di ogni tick del client. */
	public void tick(Minecraft mc) {
		var key = mc.options.keySprint;
		if (!started) {
			started = true;
			on = startOn.get();
		}
		// se nelle impostazioni di Minecraft lo scatto è già "alterna", ci pensa il gioco: due toggle si annullerebbero
		if (!isEnabled() || mc.player == null || mc.options.toggleSprint().get()) {
			release(mc);
			return;
		}
		// ogni pressione vera del tasto cambia lo stato
		boolean pressed = false;
		while (key.consumeClick()) {
			pressed = true;
		}
		if (pressed) {
			on = !on;
			if (notify.get()) {
				Component msg = Component.translatable(on ? "buzclient.toggle_sprint.on" : "buzclient.toggle_sprint.off");
				//? if >=26.1 {
				mc.player.sendOverlayMessage(msg);
				//?} else
				/*mc.player.displayClientMessage(msg, true);*/
			}
			if (!on) {
				release(mc);
			}
		}
		// nei menu niente: il tasto torna a quello che fa davvero la tastiera
		//? if >=26.1 {
		boolean inMenu = mc.gui.screen() != null;
		//?} else
		/*boolean inMenu = mc.screen != null;*/
		if (on && !inMenu) {
			key.setDown(true);
			holding = true;
		} else {
			release(mc);
		}
	}

	private void release(Minecraft mc) {
		if (holding) {
			holding = false;
			mc.options.keySprint.setDown(false);
		}
	}

	@Override
	protected void onDisable() {
		release(Minecraft.getInstance());
	}
}
