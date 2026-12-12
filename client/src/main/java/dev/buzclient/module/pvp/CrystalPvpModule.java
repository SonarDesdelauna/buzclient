package dev.buzclient.module.pvp;

import dev.buzclient.core.module.Category;
import dev.buzclient.core.module.Module;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.NumberSetting;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.server.level.ParticleStatus;

/**
 * Regolazioni visive per il crystal PvP. Solo visibilità e prestazioni: nessuna azione automatica
 * (niente auto-crystal, auto-totem o simili).
 */
public final class CrystalPvpModule extends Module {
	private static CrystalPvpModule instance;

	private final BoolSetting lowFire;
	private final NumberSetting fireHeight;
	private final NumberSetting explosionParticles;
	private final BoolSetting applyPreset;
	private final BoolSetting fastCrystals;
	private int explosionCounter;

	public CrystalPvpModule() {
		super("crystal_pvp", Category.PVP, true);
		instance = this;
		this.lowFire = add(new BoolSetting("low_fire", "buzclient.setting.low_fire", true));
		this.fireHeight = add(new NumberSetting("fire_height", "buzclient.setting.fire_height", 40, 0, 100, 5));
		this.explosionParticles = add(new NumberSetting("explosion_particles", "buzclient.setting.explosion_particles", 25, 0, 100, 5));
		this.fastCrystals = add(new BoolSetting("fast_crystals", "buzclient.setting.fast_crystals", true));
		this.applyPreset = add(new BoolSetting("apply_pvp_preset", "buzclient.setting.apply_pvp_preset", false));
		applyPreset.onChange(v -> {
			if (v) {
				applyPvpPreset();
				applyPreset.set(false);
			}
		});
	}

	public static CrystalPvpModule get() {
		return instance;
	}

	/**
	 * Fast Crystals: dopo un colpo che il server accetterà, il cristallo sparisce subito lato client invece di
	 * aspettare il pacchetto di rimozione, così la posizione è libera prima. Non invia nulla in più al server.
	 */
	public static boolean fastCrystals() {
		CrystalPvpModule m = instance;
		return m != null && m.isEnabled() && m.fastCrystals.get();
	}

	/** Di quanto abbassare l'overlay del fuoco (in unità schermo, 0 = vanilla), o 0 se disattivato. */
	public static float fireOffset() {
		CrystalPvpModule m = instance;
		if (m == null || !m.isEnabled() || !m.lowFire.get()) {
			return 0f;
		}
		return (float) (0.45 * (1 - m.fireHeight.get() / 100.0));
	}

	/** {@code true} se questa particella di esplosione va scartata (ne tiene solo la percentuale scelta). */
	public static boolean dropExplosionParticle() {
		CrystalPvpModule m = instance;
		if (m == null || !m.isEnabled()) {
			return false;
		}
		int keep = (int) Math.round(m.explosionParticles.get());
		if (keep >= 100) {
			return false;
		}
		if (keep <= 0) {
			return true;
		}
		m.explosionCounter = (m.explosionCounter + 1) % 100;
		return (m.explosionCounter * keep) % 100 >= keep;
	}

	/** Opzioni vanilla consigliate: più FPS e meno disturbi visivi. L'utente può cambiarle di nuovo quando vuole. */
	public static void applyPvpPreset() {
		Minecraft mc = Minecraft.getInstance();
		Options o = mc.options;
		o.particles().set(ParticleStatus.DECREASED);
		o.entityShadows().set(false);
		o.cloudStatus().set(CloudStatus.OFF);
		o.bobView().set(false);
		o.fovEffectScale().set(0.0);
		o.screenEffectScale().set(0.0);
		o.damageTiltStrength().set(0.0);
		o.enableVsync().set(false);
		o.save();
	}
}
