package dev.buzclient.module.hud;

import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudModule;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.setting.BoolSetting;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Conta frecce, perle, mele d'oro, pozioni, totem e blocchi presenti nell'inventario. */
public final class ItemCounterModule extends HudModule {
	private static final int ROW = 17;

	/** L'icona viene creata al primo uso: all'avvio della mod i componenti degli oggetti non esistono ancora. */
	private static final class Counter {
		final BoolSetting enabled;
		final Item item;
		final Predicate<ItemStack> matches;
		final int demo;
		final net.minecraft.resources.Identifier texture;
		private ItemStack icon;

		Counter(BoolSetting enabled, Item item, Predicate<ItemStack> matches, int demo, String texture) {
			this.enabled = enabled;
			this.item = item;
			this.matches = matches;
			this.demo = demo;
			this.texture = net.minecraft.resources.Identifier.withDefaultNamespace("textures/" + texture + ".png");
		}

		/** ItemStack dell'icona, o {@code null} fuori da un mondo (gli oggetti non sono ancora pronti). */
		ItemStack icon() {
			if (icon == null) {
				try {
					icon = new ItemStack(item);
				} catch (RuntimeException e) {
					return null;
				}
			}
			return icon;
		}
	}

	private record Entry(ItemStack icon, net.minecraft.resources.Identifier texture, int count) {
	}

	private final List<Counter> counters = new ArrayList<>();
	private final BoolSetting hideZero;
	private final List<Entry> entries = new ArrayList<>();
	private long lastRefresh;
	private boolean stale = true;
	private boolean lastEditing;

	public ItemCounterModule() {
		super("item_counter", false, new HudPosition(HudAnchor.BOTTOM_LEFT, 0.005f, -0.01f), false);
		counter("count_arrows", Items.ARROW, s -> s.is(ItemTags.ARROWS), 64, true, "item/arrow");
		counter("count_pearls", Items.ENDER_PEARL, s -> s.is(Items.ENDER_PEARL), 16, true, "item/ender_pearl");
		counter("count_gapples", Items.GOLDEN_APPLE, s -> s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE), 12, true, "item/golden_apple");
		counter("count_potions", Items.SPLASH_POTION,
				s -> s.is(Items.POTION) || s.is(Items.SPLASH_POTION) || s.is(Items.LINGERING_POTION), 6, true, "item/glass_bottle");
		counter("count_totems", Items.TOTEM_OF_UNDYING, s -> s.is(Items.TOTEM_OF_UNDYING), 1, true, "item/totem_of_undying");
		counter("count_crystals", Items.END_CRYSTAL, s -> s.is(Items.END_CRYSTAL), 64, true, "item/end_crystal");
		counter("count_obsidian", Items.OBSIDIAN, s -> s.is(Items.OBSIDIAN), 64, true, "block/obsidian");
		counter("count_anchors", Items.RESPAWN_ANCHOR, s -> s.is(Items.RESPAWN_ANCHOR), 8, false, "block/respawn_anchor_top_off");
		counter("count_glowstone", Items.GLOWSTONE, s -> s.is(Items.GLOWSTONE), 32, false, "block/glowstone");
		counter("count_xp", Items.EXPERIENCE_BOTTLE, s -> s.is(Items.EXPERIENCE_BOTTLE), 64, true, "item/experience_bottle");
		counter("count_blocks", Items.COBBLESTONE, s -> s.getItem() instanceof BlockItem, 128, false, "block/cobblestone");
		this.hideZero = add(new BoolSetting("hide_zero", "buzclient.setting.hide_zero", true));
	}

	private void counter(String id, Item icon, Predicate<ItemStack> matches, int demo, boolean on, String texture) {
		BoolSetting setting = add(new BoolSetting(id, "buzclient.setting." + id, on));
		counters.add(new Counter(setting, icon, matches, demo, texture));
	}

	private List<Entry> entries(Minecraft mc) {
		long now = net.minecraft.util.Util.getMillis();
		boolean ed = editing();
		if (!stale && now - lastRefresh < 250 && ed == lastEditing) {
			return entries;
		}
		stale = false;
		lastRefresh = now;
		lastEditing = ed;
		entries.clear();
		Player player = mc.player;
		for (Counter c : counters) {
			if (!c.enabled.get()) {
				continue;
			}
			int count = player == null ? 0 : count(player, c.matches);
			if (count == 0 && ed && player == null) {
				count = c.demo;
			}
			if (count > 0 || !hideZero.get() || ed) {
				entries.add(new Entry(c.icon(), c.texture, count));
			}
		}
		return entries;
	}

	private static int count(Player player, Predicate<ItemStack> matches) {
		Inventory inv = player.getInventory();
		int total = 0;
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			ItemStack s = inv.getItem(i);
			if (!s.isEmpty() && matches.test(s)) {
				total += s.getCount();
			}
		}
		ItemStack off = player.getOffhandItem();
		if (!off.isEmpty() && matches.test(off)) {
			total += off.getCount();
		}
		return total;
	}

	@Override
	public boolean shouldRender(Minecraft mc) {
		return !entries(mc).isEmpty();
	}

	@Override
	public int contentWidth(Minecraft mc) {
		int w = 0;
		for (Entry e : entries(mc)) {
			w = Math.max(w, font().width(String.valueOf(e.count())));
		}
		return 16 + 3 + w;
	}

	@Override
	public int contentHeight(Minecraft mc) {
		return Math.max(1, entries(mc).size()) * ROW - 1;
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
		List<Entry> list = entries(mc);
		for (int i = 0; i < list.size(); i++) {
			Entry e = list.get(i);
			int y = i * ROW;
			if (e.icon() != null) {
				g.item(e.icon(), 0, y);
			} else {
				g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, e.texture(), 0, y, 0f, 0f, 16, 16, 16, 16, 16, 16);
			}
			g.text(font(), String.valueOf(e.count()), 19, y + 4, textColor.argb(), shadow.get());
		}
	}
}
