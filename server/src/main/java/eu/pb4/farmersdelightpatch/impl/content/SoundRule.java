package eu.pb4.farmersdelightpatch.impl.content;

import eu.pb4.polymer.core.api.utils.PolymerSyncedObject;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ClientContentProfile;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ResourceCategory;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

public final class SoundRule extends ResourceRule<SoundEvent> implements PolymerSyncedObject<SoundEvent> {
    private final SoundEvent vanillaFallback;

    private SoundRule(SoundEvent sound, SoundEvent fallback, String minimumNativeVersion) {
        super(sound, BuiltInRegistries.SOUND_EVENT.getKey(sound), ResourceCategory.SOUND, minimumNativeVersion);
        this.vanillaFallback = fallback;
    }

    public static SoundRule register(SoundEvent sound, SoundEvent fallback) {
        return register(sound, fallback, ResourceRule.DEFAULT_NATIVE_VERSION);
    }

    public static SoundRule register(SoundEvent sound, SoundEvent fallback, String minimumNativeVersion) {
        SoundRule rule = new SoundRule(sound, fallback, minimumNativeVersion);
        PolymerSyncedObject.setSyncedObject(BuiltInRegistries.SOUND_EVENT, sound, rule);
        AdaptiveContentRegistry.register(rule);
        return rule;
    }

    public SoundEvent vanillaFallback() { return this.vanillaFallback; }

    @Override
    public SoundEvent getPolymerReplacement(SoundEvent object, PacketContext context) {
        return this.resolveFor(context) == ClientContentProfile.VANILLA ? this.vanillaFallback : this.resource();
    }

    @Override
    public boolean canSyncRawToClient(PacketContext context) {
        return this.resolveFor(context) == ClientContentProfile.NATIVE;
    }
}
