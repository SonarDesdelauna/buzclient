package dev.buzclient.legacy.mixin;

import dev.buzclient.legacy.BuzLegacy;
import net.minecraft.client.render.CameraView;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prestazioni: oggetti, mob e altre entità lontane non si disegnano. I giocatori si vedono sempre. */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void buzclient$cull(Entity entity, CameraView view, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
		int d = BuzLegacy.config().entityDistance;
		if (d > 0 && !(entity instanceof PlayerEntity) && entity.squaredDistanceTo(x, y, z) > (double) d * d) {
			cir.setReturnValue(false);
		}
	}
}
