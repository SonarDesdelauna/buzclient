package dev.buzclient.mixin;

import dev.buzclient.gui.Notifications;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gli avvisi di sistema di Minecraft (salvataggi, server, pacchetti...) diventano notifiche di BuzClient. */
@Mixin(SystemToast.class)
public abstract class SystemToastMixin {
	@Inject(method = "add", at = @At("HEAD"), cancellable = true)
	private static void buzclient$add(ToastManager m, SystemToast.SystemToastId id, Component title, Component text, CallbackInfo ci) {
		Notifications.show(id, title.getString(), text == null ? null : text.getString(), (net.minecraft.resources.Identifier) null);
		ci.cancel();
	}

	@Inject(method = "addOrUpdate", at = @At("HEAD"), cancellable = true)
	private static void buzclient$addOrUpdate(ToastManager m, SystemToast.SystemToastId id, Component title, Component text, CallbackInfo ci) {
		Notifications.show(id, title.getString(), text == null ? null : text.getString(), (net.minecraft.resources.Identifier) null);
		ci.cancel();
	}
}
