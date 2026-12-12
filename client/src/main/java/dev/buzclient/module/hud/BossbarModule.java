package dev.buzclient.module.hud;

import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudModule;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.mixin.BossHealthOverlayAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Rende la bossbar di Minecraft spostabile e scalabile: disegna l'overlay originale in un'altra posizione.
 * Disattivato = bossbar nella posizione normale.
 */
public final class BossbarModule extends HudModule {
	private static final int BAR_WIDTH = 182;
	/** Distanza verticale fra due bossbar nell'overlay originale. */
	private static final int STEP = 19;
	/** Nell'originale il nome della prima bossbar è a y = 3. */
	private static final int VANILLA_TOP = 3;
	private static final Identifier SAMPLE_BACKGROUND = Identifier.withDefaultNamespace("boss_bar/purple_background");
	private static final Identifier SAMPLE_PROGRESS = Identifier.withDefaultNamespace("boss_bar/purple_progress");

	public BossbarModule() {
		super("bossbar", false, new HudPosition(HudAnchor.TOP_CENTER, 0f, 0.006f), false);
	}

	private static BossHealthOverlay overlay(Minecraft mc) {
		return mc.gui.hud.getBossOverlay();
	}

	private static int count(Minecraft mc) {
		int n = ((BossHealthOverlayAccessor) overlay(mc)).buzclient$events().size();
		// l'originale si ferma quando raggiunge un terzo dell'altezza dello schermo
		int max = Math.max(1, (mc.getWindow().getGuiScaledHeight() / 3 - 12) / STEP + 1);
		return Math.min(n, max);
	}

	@Override
	public boolean shouldRender(Minecraft mc) {
		return count(mc) > 0;
	}

	@Override
	public int contentWidth(Minecraft mc) {
		return BAR_WIDTH;
	}

	@Override
	public int contentHeight(Minecraft mc) {
		return Math.max(1, count(mc)) * STEP - 5;
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
		if (count(mc) == 0) {
			if (editing()) {
				String name = "Boss";
				g.text(font(), name, (BAR_WIDTH - font().width(name)) / 2, 0, -1, true);
				g.blitSprite(RenderPipelines.GUI_TEXTURED, SAMPLE_BACKGROUND, 0, 9, BAR_WIDTH, 5);
				g.blitSprite(RenderPipelines.GUI_TEXTURED, SAMPLE_PROGRESS, 182, 5, 0, 0, 0, 9, 120, 5);
			}
			return;
		}
		int screenW = mc.getWindow().getGuiScaledWidth();
		g.pose().pushMatrix();
		g.pose().translate(-(screenW / 2 - BAR_WIDTH / 2), -VANILLA_TOP);
		overlay(mc).extractRenderState(g);
		g.pose().popMatrix();
	}
}
