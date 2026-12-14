package dev.buzclient.legacy.mixin;

import dev.buzclient.legacy.ui.Style;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tutti i pulsanti di Minecraft nello stile BuzClient. Gli slider e i pulsanti speciali hanno classi loro e restano com'erano. */
@Mixin(ButtonWidget.class)
public abstract class ButtonWidgetMixin {
	@Shadow
	protected int width;
	@Shadow
	protected int height;
	@Shadow
	public int x;
	@Shadow
	public int y;
	@Shadow
	public String message;
	@Shadow
	public boolean active;
	@Shadow
	public boolean visible;
	@Shadow
	protected boolean hovered;

	@Shadow
	protected abstract void mouseDragged(MinecraftClient client, int mouseX, int mouseY);

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void buzclient$render(MinecraftClient mc, int mouseX, int mouseY, CallbackInfo ci) {
		if ((Object) this.getClass() != ButtonWidget.class) {
			return;
		}
		ci.cancel();
		if (!visible) {
			return;
		}
		hovered = mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
		Style.button(mc, x, y, width, height, message, hovered, active);
		mouseDragged(mc, mouseX, mouseY);
	}
}
