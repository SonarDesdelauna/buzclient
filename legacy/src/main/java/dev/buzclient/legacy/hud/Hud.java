package dev.buzclient.legacy.hud;

import dev.buzclient.legacy.BuzLegacy;
import dev.buzclient.legacy.Clicks;
import dev.buzclient.legacy.Config;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.util.Window;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import com.mojang.blaze3d.platform.GlStateManager;

/** Gli elementi della HUD di BuzClient e il loro disegno. */
public final class Hud {
	static final int BOX = 0x70000000;
	static final int ACCENT = 0xFFEDEDED;
	static final int TEXT = 0xFFFFFFFF;

	/** Un pezzo di HUD: sa quanto è grande e come disegnarsi in (0, 0). Con {@code preview} mostra dati d'esempio. */
	public abstract static class Element {
		public final String id;
		public final String name;

		Element(String id, String name) {
			this.id = id;
			this.name = name;
		}

		abstract int width(MinecraftClient mc, boolean preview);

		abstract int height(MinecraftClient mc, boolean preview);

		abstract void draw(MinecraftClient mc, boolean preview);

		/** Angolo in alto a sinistra sullo schermo, sempre dentro i bordi. */
		public int[] position(MinecraftClient mc, Window w, boolean preview) {
			Config.Element c = BuzLegacy.config().element(id);
			int x = Math.round(c.x * w.getWidth());
			int y = Math.round(c.y * w.getHeight());
			x = Math.max(0, Math.min(x, w.getWidth() - width(mc, preview)));
			y = Math.max(0, Math.min(y, w.getHeight() - height(mc, preview)));
			return new int[] {x, y};
		}
	}

	public static final List<Element> ELEMENTS = new ArrayList<>();

	static {
		ELEMENTS.add(new Text("fps", "FPS") {
			@Override
			String text(MinecraftClient mc, boolean preview) {
				return MinecraftClient.getCurrentFps() + " FPS";
			}
		});
		ELEMENTS.add(new Text("cps", "CPS") {
			@Override
			String text(MinecraftClient mc, boolean preview) {
				return Clicks.left() + " | " + Clicks.right() + " CPS";
			}
		});
		ELEMENTS.add(new Keystrokes());
		ELEMENTS.add(new Armor());
		ELEMENTS.add(new Potions());
		ELEMENTS.add(new Text("ping", "Ping") {
			@Override
			String text(MinecraftClient mc, boolean preview) {
				if (preview) {
					return "42 ms";
				}
				// in single player non c'è un ping da mostrare
				if (mc.player == null || mc.getNetworkHandler() == null || mc.isIntegratedServerRunning()) {
					return null;
				}
				net.minecraft.client.network.PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
				return e == null ? null : e.getLatency() + " ms";
			}
		});
		ELEMENTS.add(new Text("coords", "Coordinate") {
			@Override
			String text(MinecraftClient mc, boolean preview) {
				if (mc.player == null) {
					return preview ? "X 120  Y 64  Z -35" : null;
				}
				return "X " + (int) Math.floor(mc.player.x) + "  Y " + (int) Math.floor(mc.player.y) + "  Z " + (int) Math.floor(mc.player.z);
			}
		});
		ELEMENTS.add(new Text("combo", "Combo") {
			@Override
			String text(MinecraftClient mc, boolean preview) {
				int c = dev.buzclient.legacy.Pvp.combo();
				if (preview) {
					return "3 Combo";
				}
				return c > 0 ? c + " Combo" : dev.buzclient.legacy.Lang.get("buzclient.pvp.no_combo");
			}
		});
		ELEMENTS.add(new Text("reach", "Reach") {
			@Override
			String text(MinecraftClient mc, boolean preview) {
				double r = dev.buzclient.legacy.Pvp.reach();
				if (preview) {
					return "2.87 blocks";
				}
				return r < 0 ? dev.buzclient.legacy.Lang.get("buzclient.pvp.no_hits") : String.format(java.util.Locale.ROOT, "%.2f blocks", r);
			}
		});
		ELEMENTS.add(new Text("togglesprint", "Toggle sprint") {
			@Override
			String text(MinecraftClient mc, boolean preview) {
				if (BuzLegacy.config().sprintToggled) {
					return "[Sprint (attivo)]";
				}
				return preview ? "[Sprint (spento)]" : null;
			}
		});
	}

	private Hud() {
	}

	public static void render(MinecraftClient mc, boolean preview) {
		if (mc.options.debugEnabled && !preview) {
			return;
		}
		Window w = new Window(mc);
		for (Element e : ELEMENTS) {
			if (!BuzLegacy.config().enabled(e.id) && !preview) {
				continue;
			}
			if (e.width(mc, preview) <= 0) {
				continue;
			}
			int[] p = e.position(mc, w, preview);
			GlStateManager.pushMatrix();
			GlStateManager.translate((float) p[0], (float) p[1], 0f);
			GlStateManager.color(1f, 1f, 1f, 1f);
			e.draw(mc, preview);
			GlStateManager.popMatrix();
		}
		GlStateManager.color(1f, 1f, 1f, 1f);
	}

	/** Una riga di testo in un riquadro. Se il testo è null l'elemento non si vede. */
	abstract static class Text extends Element {
		Text(String id, String name) {
			super(id, name);
		}

		abstract String text(MinecraftClient mc, boolean preview);

		@Override
		int width(MinecraftClient mc, boolean preview) {
			String t = text(mc, preview);
			return t == null ? 0 : mc.textRenderer.getStringWidth(t) + 10;
		}

		@Override
		int height(MinecraftClient mc, boolean preview) {
			return 16;
		}

		@Override
		void draw(MinecraftClient mc, boolean preview) {
			String t = text(mc, preview);
			DrawableHelper.fill(0, 0, width(mc, preview), 16, BOX);
			mc.textRenderer.drawWithShadow(t, 5, 4, TEXT);
		}
	}

	/** WASD, i due tasti del mouse con i CPS e la barra spaziatrice; i tasti premuti si illuminano. */
	static final class Keystrokes extends Element {
		private static final int K = 22;
		private static final int G = 2;

		Keystrokes() {
			super("keystrokes", "Keystrokes");
		}

		@Override
		int width(MinecraftClient mc, boolean preview) {
			return K * 3 + G * 2;
		}

		@Override
		int height(MinecraftClient mc, boolean preview) {
			return K * 3 + G * 3 + 10;
		}

		@Override
		void draw(MinecraftClient mc, boolean preview) {
			key(mc, mc.options.forwardKey, "W", K + G, 0, K, K);
			key(mc, mc.options.leftKey, "A", 0, K + G, K, K);
			key(mc, mc.options.backKey, "S", K + G, K + G, K, K);
			key(mc, mc.options.rightKey, "D", (K + G) * 2, K + G, K, K);
			int half = (width(mc, preview) - G) / 2;
			int y = (K + G) * 2;
			key(mc, mc.options.attackKey, "LMB " + Clicks.left(), 0, y, half, K);
			key(mc, mc.options.useKey, "RMB " + Clicks.right(), half + G, y, half, K);
			y += K + G;
			boolean jump = mc.options.jumpKey.isPressed();
			DrawableHelper.fill(0, y, width(mc, preview), y + 10, jump ? 0xC0FFFFFF : BOX);
			DrawableHelper.fill(width(mc, preview) / 2 - 12, y + 4, width(mc, preview) / 2 + 12, y + 5, jump ? 0xFF000000 : TEXT);
		}

		private static void key(MinecraftClient mc, KeyBinding k, String label, int x, int y, int w, int h) {
			boolean down = k.isPressed();
			DrawableHelper.fill(x, y, x + w, y + h, down ? 0xC0FFFFFF : BOX);
			TextRenderer f = mc.textRenderer;
			f.drawWithShadow(label, x + (w - f.getStringWidth(label)) / 2f, y + (h - 8) / 2f, down ? 0xFF000000 : TEXT);
		}
	}

	/** I pezzi d'armatura indossati con la durabilità rimasta. */
	static final class Armor extends Element {
		Armor() {
			super("armor", "Armatura");
		}

		private static ItemStack[] pieces(MinecraftClient mc) {
			return mc.player == null ? new ItemStack[4] : mc.player.inventory.armor;
		}

		@Override
		int width(MinecraftClient mc, boolean preview) {
			return 60;
		}

		@Override
		int height(MinecraftClient mc, boolean preview) {
			return 4 * 18;
		}

		@Override
		void draw(MinecraftClient mc, boolean preview) {
			ItemStack[] armor = pieces(mc);
			int y = 0;
			// l'elmo in alto: nell'inventario l'ordine è piedi, gambe, petto, testa
			for (int i = 3; i >= 0; i--, y += 18) {
				ItemStack s = armor[i];
				if (s == null) {
					if (preview) {
						DrawableHelper.fill(0, y, 16, y + 16, BOX);
					}
					continue;
				}
				DiffuseLighting.enable();
				mc.getItemRenderer().renderInGuiWithOverrides(s, 0, y);
				mc.getItemRenderer().renderGuiItemOverlay(mc.textRenderer, s, 0, y);
				DiffuseLighting.disable();
				if (s.isDamageable()) {
					int left = s.getMaxDamage() - s.getDamage();
					float frac = left / (float) s.getMaxDamage();
					int color = frac > 0.5f ? 0xFF55FF55 : frac > 0.2f ? 0xFFFFFF55 : 0xFFFF5555;
					mc.textRenderer.drawWithShadow(String.valueOf(left), 20, y + 4, color);
				}
			}
		}
	}

	/** Effetti attivi con livello e tempo rimasto. */
	static final class Potions extends Element {
		Potions() {
			super("potions", "Pozioni");
		}

		private static List<String> lines(MinecraftClient mc, boolean preview) {
			List<String> out = new ArrayList<>();
			Collection<StatusEffectInstance> effects = mc.player == null ? null : mc.player.getStatusEffectInstances();
			if (effects != null) {
				for (StatusEffectInstance e : effects) {
					String name = I18n.translate(e.getTranslationKey());
					if (e.getAmplifier() > 0) {
						name += " " + (e.getAmplifier() + 1);
					}
					int secs = e.getDuration() / 20;
					out.add(name + "  §7" + secs / 60 + ":" + String.format("%02d", secs % 60));
				}
			}
			if (out.isEmpty() && preview) {
				out.add("Velocità 2  §71:30");
				out.add("Forza  §70:45");
			}
			return out;
		}

		@Override
		int width(MinecraftClient mc, boolean preview) {
			int w = 0;
			for (String l : lines(mc, preview)) {
				w = Math.max(w, mc.textRenderer.getStringWidth(l));
			}
			return w == 0 ? 0 : w + 10;
		}

		@Override
		int height(MinecraftClient mc, boolean preview) {
			return lines(mc, preview).size() * 11 + 6;
		}

		@Override
		void draw(MinecraftClient mc, boolean preview) {
			List<String> lines = lines(mc, preview);
			DrawableHelper.fill(0, 0, width(mc, preview), height(mc, preview), BOX);
			int y = 4;
			for (String l : lines) {
				mc.textRenderer.drawWithShadow(l, 5, y, TEXT);
				y += 11;
			}
		}
	}
}
