package dev.buzclient.cosmetic;

import dev.buzclient.sync.SyncState;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.LivingEntity;

/** Trasforma quello che il server Sync dice degli altri giocatori in un {@link Look} da disegnare. */
public final class RemoteLooks {
	private static final float BLEND_SECONDS = 0.25f;
	private static final Map<String, PetMotion> PETS = new ConcurrentHashMap<>();

	private RemoteLooks() {
	}

	/** Look di un altro giocatore, null se non indossa niente e non balla. */
	public static Look of(SyncState.Remote r, LivingEntity entity, String uuid, long now) {
		if (r == null) {
			PETS.remove(uuid);
			return null;
		}
		List<Cosmetic> worn = new ArrayList<>();
		for (String id : r.cosmetics()) {
			Cosmetic c = Cosmetics.get(id);
			if (c != null) {
				worn.add(c);
			}
		}
		Emote emote = r.emote() == null ? null : Emotes.get(r.emote());
		float weight = 0;
		float seconds = (now - r.emoteStart()) / 1000f;
		if (emote != null && r.dancing(now)) {
			// entra e esce dolcemente, come il balletto locale
			float in = seconds / BLEND_SECONDS;
			float out = (SyncState.EMOTE_MS / 1000f - seconds) / BLEND_SECONDS;
			weight = Math.max(0, Math.min(1, Math.min(in, out)));
			weight = weight * weight * (3 - 2 * weight);
		}
		if (worn.isEmpty() && weight <= 0) {
			return null;
		}
		Look look = new Look(worn, emote, seconds, weight);
		if (look.wears(Cosmetic.Slot.SHOULDER)) {
			PetMotion pet = PETS.computeIfAbsent(uuid, k -> new PetMotion());
			pet.update(body(entity));
			look.pet = pet;
		}
		return look;
	}

	/** Posizione e movimento di un giocatore, come li vuole {@link PetMotion}. */
	public static PetMotion.Body body(LivingEntity e) {
		return new PetMotion.Body(e.getX(), e.xo, e.getY(), e.yo, e.getZ(), e.zo, e.onGround(), e.yBodyRot);
	}

	public static void clear() {
		PETS.clear();
	}
}
