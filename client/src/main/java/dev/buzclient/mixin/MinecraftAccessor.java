package dev.buzclient.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.services.ProfileResult;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Accesso ai campi di sessione di {@link Minecraft}, per cambiare account dalla schermata principale. */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
	@Mutable
	@Accessor("user")
	void buzclient$setUser(User user);

	@Accessor("profileFuture")
	CompletableFuture<ProfileResult> buzclient$getProfileFuture();

	@Mutable
	@Accessor("profileFuture")
	void buzclient$setProfileFuture(CompletableFuture<ProfileResult> future);

	@Mutable
	@Accessor("userApiService")
	void buzclient$setUserApiService(UserApiService service);

	@Mutable
	@Accessor("userPropertiesFuture")
	void buzclient$setUserPropertiesFuture(CompletableFuture<UserApiService.UserProperties> future);

	@Mutable
	@Accessor("profileKeyPairManager")
	void buzclient$setProfileKeyPairManager(ProfileKeyPairManager manager);

	@Accessor("reportingContext")
	void buzclient$setReportingContext(ReportingContext context);
}
