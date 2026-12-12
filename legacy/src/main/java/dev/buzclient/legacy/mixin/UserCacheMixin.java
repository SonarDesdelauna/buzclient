package dev.buzclient.legacy.mixin;

import com.google.common.collect.Lists;
import java.util.List;
import net.minecraft.util.UserCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Un usercache.json vuoto fa chiudere la 1.8.9 all'apertura di un mondo: lo si tratta come un elenco vuoto. */
@Mixin(UserCache.class)
abstract class UserCacheMixin {
	@Redirect(method = "load", at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Lists;reverse(Ljava/util/List;)Ljava/util/List;"))
	private <T> List<T> buzclient$emptyIfNull(List<T> list) {
		return list == null ? Lists.newArrayList() : Lists.reverse(list);
	}
}
