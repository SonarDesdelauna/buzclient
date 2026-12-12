package dev.buzclient.mixin;

import dev.buzclient.gui.Notifications;
import dev.buzclient.gui.UiIcons;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Le notifiche di Minecraft diventano schede di BuzClient in alto a destra. */
@Mixin(ToastManager.class)
public abstract class ToastsMixin {
	@Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
	private void buzclient$add(Toast toast, CallbackInfo ci) {
		if (toast instanceof AdvancementToast a) {
			var holder = ((AdvancementToastAccessor) a).buzclient$advancement();
			DisplayInfo d = holder.value().display().orElse(null);
			if (d != null) {
				//? if >=26.1 {
				Notifications.show(holder.id(), d.type().getDisplayName().getString(), d.title().getString(), d.icon().create());
				//?} else
				/*Notifications.show(holder.id(), d.getType().getDisplayName().getString(), d.getTitle().getString(), d.getIcon());*/
			}
			ci.cancel();
		} else if (toast instanceof RecipeToast) {
			Notifications.show("recipe", Component.translatable("recipe.toast.title").getString(), Component.translatable("recipe.toast.description").getString(),
					new ItemStack(Items.CRAFTING_TABLE));
			ci.cancel();
		}
	}

	/** La canzone di Minecraft che parte. */
	@Inject(method = "showNowPlayingToast", at = @At("HEAD"), cancellable = true)
	private void buzclient$music(CallbackInfo ci) {
		String key = Minecraft.getInstance().getMusicManager().getCurrentMusicTranslationKey();
		if (key != null) {
			Notifications.show("mc-music", "♪ " + I18n.get(key), null, UiIcons.NOTE);
		}
		ci.cancel();
	}

	//? if >=26.1 {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	//?} else
	/*@Inject(method = "render", at = @At("TAIL"))*/
	private void buzclient$render(GuiGraphicsExtractor g, CallbackInfo ci) {
		Notifications.render(g, g.guiWidth());
	}

	@Inject(method = "clear", at = @At("HEAD"))
	private void buzclient$clear(CallbackInfo ci) {
		Notifications.clear();
	}
}
