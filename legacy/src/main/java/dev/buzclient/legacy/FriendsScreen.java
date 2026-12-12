package dev.buzclient.legacy;

import dev.buzclient.legacy.sync.LegacySync;
import dev.buzclient.sync.Friends;
import java.util.List;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

/** Amici sulla 1.8.9: solo l'elenco e dove sono. Aggiungerli, scrivere ed entrare nei server si fa nel launcher o nelle versioni nuove. */
public final class FriendsScreen extends Screen {
	private static final int ROW = 13;
	private final Screen parent;
	private int scroll;

	public FriendsScreen(Screen parent) {
		this.parent = parent;
	}

	@Override
	public void init() {
		buttons.clear();
		buttons.add(new ButtonWidget(0, width / 2 - 100, height - 28, 200, 20, Lang.get("gui.done")));
	}

	@Override
	protected void buttonClicked(ButtonWidget b) {
		client.setScreen(parent);
	}

	@Override
	public void handleMouse() {
		super.handleMouse();
		int wheel = org.lwjgl.input.Mouse.getEventDWheel();
		if (wheel != 0) {
			scroll = Math.max(0, scroll + (wheel > 0 ? -1 : 1));
		}
	}

	@Override
	public void render(int mouseX, int mouseY, float tickDelta) {
		renderBackground();
		drawCenteredString(textRenderer, Lang.get("buzclient.friends.title"), width / 2, 12, 0xFFFFFFFF);
		LegacySync sync = LegacySync.get();
		int y = 34;
		if (!sync.connected()) {
			drawCenteredString(textRenderer, Lang.get("buzclient.friends.connecting"), width / 2, y, 0xFFAAAAAA);
		} else {
			List<Friends.Friend> list = sync.friends().list();
			if (list.isEmpty()) {
				drawCenteredString(textRenderer, Lang.get("buzclient.friends.empty_legacy"), width / 2, y, 0xFFAAAAAA);
			}
			int rows = Math.max(1, (height - 34 - 40) / ROW);
			scroll = Math.min(scroll, Math.max(0, list.size() - rows));
			int x = width / 2 - 120;
			for (int i = scroll; i < list.size() && i < scroll + rows; i++) {
				Friends.Friend f = list.get(i);
				int dot = f.status() != Friends.Status.FRIEND ? 0xFFEDEDED : f.online() ? 0xFF3DDC84 : 0xFF666666;
				fill(x, y + 2, x + 5, y + 7, dot);
				textRenderer.drawWithShadow(f.name(), x + 10, y, 0xFFFFFFFF);
				textRenderer.drawWithShadow(status(f), x + 110, y, f.online() ? 0xFFCCCCCC : 0xFF888888);
				y += ROW;
			}
		}
		drawCenteredString(textRenderer, Lang.get("buzclient.friends.legacy_hint"), width / 2, height - 42, 0xFF888888);
		super.render(mouseX, mouseY, tickDelta);
	}

	private static String status(Friends.Friend f) {
		return switch (f.status()) {
			case INCOMING -> Lang.get("buzclient.friends.wants_you");
			case OUTGOING -> Lang.get("buzclient.friends.pending");
			case FRIEND -> !f.online() ? Lang.get("buzclient.friends.offline") : switch (String.valueOf(f.where())) {
				case "launcher" -> Lang.get("buzclient.friends.in_launcher");
				case "single" -> Lang.get("buzclient.friends.in_single", f.mc() == null ? "" : f.mc());
				case "server" -> f.server() != null ? f.server() : Lang.get("buzclient.friends.in_server_hidden");
				default -> Lang.get("buzclient.friends.in_menu", f.mc() == null ? "" : f.mc());
			};
		};
	}
}
