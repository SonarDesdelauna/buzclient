package dev.buzclient.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;

/** Zoom sulla 1.21: lì il campo visivo lo calcola GameRenderer, non la telecamera. */
@Mixin(GameRenderer.class)
public abstract class GameRendererFovMixin {
	//? if <26.1 {
	/*@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "getFov", at = @org.spongepowered.asm.mixin.injection.At("RETURN"))
	private float buzclient$zoom(float fov) {
		dev.buzclient.module.visual.ZoomModule zoom = dev.buzclient.module.visual.ZoomModule.get();
		return zoom == null ? fov : zoom.fov(fov);
	}
	*///?}
}
