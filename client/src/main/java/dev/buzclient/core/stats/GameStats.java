package dev.buzclient.core.stats;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Dati raccolti durante il gioco e condivisi dai moduli HUD: clic (CPS), combo/reach, velocità.
 * Viene aggiornato a ogni tick dal client; tutte le letture avvengono sul thread di rendering.
 */
public final class GameStats {
	private static final double SPEED_SMOOTHING = 0.35;

	private final ClickTracker clicks = new ClickTracker();
	private final CombatTracker combat = new CombatTracker(2500);
	private double horizontalSpeed;
	private double speed3d;
	private int lastSelfHurtTime;
	private Vec3 lastPos;
	private final FrameStats frames = new FrameStats(5_000_000_000L, 4096);
	private long lastFrameNs;

	public ClickTracker clicks() {
		return clicks;
	}

	public CombatTracker combat() {
		return combat;
	}

	/** Velocità orizzontale in blocchi al secondo (media mobile). */
	public double horizontalSpeed() {
		return horizontalSpeed;
	}

	/** Velocità includendo l'asse verticale, in blocchi al secondo. */
	public double speed3d() {
		return speed3d;
	}

	/** Statistiche sui tempi degli ultimi 5 secondi di fotogrammi. */
	public FrameStats frames() {
		return frames;
	}

	/** Chiamato una volta per fotogramma dal rendering dell'HUD. */
	public void onFrame() {
		long now = System.nanoTime();
		if (lastFrameNs != 0) {
			frames.add(now - lastFrameNs);
		}
		lastFrameNs = now;
	}

	/** Chiamato quando il giocatore preme un tasto del mouse in gioco (nessuna schermata aperta). */
	public void onMouseClick(int button) {
		clicks.click(button, Util.getMillis());
	}

	/** Chiamato da {@code AttackEntityCallback} lato client. */
	public void onAttack(LocalPlayer player, Entity target) {
		combat.onAttack(target.getId(), distanceToBox(player.getEyePosition(), target.getBoundingBox()), Util.getMillis());
	}

	/** Distanza dall'occhio al punto più vicino della hitbox del bersaglio. */
	static double distanceToBox(Vec3 eye, AABB box) {
		return Math.sqrt(box.distanceToSqr(eye));
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			lastPos = null;
			horizontalSpeed = 0;
			speed3d = 0;
			combat.reset();
			return;
		}
		long now = Util.getMillis();

		// colpo confermato quando il bersaglio inizia l'animazione di danno
		int pending = combat.pendingTarget(now);
		if (pending != -1 && mc.level.getEntity(pending) instanceof LivingEntity target && target.hurtTime > 0) {
			combat.onTargetHurt(pending, now);
		}
		if (player.hurtTime > 0 && lastSelfHurtTime == 0) {
			combat.onSelfHurt();
		}
		lastSelfHurtTime = player.hurtTime;

		Vec3 pos = player.position();
		if (lastPos != null) {
			double dx = pos.x - lastPos.x;
			double dy = pos.y - lastPos.y;
			double dz = pos.z - lastPos.z;
			double h = Math.sqrt(dx * dx + dz * dz) * 20;
			double full = Math.sqrt(dx * dx + dy * dy + dz * dz) * 20;
			// un teletrasporto non deve far schizzare il valore
			if (h < 200) {
				horizontalSpeed += (h - horizontalSpeed) * SPEED_SMOOTHING;
				speed3d += (full - speed3d) * SPEED_SMOOTHING;
			}
		}
		lastPos = pos;
	}
}
