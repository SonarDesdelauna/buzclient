package dev.buzclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.buzclient.module.visual.FreelookModule;
import dev.buzclient.module.visual.ZoomModule;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Zoom e freelook: il primo stringe il campo visivo, nel secondo la telecamera usa il proprio angolo invece di quello del giocatore, che non cambia. */
@Mixin(Camera.class)
public abstract class CameraMixin {
	//? if >=26.1 {
	@Inject(method = "update", at = @At("HEAD"))
	private void buzclient$updateFreelook(DeltaTracker deltaTracker, CallbackInfo ci) {
	//?} else {
	/*@Inject(method = "setup", at = @At("HEAD"))
	private void buzclient$updateFreelook(net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity entity, boolean detached, boolean mirror, float delta, CallbackInfo ci) {
	*///?}
		FreelookModule m = FreelookModule.get();
		if (m != null) {
			m.update(Minecraft.getInstance());
		}
		ZoomModule zoom = ZoomModule.get();
		if (zoom != null) {
			zoom.update(Minecraft.getInstance());
		}
	}

	//? if >=26.1 {
	@ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
	private float buzclient$zoom(float fov) {
		ZoomModule zoom = ZoomModule.get();
		return zoom == null ? fov : zoom.fov(fov);
	}
	//?}

	@ModifyExpressionValue(method = /*? if >=26.1 {*/"alignWithEntity"/*?} else {*//*"setup"*//*?}*/,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
	private float buzclient$freelookYaw(float original) {
		FreelookModule m = FreelookModule.get();
		return m != null && m.active() ? m.yaw() : original;
	}

	@ModifyExpressionValue(method = /*? if >=26.1 {*/"alignWithEntity"/*?} else {*//*"setup"*//*?}*/,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
	private float buzclient$freelookPitch(float original) {
		FreelookModule m = FreelookModule.get();
		return m != null && m.active() ? m.pitch() : original;
	}
}
