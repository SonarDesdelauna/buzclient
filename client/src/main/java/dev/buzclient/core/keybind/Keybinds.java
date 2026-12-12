package dev.buzclient.core.keybind;

import com.mojang.blaze3d.platform.InputConstants;
import dev.buzclient.BuzClient;
import dev.buzclient.core.module.Module;
import dev.buzclient.core.module.ModuleManager;
import dev.buzclient.gui.BuzMenuScreen;
import dev.buzclient.gui.EmoteWheelScreen;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Tasti rapidi di BuzClient.
 * <ul>
 *   <li>I tasti "globali" (es. apri menu) sono {@link KeyMapping} vanilla nella categoria "BuzClient",
 *       quindi compaiono e si rimappano anche da Opzioni → Controlli.</li>
 *   <li>I tasti per attivare/disattivare i singoli moduli sono salvati nel profilo e controllati a ogni tick,
 *       solo quando non è aperta nessuna schermata (così non scattano mentre si scrive in chat).</li>
 * </ul>
 */
public final class Keybinds {
	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(BuzClient.id("main"));

	private final KeyMapping openMenu;
	private final KeyMapping emoteWheel;
	private final ModuleManager modules;
	private final Map<Integer, Boolean> lastState = new HashMap<>();
	private boolean tabWasDown;

	public Keybinds(ModuleManager modules) {
		this.modules = modules;
		this.openMenu = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.buzclient.open_menu", InputConstants.Type.KEYBOARD, InputConstants.KEY_RSHIFT, CATEGORY));
		this.emoteWheel = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.buzclient.emote_wheel", InputConstants.Type.KEYBOARD, InputConstants.KEY_B, CATEGORY));
	}

	/** Chiamato alla fine di ogni tick del client. */
	public void tick(Minecraft mc) {
		while (openMenu.consumeClick()) {
			if (mc.gui.screen() == null) {
				mc.gui.setScreen(new BuzMenuScreen(null));
			}
		}
		while (emoteWheel.consumeClick()) {
			if (mc.gui.screen() == null && mc.player != null) {
				mc.gui.setScreen(new EmoteWheelScreen(emoteWheel));
			}
		}
		// amici: Shift sinistro + Tab
		boolean tab = InputConstants.isKeyDown(InputConstants.KEY_TAB);
		if (tab && !tabWasDown && InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) && mc.gui.screen() == null) {
			mc.gui.setScreen(new dev.buzclient.gui.FriendsSideScreen());
		}
		tabWasDown = tab;
		if (mc.gui.screen() != null) {
			lastState.clear();
			return;
		}
		for (Module m : modules.all()) {
			int key = m.toggleKey();
			if (key == Module.NO_KEY) {
				continue;
			}
			boolean down = InputConstants.isKeyDown(key);
			boolean wasDown = lastState.getOrDefault(key, false);
			if (down && !wasDown) {
				m.toggle();
			}
			lastState.put(key, down);
		}
	}
}
