package eu.pb4.farmersdelightpatch.impl.content;

import eu.pb4.polymer.core.api.entity.PolymerEntity;
import eu.pb4.polymer.core.api.entity.PolymerEntityUtils;
import eu.pb4.polymer.core.api.utils.PolymerSyncedObject;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ClientContentProfile;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ResourceCategory;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import java.util.function.Function;

public final class EntityRule<T extends Entity> extends ResourceRule<EntityType<T>>
        implements PolymerSyncedObject<EntityType<?>> {
    private final EntityType<?> vanillaFallback;

    private EntityRule(EntityType<T> type, EntityType<?> vanillaFallback, String minimumNativeVersion) {
        super(type, BuiltInRegistries.ENTITY_TYPE.getKey(type), ResourceCategory.ENTITY, minimumNativeVersion);
        this.vanillaFallback = vanillaFallback;
    }

    public static <T extends Entity> EntityRule<T> register(EntityType<T> type, EntityType<?> fallback) {
        return register(type, fallback, ResourceRule.DEFAULT_NATIVE_VERSION);
    }

    public static <T extends Entity> EntityRule<T> register(
            EntityType<T> type, EntityType<?> fallback, String minimumNativeVersion
    ) {
        EntityRule<T> rule = new EntityRule<>(type, fallback, minimumNativeVersion);
        Function<T, PolymerEntity> constructor = entity -> context -> rule.getPolymerReplacement(type, context);
        PolymerEntityUtils.registerOverlay(type, rule, constructor);
        AdaptiveContentRegistry.register(rule);
        return rule;
    }

    public EntityType<?> vanillaFallback() { return this.vanillaFallback; }

    @Override
    public EntityType<?> getPolymerReplacement(EntityType<?> object, PacketContext context) {
        return this.resolveFor(context) == ClientContentProfile.NATIVE ? this.resource() : this.vanillaFallback;
    }

    @Override
    public boolean canSyncRawToClient(PacketContext context) {
        return this.resolveFor(context) == ClientContentProfile.NATIVE;
    }
}
