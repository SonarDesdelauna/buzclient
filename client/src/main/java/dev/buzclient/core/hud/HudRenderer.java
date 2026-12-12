package dev.buzclient.core.hud;

import dev.buzclient.core.module.ModuleManager;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Disegna tutti gli {@link HudModule} attivi. Se un modulo lancia un'eccezione durante il rendering
 * viene disattivato (invece di far crashare il gioco) e l'errore viene registrato una sola volta.
 */
public final class HudRenderer {
	private static final Logger LOG = LoggerFactory.getLogger("BuzClient/HUD");

	private final ModuleManager modules;
	private final Set<String> failed = new HashSet<>();

	public HudRenderer(ModuleManager modules) {
		this.modules = modules;
	}

	public void render(GuiGraphicsExtractor g, Minecraft mc) {
		// F3 aperto o HUD nascosto con F1: non disegnare nulla
		if (mc.gui.hud.isHidden() || mc.gui.hud.getDebugOverlay().showDebugScreen()) {
			return;
		}
		for (HudModule hud : modules.ofType(HudModule.class)) {
			if (!hud.isEnabled() || !hud.shouldRender(mc)) {
				continue;
			}
			try {
				hud.render(g, mc, false);
			} catch (Throwable t) {
				hud.setEnabled(false);
				if (failed.add(hud.id())) {
					LOG.error("[BuzClient] Il modulo HUD '{}' ha generato un errore ed è stato disattivato", hud.id(), t);
				}
			}
		}
	}
}
