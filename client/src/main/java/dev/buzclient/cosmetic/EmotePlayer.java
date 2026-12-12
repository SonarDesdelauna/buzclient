package dev.buzclient.cosmetic;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;

/** Balletto in corso del giocatore: passa alla terza persona e si ferma dopo 5 secondi o appena ci si muove, si attacca o si viene colpiti. */
public final class EmotePlayer {
	private static final float BLEND_SECONDS = 0.25f;

	/** Solo per le prove in sviluppo: cosmetici da mostrare al posto di quelli indossati. */
	public static java.util.List<Cosmetic> debugWorn;

	private final PetMotion pet = new PetMotion();
	private Emote emote;
	private long since;
	/** Momento dello stop, 0 se il balletto è in corso. */
	private long stoppedAt;
	private CameraType cameraBefore;

	public boolean playing() {
		return emote != null && stoppedAt == 0;
	}

	public void play(Emote e) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer p = mc.player;
		if (p == null || blocked(p)) {
			return;
		}
		if (!playing()) {
			cameraBefore = mc.options.getCameraType();
			mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		}
		emote = e;
		since = System.currentTimeMillis();
		stoppedAt = 0;
		dev.buzclient.BuzClient c = dev.buzclient.BuzClient.get();
		if (c != null) {
			c.sync().emote(e.id());
		}
	}

	private static boolean blocked(LocalPlayer p) {
		return !p.isAlive() || p.isPassenger() || p.isSleeping() || p.isSpectator() || p.isFallFlying() || p.isSwimming();
	}

	public void stop() {
		if (!playing()) {
			return;
		}
		stoppedAt = System.currentTimeMillis();
		dev.buzclient.BuzClient c = dev.buzclient.BuzClient.get();
		if (c != null) {
			c.sync().emote(null);
		}
		Options o = Minecraft.getInstance().options;
		// se nel frattempo la visuale è stata cambiata a mano resta quella
		if (o.getCameraType() == CameraType.THIRD_PERSON_BACK && cameraBefore != null) {
			o.setCameraType(cameraBefore);
		}
	}

	public void tick(Minecraft mc) {
		if (emote == null) {
			return;
		}
		LocalPlayer p = mc.player;
		if (p == null) {
			stop();
			emote = null;
			return;
		}
		if (!playing()) {
			if (System.currentTimeMillis() - stoppedAt > BLEND_SECONDS * 1000) {
				emote = null;
			}
			return;
		}
		Options o = mc.options;
		if (System.currentTimeMillis() - since >= (Emote.SECONDS - BLEND_SECONDS) * 1000) {
			stop();
			return;
		}
		boolean moved = mc.gui.screen() == null && (o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown()
				|| o.keyJump.isDown() || o.keyShift.isDown() || o.keyAttack.isDown() || o.keyUse.isDown());
		if (moved || p.hurtTime > 0 || blocked(p)) {
			stop();
		}
	}

	/** Look del giocatore in questo istante, null se non ha né cosmetici né balletti. */
	public Look look(Wardrobe wardrobe) {
		long now = System.currentTimeMillis();
		float weight = 0;
		if (emote != null) {
			weight = Math.min(1, (now - since) / 1000f / BLEND_SECONDS);
			if (stoppedAt != 0) {
				weight = Math.min(weight, 1 - (now - stoppedAt) / 1000f / BLEND_SECONDS);
			}
			weight = Math.max(0, weight);
			weight = weight * weight * (3 - 2 * weight);
		}
		java.util.List<Cosmetic> worn = debugWorn != null ? debugWorn : wardrobe.worn();
		if (weight <= 0 && worn.isEmpty()) {
			return null;
		}
		Look look = new Look(worn, emote, (now - since) / 1000f, weight);
		LocalPlayer p = Minecraft.getInstance().player;
		if (p != null && look.wears(Cosmetic.Slot.SHOULDER)) {
			pet.update(RemoteLooks.body(p));
			look.pet = pet;
		}
		return look;
	}
}
