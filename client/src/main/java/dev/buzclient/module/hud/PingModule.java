package dev.buzclient.module.hud;

import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.hud.TextHudModule;
import dev.buzclient.core.setting.BoolSetting;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;

/** Latenza verso il server presa dalla lista giocatori; "—" in singleplayer. */
public final class PingModule extends TextHudModule {
	private final BoolSetting colored;
	private int latency = -1;

	public PingModule() {
		super("ping", false, new HudPosition(HudAnchor.TOP_LEFT, 0.005f, 0.36f));
		this.colored = add(new BoolSetting("colored", "buzclient.setting.ping_colored", true));
	}

	@Override
	protected long refreshMs() {
		return 500;
	}

	@Override
	protected void collect(Minecraft mc, boolean editing, List<String> out) {
		latency = -1;
		ClientPacketListener conn = mc.getConnection();
		if (conn == null || mc.player == null) {
			if (editing) {
				latency = 42;
				out.add("42 ms");
			}
			return;
		}
		if (mc.isLocalServer()) {
			out.add(tr("buzclient.hud.ping_none"));
			return;
		}
		PlayerInfo info = conn.getPlayerInfo(mc.player.getUUID());
		latency = info == null ? 0 : info.getLatency();
		out.add(latency + " ms");
	}

	/** Verde sotto 80 ms, giallo sotto 150 ms, poi rosso. */
	static int colorFor(int ms) {
		return ms < 80 ? 0xFF55FF55 : ms < 150 ? 0xFFFFDD55 : 0xFFFF5555;
	}

	@Override
	protected int lineColor(int index, String line) {
		return colored.get() && latency >= 0 ? colorFor(latency) : textColor.argb();
	}
}
