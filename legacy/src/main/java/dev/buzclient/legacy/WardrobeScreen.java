package dev.buzclient.legacy;

import dev.buzclient.cosmetic.Cosmetic;
import dev.buzclient.cosmetic.LegacyCosmetics;
import dev.buzclient.cosmetic.Wardrobe;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.SurvivalInventoryScreen;
import net.minecraft.client.gui.widget.ButtonWidget;

/** Guardaroba della 1.8.9: un tipo alla volta, clic per indossare o togliere. */
public final class WardrobeScreen extends Screen {
	private int PER_PAGE = 8;
	private static final int TAB = 1000;
	private static final int PREV = 2000;
	private static final int NEXT = 2001;
	private static final int DONE = 2002;
	private static final int FRIENDS = 2003;
	private static Cosmetic.Slot slot = Cosmetic.Slot.HAT;
	private static int page;
	private List<Cosmetic> items = List.of();

	@Override
	public void init() {
		buttons.clear();
		// righe che stanno tra le schede e il tasto Fatto
		PER_PAGE = Math.max(2, Math.min(8, (height - 28 - 4 - 22 - 58) / 22));
		Map<Cosmetic.Slot, List<Cosmetic>> all = LegacyCosmetics.unlockedBySlot();
		items = all.get(slot);
		int pages = Math.max(1, (items.size() + PER_PAGE - 1) / PER_PAGE);
		page = Math.min(page, pages - 1);
		Cosmetic.Slot[] slots = Cosmetic.Slot.values();
		int tabW = Math.min(70, (width - 20) / slots.length - 2);
		int x0 = width / 2 - slots.length * (tabW + 2) / 2;
		for (int i = 0; i < slots.length; i++) {
			ButtonWidget b = new ButtonWidget(TAB + i, x0 + i * (tabW + 2), 30, tabW, 20, Lang.get(slots[i].key()));
			b.active = slots[i] != slot;
			buttons.add(b);
		}
		int listX = width / 2 + 10;
		Wardrobe w = LegacyCosmetics.wardrobe();
		for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < items.size(); i++) {
			Cosmetic c = items.get(page * PER_PAGE + i);
			String name = (w.isWorn(c) ? "\u00a7a\u2714 " : "") + c.displayName();
			buttons.add(new ButtonWidget(i, listX, 58 + i * 22, 150, 20, name));
		}
		ButtonWidget prev = new ButtonWidget(PREV, listX, 58 + PER_PAGE * 22, 20, 20, "<");
		ButtonWidget next = new ButtonWidget(NEXT, listX + 130, 58 + PER_PAGE * 22, 20, 20, ">");
		prev.active = page > 0;
		next.active = page < pages - 1;
		buttons.add(prev);
		buttons.add(next);
		int badge = dev.buzclient.legacy.sync.LegacySync.get().friends().badge();
		buttons.add(new ButtonWidget(FRIENDS, width / 2 - 100, height - 28, 98, 20, Lang.get("buzclient.friends.button") + (badge > 0 ? " (" + badge + ")" : "")));
		buttons.add(new ButtonWidget(DONE, width / 2 + 2, height - 28, 98, 20, Lang.get("gui.done")));
	}

	@Override
	protected void buttonClicked(ButtonWidget b) {
		if (b.id >= TAB && b.id < TAB + Cosmetic.Slot.values().length) {
			slot = Cosmetic.Slot.values()[b.id - TAB];
			page = 0;
		} else if (b.id == PREV) {
			page--;
		} else if (b.id == NEXT) {
			page++;
		} else if (b.id == DONE) {
			client.setScreen(null);
			return;
		} else if (b.id == FRIENDS) {
			client.setScreen(new FriendsScreen(this));
			return;
		} else if (b.id < PER_PAGE) {
			LegacyCosmetics.wardrobe().toggle(items.get(page * PER_PAGE + b.id));
		}
		init();
	}

	@Override
	public void render(int mouseX, int mouseY, float tickDelta) {
		renderBackground();
		drawCenteredString(textRenderer, Lang.get("buzclient.wardrobe.title"), width / 2, 12, 0xFFFFFFFF);
		if (items.isEmpty()) {
			drawCenteredString(textRenderer, Lang.get("buzclient.wardrobe.none"), width / 2 + 85, 64, 0xFFAAAAAA);
		} else {
			int pages = (items.size() + PER_PAGE - 1) / PER_PAGE;
			drawCenteredString(textRenderer, Lang.get("buzclient.wardrobe.page", page + 1, pages), width / 2 + 85, 64 + PER_PAGE * 22,
					0xFFAAAAAA);
		}
		if (client.player != null) {
			int x = width / 2 - 80;
			int y = 58 + PER_PAGE * 22 - 10;
			SurvivalInventoryScreen.renderEntity(x, y, 70, x - mouseX, y - 115 - mouseY, client.player);
		}
		super.render(mouseX, mouseY, tickDelta);
	}
}
