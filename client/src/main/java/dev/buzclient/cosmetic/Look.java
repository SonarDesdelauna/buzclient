package dev.buzclient.cosmetic;

import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;

/** Cosmetici indossati e posa del balletto in corso, agganciati allo stato di rendering di un giocatore. */
public final class Look {
	public static final RenderStateDataKey<Look> KEY = RenderStateDataKey.create(() -> "buzclient look");

	public final List<Cosmetic> worn;
	public final Emote emote;
	/** Movimento dell'animaletto sulla spalla. */
	PetMotion pet = PetMotion.STILL;
	private final float weight;
	private final float seconds;
	private Pose pose;
	private boolean straightArms;
	private boolean straightLegs;

	/** {@code weight}: quanto la posa del balletto prevale su quella normale, da 0 a 1. */
	public Look(List<Cosmetic> worn, Emote emote, float seconds, float weight) {
		this.worn = worn;
		this.emote = weight > 0 ? emote : null;
		this.weight = weight;
		this.seconds = seconds;
	}

	float weight() {
		return emote == null ? 0 : weight;
	}

	/** Da chiamare quando si conosce l'armatura, prima di disegnare. */
	public void wearing(boolean armsCovered, boolean legsCovered) {
		straightArms = armsCovered;
		straightLegs = legsCovered;
		pose = null;
	}

	private Pose pose() {
		if (pose == null && emote != null) {
			pose = new Pose().solve(emote, seconds, straightArms, straightLegs);
		}
		return pose;
	}

	/** Piega di un arto in radianti, già attenuata all'inizio e alla fine del balletto. */
	public float bend(int part) {
		return emote == null ? 0 : pose().bend[part] * weight;
	}

	public boolean isEmpty() {
		return worn.isEmpty() && emote == null;
	}

	public boolean wears(Cosmetic.Slot slot) {
		return worn.stream().anyMatch(c -> c.slot() == slot);
	}

	/** Mette il modello nella posa del balletto; va chiamato dopo l'animazione normale. */
	public void applyPose(PlayerModel m) {
		if (pose() == null) {
			return;
		}
		apply(m.root(), Pose.ROOT);
		apply(m.head, Pose.HEAD);
		apply(m.body, Pose.BODY);
		apply(m.rightArm, Pose.RIGHT_ARM);
		apply(m.leftArm, Pose.LEFT_ARM);
		apply(m.rightLeg, Pose.RIGHT_LEG);
		apply(m.leftLeg, Pose.LEFT_LEG);
		// gli arti piegati li disegna CosmeticLayer
		m.rightArm.visible &= bend(Pose.RIGHT_ARM) == 0;
		m.leftArm.visible &= bend(Pose.LEFT_ARM) == 0;
		m.rightLeg.visible &= bend(Pose.RIGHT_LEG) == 0;
		m.leftLeg.visible &= bend(Pose.LEFT_LEG) == 0;
	}

	private void apply(ModelPart part, int i) {
		float[] p = pose.pos[i];
		float[] r = pose.rot[i];
		part.x += (p[0] - part.x) * weight;
		part.y += (p[1] - part.y) * weight;
		part.z += (p[2] - part.z) * weight;
		part.xRot += (r[0] - part.xRot) * weight;
		part.yRot += (r[1] - part.yRot) * weight;
		part.zRot += (r[2] - part.zRot) * weight;
	}
}
