package dev.buzclient.cosmetic;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Particelle che escono dai cosmetici in testa: poche da fermi, di più mentre si cammina, e restano indietro lungo
 * la strada fatta. Solo nel mondo del giocatore, mai nelle anteprime.
 */
public final class CosmeticParticles {
	private static final Map<Entity, Integer> LAST_TICK = new WeakHashMap<>();
	private static final RandomSource RANDOM = RandomSource.create();

	private CosmeticParticles() {
	}

	/** Da chiamare quando si prepara il disegno di un giocatore; emette al massimo una volta per tick. */
	public static void emit(Entity entity, Look look) {
		if (look == null || look.worn.isEmpty() || entity.level() == null) {
			return;
		}
		Integer last = LAST_TICK.put(entity, entity.tickCount);
		if (last != null && last == entity.tickCount) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		// in prima persona le particelle davanti agli occhi darebbero fastidio
		if (entity == mc.player && mc.options.getCameraType().isFirstPerson() || entity.isInvisible()) {
			return;
		}
		Vec3 v = entity.getDeltaMovement();
		double speed = Math.min(1, Math.sqrt(v.x * v.x + v.z * v.z) / 0.2);
		for (Cosmetic c : look.worn) {
			switch (c.id()) {
				case "flame_crown" -> crown(entity, speed);
				case "halo" -> halo(entity, speed, ParticleTypes.END_ROD, 0.25);
				case "dark_halo" -> halo(entity, speed, ParticleTypes.SMOKE, 0.5);
				default -> {
				}
			}
		}
	}

	/** Lingue di fuoco e un filo di fumo che si staccano dalla corona e salgono. */
	private static void crown(Entity e, double speed) {
		if (RANDOM.nextFloat() < 0.25 + 0.75 * speed) {
			spawn(e, ParticleTypes.SMALL_FLAME, 0.32, e.getBbHeight() + 0.05, 0.01 + 0.02 * RANDOM.nextFloat());
		}
		if (RANDOM.nextFloat() < 0.03 + 0.1 * speed) {
			spawn(e, ParticleTypes.SMOKE, 0.25, e.getBbHeight() + 0.3, 0.03);
		}
	}

	/** Scintille che cadono dall'aureola, più fitte quando si cammina. */
	private static void halo(Entity e, double speed, ParticleOptions type, double rate) {
		if (RANDOM.nextFloat() < rate * (0.15 + speed)) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double r = 0.22;
			e.level().addParticle(type, e.getX() + Math.cos(a) * r, e.getY() + e.getBbHeight() + 0.28, e.getZ() + Math.sin(a) * r,
					0, -0.01 - 0.01 * RANDOM.nextDouble(), 0);
		}
	}

	private static void spawn(Entity e, ParticleOptions type, double spread, double height, double up) {
		double a = RANDOM.nextDouble() * Math.PI * 2;
		double r = spread * Math.sqrt(RANDOM.nextDouble());
		e.level().addParticle(type, e.getX() + Math.cos(a) * r, e.getY() + height, e.getZ() + Math.sin(a) * r, 0, up, 0);
	}
}
