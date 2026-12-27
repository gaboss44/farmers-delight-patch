package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.polymer.rsm.api.RegistrySyncUtils;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps Farmer's Delight's static registry entries out of Fabric registry sync.
 *
 * <p>Visual Polymer overlays cover only the registries with representation APIs.
 * Farmer's Delight also contributes static entries to registries such as menus,
 * recipe serializers, triggers and loot functions. Those entries are unknown to
 * vanilla clients and must not be included in the initial registry-sync map.</p>
 *
 * <p>Dynamic registries are intentionally left alone. They are not entries in
 * {@link BuiltInRegistries#REGISTRY} and have separate world/data synchronization.</p>
 */
@Mixin(MappedRegistry.class)
public abstract class FarmersDelightRegistrySyncMixin<T> {
    @Inject(method = "register", at = @At("RETURN"))
    private void farmersdelightpatch$markStaticEntriesServerOnly(
            ResourceKey<T> key,
            T value,
            RegistrationInfo registrationInfo,
            CallbackInfoReturnable<Holder.Reference<T>> cir
    ) {
        if (!"farmersdelight".equals(key.identifier().getNamespace())) {
            return;
        }

        @SuppressWarnings("unchecked")
        Registry<T> registry = (Registry<T>) (Object) this;

        // Do not change datapack/world registries: only target static built-ins.
        if (BuiltInRegistries.REGISTRY.getValue(registry.key().identifier()) != registry) {
            return;
        }

        RegistrySyncUtils.setServerEntry(registry, value);
    }
}
