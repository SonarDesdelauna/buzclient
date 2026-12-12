package dev.buzclient.mixin;

import dev.buzclient.gui.Theme;
import net.minecraft.network.chat.FontDescription;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Testo nitido anche in Minecraft (chat, menu, scritte del gioco): il font normale viene sostituito da Inter,
 * rasterizzato alla dimensione reale in pixel dello schermo. I font speciali (pack dei server, simboli) restano.
 * Si spegne dalle impostazioni del client.
 */
@Mixin(targets = "net.minecraft.client.gui.font.FontManager$CachedFontProvider")
public abstract class SmoothFontMixin {
	@ModifyVariable(method = "glyphs", at = @At("HEAD"), argsOnly = true)
	private FontDescription buzclient$smooth(FontDescription description) {
		if (FontDescription.DEFAULT.equals(description) && Theme.smoothGameFont()) {
			return Theme.gameFont();
		}
		return description;
	}
}
