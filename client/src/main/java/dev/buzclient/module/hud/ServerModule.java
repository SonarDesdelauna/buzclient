package dev.buzclient.module.hud;

import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.hud.TextHudModule;
import dev.buzclient.core.setting.BoolSetting;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;

/** Indirizzo del server (nascondibile, utile in streaming) e numero di giocatori online. */
public final class ServerModule extends TextHudModule {
	private final BoolSetting hideAddress;
	private final BoolSetting showPlayers;

	public ServerModule() {
		super("server", false, new HudPosition(HudAnchor.MIDDLE_LEFT, 0.005f, -0.12f));
		this.hideAddress = add(new BoolSetting("hide_address", "buzclient.setting.hide_address", false));
		this.showPlayers = add(new BoolSetting("show_players", "buzclient.setting.show_players", true));
	}

	@Override
	protected long refreshMs() {
		return 1000;
	}

	@Override
	protected void collect(Minecraft mc, boolean editing, List<String> out) {
		ClientPacketListener conn = mc.getConnection();
		if (conn == null) {
			if (editing) {
				out.add(hideAddress.get() ? tr("buzclient.hud.server_hidden") : "play.example.net");
				if (showPlayers.get()) {
					out.add(tr("buzclient.hud.players", 12));
				}
			}
			return;
		}
		ServerData server = mc.getCurrentServer();
		if (mc.isLocalServer() || server == null) {
			out.add(tr("buzclient.hud.singleplayer"));
		} else {
			out.add(hideAddress.get() ? tr("buzclient.hud.server_hidden") : server.ip);
		}
		if (showPlayers.get()) {
			out.add(tr("buzclient.hud.players", conn.getOnlinePlayers().size()));
		}
	}
}
