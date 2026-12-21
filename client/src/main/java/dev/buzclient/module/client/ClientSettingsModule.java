package dev.buzclient.module.client;

import dev.buzclient.core.module.Category;
import dev.buzclient.core.module.Module;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.ColorSetting;
import dev.buzclient.core.setting.NumberSetting;

/** Impostazioni generali di BuzClient (tema, animazioni, schermata principale). Sempre attivo. */
public final class ClientSettingsModule extends Module {
	public final ColorSetting accent = add(new ColorSetting("accent_v2", "buzclient.setting.accent", dev.buzclient.gui.Theme.DEFAULT_ACCENT));
	public final BoolSetting blur = add(new BoolSetting("blur", "buzclient.setting.blur", true));
	public final BoolSetting interFont = add(new BoolSetting("inter_font", "buzclient.setting.inter_font", true));
	public final BoolSetting viewBobbing = add(new BoolSetting("view_bobbing", "buzclient.setting.view_bobbing", false));
	public final BoolSetting vanillaStyle = add(new BoolSetting("vanilla_style", "buzclient.setting.vanilla_style", true));
	public final BoolSetting smoothGameFont = add(new BoolSetting("smooth_game_font_v2", "buzclient.setting.smooth_game_font", false));
	public final BoolSetting animations = add(new BoolSetting("animations", "buzclient.setting.animations", true));
	public final NumberSetting menuOpacity = add(new NumberSetting("menu_opacity", "buzclient.setting.menu_opacity", 0.92, 0.5, 1.0, 0.01));
	/** Mostra agli altri giocatori BuzClient i tuoi cosmetici ed emote, e i loro a te (server BuzClient Sync). */
	public final BoolSetting shareLooks = add(new BoolSetting("share_looks_v2", "buzclient.setting.share_looks", true));
	/** Gli amici BuzClient vedono l'indirizzo del server in cui giochi e possono entrarci. */
	public final BoolSetting shareServer = add(new BoolSetting("share_server", "buzclient.setting.share_server", true));
	public final BoolSetting discordActivity = add(new BoolSetting("discord_activity", "buzclient.setting.discord_activity", true));
	public final BoolSetting customTitleScreen = add(new BoolSetting("custom_title", "buzclient.setting.custom_title", true));

	public ClientSettingsModule() {
		super("client", Category.CLIENT, true);
	}
}
