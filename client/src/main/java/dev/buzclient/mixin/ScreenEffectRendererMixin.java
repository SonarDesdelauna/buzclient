package dev.buzclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.buzclient.module.pvp.CrystalPvpModule;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fuoco basso: abbassa l'overlay del fuoco in prima persona così non copre la visuale. */
@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
	@Inject(method = /*? if >=26.1 {*/"submitFire"/*?} else {*//*"renderFire"*//*?}*/, at = @At("HEAD"))
	private static void buzclient$lowFirePush(PoseStack pose, /*? if >=26.1 {*/SubmitNodeCollector/*?} else {*//*net.minecraft.client.renderer.MultiBufferSource*//*?}*/ collector, TextureAtlasSprite sprite, CallbackInfo ci) {
		pose.pushPose();
		float off = CrystalPvpModule.fireOffset();
		if (off > 0) {
			pose.translate(0f, -off, 0f);
		}
	}

	@Inject(method = /*? if >=26.1 {*/"submitFire"/*?} else {*//*"renderFire"*//*?}*/, at = @At("RETURN"))
	private static void buzclient$lowFirePop(PoseStack pose, /*? if >=26.1 {*/SubmitNodeCollector/*?} else {*//*net.minecraft.client.renderer.MultiBufferSource*//*?}*/ collector, TextureAtlasSprite sprite, CallbackInfo ci) {
		pose.popPose();
	}
}
