package dev.buzclient.legacy.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.buzclient.legacy.sync.LegacySync;
import java.io.InputStream;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nella lista giocatori (Tab) il logo di BuzClient compare prima del nome di chi lo usa. */
@Mixin(PlayerListHud.class)
abstract class PlayerListHudMixin {
	/** Codice di formato che il gioco ignora: segna i nomi da disegnare col logo. Due spazi (8 pixel) lasciano il posto al logo. */
	private static final String MARK = "\u00a7y";
	private static final String GAP = "  ";
	private static Identifier logo;

	@Inject(method = "getPlayerName", at = @At("RETURN"), cancellable = true)
	private void buzclient$mark(PlayerListEntry entry, CallbackInfoReturnable<String> cir) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (entry == null || entry.getProfile() == null) {
			return;
		}
		java.util.UUID id = entry.getProfile().getId();
		boolean me = mc.player != null && mc.player.getUuid().equals(id);
		if (me || LegacySync.get().usesBuzClient(id)) {
			cir.setReturnValue(MARK + GAP + cir.getReturnValue());
		}
	}

	@Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/font/TextRenderer;drawWithShadow(Ljava/lang/String;FFI)I"))
	private int buzclient$logo(TextRenderer text, String s, float x, float y, int color) {
		if (s != null && s.contains(MARK)) {
			Identifier id = logo();
			if (id != null) {
				MinecraftClient.getInstance().getTextureManager().bindTexture(id);
				GlStateManager.color(1, 1, 1, 1);
				GlStateManager.enableBlend();
				DrawableHelper.drawTexture((int) x, (int) y, 0, 0, 8, 8, 8, 8);
			}
		}
		return text.drawWithShadow(s, x, y, color);
	}

	private static Identifier logo() {
		if (logo == null) {
			try (InputStream in = PlayerListHudMixin.class.getResourceAsStream("/assets/buzclient/textures/logo.png")) {
				if (in == null) {
					return null;
				}
				NativeImageBackedTexture t = new NativeImageBackedTexture(javax.imageio.ImageIO.read(in));
				Identifier id = new Identifier("buzclient", "tab_logo");
				MinecraftClient.getInstance().getTextureManager().loadTexture(id, t);
				logo = id;
			} catch (Exception e) {
				return null;
			}
		}
		return logo;
	}
}
