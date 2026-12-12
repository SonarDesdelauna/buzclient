package dev.buzclient.mixin;

import dev.buzclient.core.stats.TotemPopTracker;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Legge (senza modificarli) gli eventi totem/morte dei giocatori per il contatore dei totem. */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	@Inject(method = "handleEntityEvent", at = @At("TAIL"))
	private void buzclient$totemPops(ClientboundEntityEventPacket packet, CallbackInfo ci) {
		byte id = packet.getEventId();
		if (id != TotemPopTracker.EVENT_TOTEM && id != TotemPopTracker.EVENT_DEATH) {
			return;
		}
		ClientPacketListener self = (ClientPacketListener) (Object) this;
		if (self.getLevel() == null) {
			return;
		}
		Entity e = packet.getEntity(self.getLevel());
		if (e instanceof Player p) {
			TotemPopTracker.onEntityEvent(p.getUUID(), p.getGameProfile().name(), id, net.minecraft.util.Util.getMillis());
		}
	}
}
