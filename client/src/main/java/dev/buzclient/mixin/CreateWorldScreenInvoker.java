package dev.buzclient.mixin;

import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Solo per i test visivi ({@code BUZ_DEBUG_SCREEN=world}): preme "Crea mondo" senza interazione. */
@Mixin(CreateWorldScreen.class)
public interface CreateWorldScreenInvoker {
	@Invoker("onCreate")
	void buzclient$create();
}
