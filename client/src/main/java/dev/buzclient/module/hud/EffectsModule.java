package dev.buzclient.module.hud;

import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudModule;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.render.Colors;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** Effetti attivi con icona, livello e tempo rimanente; lampeggiano negli ultimi 10 secondi. */
public final class EffectsModule extends HudModule {
	private static final int ICON = 18;
	private static final int ROW = 20;

	private final BoolSetting hideVanilla;
	private final BoolSetting showName;
	private final BoolSetting blink;
	private final List<MobEffectInstance> effects = new ArrayList<>();
	private List<MobEffectInstance> sample;

	public EffectsModule() {
		super("effects", true, new HudPosition(HudAnchor.TOP_RIGHT, -0.005f, 0.06f), false);
		this.hideVanilla = add(new BoolSetting("hide_vanilla", "buzclient.setting.hide_vanilla_effects", true));
		this.showName = add(new BoolSetting("show_name", "buzclient.setting.show_name", true));
		this.blink = add(new BoolSetting("blink", "buzclient.setting.blink", true));
	}

	/** Vero se gli effetti di Minecraft vanno nascosti perché li mostra questo modulo. */
	public boolean replacesVanilla() {
		return isEnabled() && hideVanilla.get();
	}

	private List<MobEffectInstance> effects(Minecraft mc) {
		effects.clear();
		if (mc.player != null) {
			for (MobEffectInstance e : mc.player.getActiveEffects()) {
				if (e.showIcon()) {
					effects.add(e);
				}
			}
			effects.sort(null);
			java.util.Collections.reverse(effects);
		}
		if (effects.isEmpty() && editing()) {
			if (sample == null) {
				sample = List.of(new MobEffectInstance(MobEffects.SPEED, 20 * 95, 1),
						new MobEffectInstance(MobEffects.STRENGTH, 20 * 8, 0),
						new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 300, 0));
			}
			effects.addAll(sample);
		}
		return effects;
	}

	@Override
	public boolean shouldRender(Minecraft mc) {
		return !effects(mc).isEmpty();
	}

	private String name(MobEffectInstance e) {
		String n = e.getEffect().value().getDisplayName().getString();
		int level = e.getAmplifier() + 1;
		if (level > 1) {
			n += " " + (level <= 10 ? Component.translatable("enchantment.level." + level).getString() : String.valueOf(level));
		}
		return n;
	}

	/** Durata in tick → "m:ss", oppure "∞" se infinita. */
	static String duration(int ticks, boolean infinite) {
		if (infinite) {
			return "∞";
		}
		int seconds = Math.max(0, ticks / 20);
		int h = seconds / 3600;
		int m = seconds / 60 % 60;
		int s = seconds % 60;
		return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
	}

	private static String duration(MobEffectInstance e) {
		return duration(e.getDuration(), e.isInfiniteDuration());
	}

	@Override
	public int contentWidth(Minecraft mc) {
		int w = 0;
		for (MobEffectInstance e : effects(mc)) {
			int tw = font().width(duration(e));
			if (showName.get()) {
				tw = Math.max(tw, font().width(name(e)));
			}
			w = Math.max(w, tw);
		}
		return ICON + 4 + w;
	}

	@Override
	public int contentHeight(Minecraft mc) {
		return Math.max(1, effects(mc).size()) * ROW - 2;
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
		List<MobEffectInstance> list = effects(mc);
		long now = Util.getMillis();
		for (int i = 0; i < list.size(); i++) {
			MobEffectInstance e = list.get(i);
			int y = i * ROW;
			float alpha = 1f;
			if (blink.get() && !e.isInfiniteDuration() && e.endsWithin(200)) {
				// lampeggio sempre più rapido verso la fine
				float period = 200 + e.getDuration() * 4f;
				alpha = 0.35f + 0.65f * (float) (0.5 + 0.5 * Math.cos(now * Math.PI * 2 / period));
			}
			g.blitSprite(RenderPipelines.GUI_TEXTURED, Hud.getMobEffectSprite(e.getEffect()), 0, y, ICON, ICON, ARGB.white(alpha));
			int color = Colors.fade(textColor.argb(), alpha);
			if (showName.get()) {
				g.text(font(), name(e), ICON + 4, y, color, shadow.get());
				g.text(font(), duration(e), ICON + 4, y + 10, Colors.fade(0xFFAAAAAA, alpha), shadow.get());
			} else {
				g.text(font(), duration(e), ICON + 4, y + 5, color, shadow.get());
			}
		}
	}
}
