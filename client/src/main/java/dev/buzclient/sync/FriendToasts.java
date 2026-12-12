package dev.buzclient.sync;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

/** Avvisi degli amici (richieste, inviti, messaggi) e l'entrata nel server di un amico. Sempre nel thread del gioco. */
public final class FriendToasts {

	private FriendToasts() {
	}

	public static void show(Friends.Event e) {
		Minecraft mc = Minecraft.getInstance();
		// con la scheda Amici aperta si vede già tutto lì
		if (mc.gui.screen() instanceof dev.buzclient.gui.FriendsSideScreen) {
			return;
		}
		Component title = Component.translatable("buzclient.friends.title");
		Component text = switch (e.kind()) {
			case "request" -> Component.translatable("buzclient.friends.toast.request", e.name());
			case "accepted" -> Component.translatable("buzclient.friends.toast.accepted", e.name());
			case "online" -> Component.translatable("buzclient.friends.toast.online", e.name());
			case "invite" -> Component.translatable("buzclient.friends.toast.invite", e.name(), e.text());
			case "dm" -> Component.literal(e.name() + ": " + e.text());
			case "notice" -> Component.translatable("buzclient.friends.notice." + e.text(), e.name() == null ? "" : e.name());
			default -> null;
		};
		if (text == null) {
			return;
		}
		dev.buzclient.gui.Notifications.show("dm".equals(e.kind()) ? "friend-dm:" + e.name() : "friend:" + e.kind() + ":" + e.name(), title.getString(), text.getString(), dev.buzclient.gui.UiIcons.LOGO);
		if ("invite".equals(e.kind()) && mc.player != null) {
			Component line = Component.translatable("buzclient.friends.chat.invite", e.name(), e.text());
			//? if >=26.1 {
			mc.player.sendSystemMessage(line);
			//?} else
			/*mc.player.displayClientMessage(line, false);*/
		}
	}

	/** Esce dal mondo in cui sei (se c'è) ed entra nel server dell'amico. */
	public static void join(String address) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) {
			mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
		}
		ServerData data = new ServerData(address, address, ServerData.Type.OTHER);
		ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), mc, ServerAddress.parseString(address), data, false, null);
	}
}
