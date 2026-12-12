package dev.buzclient.legacy.mixin;

import dev.buzclient.cosmetic.LegacyCosmetics;
import dev.buzclient.cosmetic.Pose;
import net.minecraft.client.render.entity.model.BiPedModel;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Balletti degli altri giocatori BuzClient: la posa sostituisce quella normale (braccia e gambe restano dritte). Sul
 * modello base, così la seguono anche armatura e secondo strato della skin.
 */
@Mixin(BiPedModel.class)
abstract class PlayerEntityModelMixin {
	@Inject(method = "setAngles", at = @At("TAIL"))
	private void buzclient$dance(float a, float b, float c, float d, float e, float f, Entity entity, CallbackInfo ci) {
		if (entity == null) {
			return;
		}
		LegacyCosmetics.Dance dance = LegacyCosmetics.dance(entity.getUuid());
		if (dance == null) {
			return;
		}
		BiPedModel m = (BiPedModel) (Object) this;
		Pose p = dance.pose();
		float w = dance.weight();
		apply(m.head, p, Pose.HEAD, w);
		apply(m.hat, p, Pose.HEAD, w);
		apply(m.body, p, Pose.BODY, w);
		apply(m.rightArm, p, Pose.RIGHT_ARM, w);
		apply(m.leftArm, p, Pose.LEFT_ARM, w);
		apply(m.rightLeg, p, Pose.RIGHT_LEG, w);
		apply(m.leftLeg, p, Pose.LEFT_LEG, w);
	}

	private static void apply(ModelPart part, Pose pose, int i, float w) {
		float[] pos = pose.pos[i];
		float[] rot = pose.rot[i];
		part.pivotX += (pos[0] - part.pivotX) * w;
		part.pivotY += (pos[1] - part.pivotY) * w;
		part.pivotZ += (pos[2] - part.pivotZ) * w;
		part.posX += (rot[0] - part.posX) * w;
		part.posY += (rot[1] - part.posY) * w;
		part.posZ += (rot[2] - part.posZ) * w;
	}
}
