package dev.buzclient.legacy.mixin;

import dev.buzclient.legacy.Lang;
import net.minecraft.client.resource.language.I18n;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** I testi di BuzClient (per esempio i nomi dei tasti in Controlli) vengono dai file della mod. */
@Mixin(I18n.class)
abstract class I18nMixin {
	@Inject(method = "translate", at = @At("HEAD"), cancellable = true)
	private static void buzclient$own(String key, Object[] args, CallbackInfoReturnable<String> cir) {
		if (key != null && key.startsWith("buzclient.")) {
			cir.setReturnValue(Lang.get(key, args));
		}
	}
}
