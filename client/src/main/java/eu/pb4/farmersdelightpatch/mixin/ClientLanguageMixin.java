package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.farmersdelightpatch.client.compat.ClientTranslationStore;
import net.minecraft.client.resources.language.ClientLanguage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Reads server-provided translation overrides only in the optional client companion. */
@Mixin(ClientLanguage.class)
public abstract class ClientLanguageMixin {
    @Inject(method = "getOrDefault(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;",
            at = @At("HEAD"), cancellable = true)
    private void farmersdelightpatch$serverTranslation(
            String key, String fallback, CallbackInfoReturnable<String> cir
    ) {
        String value = ClientTranslationStore.get(key);
        if (value != null) {
            cir.setReturnValue(value);
        }
    }

    @Inject(method = "has(Ljava/lang/String;)Z", at = @At("HEAD"), cancellable = true)
    private void farmersdelightpatch$serverHasTranslation(
            String key, CallbackInfoReturnable<Boolean> cir
    ) {
        if (ClientTranslationStore.contains(key)) {
            cir.setReturnValue(true);
        }
    }
}
