package dev.buzclient.mixin;

import dev.buzclient.BuzClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nella lista giocatori (Tab) il logo di BuzClient compare prima del nome di chi lo usa. */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
	private static final FontDescription LOGO_FONT = new FontDescription.Resource(Identifier.fromNamespaceAndPath("buzclient", "logo"));

	@Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
	private void buzclient$logo(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
		BuzClient c = BuzClient.get();
		Minecraft mc = Minecraft.getInstance();
		if (c == null || info == null || info.getProfile() == null) {
			return;
		}
		java.util.UUID id = info.getProfile().id();
		boolean me = mc.player != null && mc.player.getUUID().equals(id);
		if (me || c.sync().usesBuzClient(id)) {
			MutableComponent logo = Component.literal("\ue000").withStyle(s -> s.withFont(LOGO_FONT).withColor(0xFFFFFF));
			cir.setReturnValue(Component.empty().append(logo).append(cir.getReturnValue()));
		}
	}
}
