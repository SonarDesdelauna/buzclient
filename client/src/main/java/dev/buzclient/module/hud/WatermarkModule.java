package dev.buzclient.module.hud;

import dev.buzclient.BuzClient;
import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudModule;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.gui.UiIcons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Logo e nome di BuzClient in un angolo dello schermo. */
public final class WatermarkModule extends HudModule {
	private static final int LOGO_SIZE = 12;
	private static final int ACCENT = 0xFFEDEDED;

	private final BoolSetting showVersion;

	public WatermarkModule() {
		super("watermark", true, new HudPosition(HudAnchor.TOP_LEFT, 0.005f, 0.008f));
		this.showVersion = add(new BoolSetting("show_version", "buzclient.setting.show_version", true));
	}

	private String version() {
		return showVersion.get() ? " " + BuzClient.version() : "";
	}

	@Override
	public int contentWidth(Minecraft mc) {
		return LOGO_SIZE + 4 + font().width("BuzClient") + font().width(version());
	}

	@Override
	public int contentHeight(Minecraft mc) {
		return LOGO_SIZE;
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
		UiIcons.draw(g, UiIcons.LOGO, LOGO_SIZE / 2f, LOGO_SIZE / 2f, LOGO_SIZE, 0xFFFFFFFF);
		int textY = (LOGO_SIZE - font().lineHeight) / 2 + 1;
		int x = LOGO_SIZE + 4;
		g.text(font(), "BuzClient", x, textY, ACCENT, shadow.get());
		if (showVersion.get()) {
			g.text(font(), version(), x + font().width("BuzClient"), textY, textColor.argb(), shadow.get());
		}
	}
}
