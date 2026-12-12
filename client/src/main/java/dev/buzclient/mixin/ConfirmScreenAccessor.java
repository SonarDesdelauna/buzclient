package dev.buzclient.mixin;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.screens.ConfirmScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Solo per i test visivi ({@code BUZ_DEBUG_SCREEN=world}): conferma l'avviso del mondo di prova. */
@Mixin(ConfirmScreen.class)
public interface ConfirmScreenAccessor {
	@Accessor("callback")
	BooleanConsumer buzclient$callback();
}
