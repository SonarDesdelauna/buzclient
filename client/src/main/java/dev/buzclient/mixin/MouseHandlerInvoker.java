package dev.buzclient.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;

/** Nella 1.21 i metodi del mouse sono privati: servono solo alle prove automatiche di {@code DevScreens}. */
@Mixin(MouseHandler.class)
public interface MouseHandlerInvoker {
	//? if <26.1 {
	/*@org.spongepowered.asm.mixin.gen.Invoker("onMove")
	void buzclient$onMove(long window, double x, double y);

	@org.spongepowered.asm.mixin.gen.Invoker("onButton")
	void buzclient$onButton(long window, net.minecraft.client.input.MouseButtonInfo button, int action);
	*///?}
}
