package dev.buzclient.module.hud;

import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudModule;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.ModeSetting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Armatura indossata (e oggetto in mano) con durabilità numerica o in percentuale, colorata per soglia. */
public final class ArmorModule extends HudModule {
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final int ICON = 16;
	private static final int ROW = 17;

	private final ModeSetting layout;
	private final ModeSetting durability;
	private final BoolSetting showHeld;
	private final BoolSetting colorByDurability;
	private final List<ItemStack> items = new ArrayList<>();
	private List<ItemStack> sample;

	public ArmorModule() {
		super("armor", true, new HudPosition(HudAnchor.BOTTOM_RIGHT, -0.005f, -0.01f), false);
		this.layout = add(new ModeSetting("layout", "buzclient.setting.layout", "vertical", List.of("vertical", "horizontal")));
		this.durability = add(new ModeSetting("durability", "buzclient.setting.durability", "value", List.of("value", "percent", "none")));
		this.showHeld = add(new BoolSetting("show_held", "buzclient.setting.show_held", true));
		this.colorByDurability = add(new BoolSetting("color_durability", "buzclient.setting.color_durability", true));
	}

	private List<ItemStack> sample() {
		if (sample == null) {
			// fuori da un mondo gli oggetti non sono pronti: niente anteprima finché non si entra in gioco
			try {
				new ItemStack(Items.DIAMOND_HELMET);
			} catch (RuntimeException e) {
				return List.of();
			}
			sample = new ArrayList<>();
			Object[][] demo = {{Items.DIAMOND_HELMET, 20}, {Items.DIAMOND_CHESTPLATE, 300}, {Items.DIAMOND_LEGGINGS, 100}, {Items.DIAMOND_BOOTS, 380}, {Items.DIAMOND_SWORD, 0}};
			for (Object[] d : demo) {
				ItemStack s = new ItemStack((net.minecraft.world.item.Item) d[0]);
				s.setDamageValue((Integer) d[1]);
				sample.add(s);
			}
		}
		return sample;
	}

	/** Gli oggetti da mostrare in questo fotogramma (dati reali, o di esempio nell'editor). */
	private List<ItemStack> items(Minecraft mc) {
		items.clear();
		if (mc.player != null) {
			for (EquipmentSlot slot : SLOTS) {
				ItemStack s = mc.player.getItemBySlot(slot);
				if (!s.isEmpty()) {
					items.add(s);
				}
			}
			if (showHeld.get() && !mc.player.getMainHandItem().isEmpty()) {
				items.add(mc.player.getMainHandItem());
			}
		}
		if (items.isEmpty() && editing()) {
			List<ItemStack> demo = sample();
			items.addAll(showHeld.get() || demo.size() < 4 ? demo : demo.subList(0, 4));
		}
		return items;
	}

	@Override
	public boolean shouldRender(Minecraft mc) {
		return !items(mc).isEmpty();
	}

	private String text(ItemStack s) {
		if (!s.isDamageableItem()) {
			return s.getCount() > 1 ? String.valueOf(s.getCount()) : "";
		}
		int left = s.getMaxDamage() - s.getDamageValue();
		return switch (durability.get()) {
			case "percent" -> Math.round(left * 100f / s.getMaxDamage()) + "%";
			case "none" -> "";
			default -> String.valueOf(left);
		};
	}

	/** Verde sopra il 50%, giallo sopra il 25%, rosso sotto. */
	static int colorFor(float fraction) {
		return fraction > 0.5f ? 0xFF55FF55 : fraction > 0.25f ? 0xFFFFDD55 : 0xFFFF5555;
	}

	private int color(ItemStack s) {
		if (!colorByDurability.get() || !s.isDamageableItem()) {
			return textColor.argb();
		}
		return colorFor((s.getMaxDamage() - s.getDamageValue()) / (float) s.getMaxDamage());
	}

	private int cellWidth(Minecraft mc) {
		int w = ICON;
		for (ItemStack s : items) {
			w = Math.max(w, font().width(text(s)));
		}
		return w;
	}

	@Override
	public int contentWidth(Minecraft mc) {
		List<ItemStack> list = items(mc);
		if (list.isEmpty()) {
			return ICON;
		}
		if ("horizontal".equals(layout.get())) {
			return list.size() * (cellWidth(mc) + 2) - 2;
		}
		int textW = 0;
		for (ItemStack s : list) {
			textW = Math.max(textW, font().width(text(s)));
		}
		return ICON + (textW > 0 ? 3 + textW : 0);
	}

	@Override
	public int contentHeight(Minecraft mc) {
		List<ItemStack> list = items(mc);
		if ("horizontal".equals(layout.get())) {
			return ICON + ("none".equals(durability.get()) ? 0 : 10);
		}
		return Math.max(1, list.size()) * ROW - 1;
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
		List<ItemStack> list = items(mc);
		boolean horizontal = "horizontal".equals(layout.get());
		int cell = horizontal ? cellWidth(mc) : 0;
		for (int i = 0; i < list.size(); i++) {
			ItemStack s = list.get(i);
			String t = text(s);
			if (horizontal) {
				int x = i * (cell + 2);
				g.item(s, x + (cell - ICON) / 2, 0);
				g.text(font(), t, x + (cell - font().width(t)) / 2, ICON + 1, color(s), shadow.get());
			} else {
				int y = i * ROW;
				g.item(s, 0, y);
				g.text(font(), t, ICON + 3, y + 4, color(s), shadow.get());
			}
		}
	}
}
