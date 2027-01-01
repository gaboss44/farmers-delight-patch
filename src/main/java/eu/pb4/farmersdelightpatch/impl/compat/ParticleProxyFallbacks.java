package eu.pb4.farmersdelightpatch.impl.compat;

import eu.pb4.farmersdelightpatch.impl.FarmersDelightPolymerPatch;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;

/**
 * Native particles remain untouched. Legacy clients receive an explicit vanilla
 * effect, or an FD item-model particle when the Polymer pack or local FD assets are available.
 */
public final class ParticleProxyFallbacks {
    private ParticleProxyFallbacks() {
    }

    public static ParticleOptions get(String particlePath, PacketContext context) {
        if (ClientVisualProfileProvider.hasNativeParticleCompatibility(context)) {
            return vanillaFallback(particlePath);
        }

        ClientVisualProfileProvider.VisualProfile profile =
                ClientVisualProfileProvider.getVisualProfile(context);
        if (profile != ClientVisualProfileProvider.VisualProfile.POLYMER_PACK
                && profile != ClientVisualProfileProvider.VisualProfile.LOCAL_ASSETS) {
            return vanillaFallback(particlePath);
        }

        switch (particlePath) {
            case "star", "steam", "sparkle" -> { }
            default -> throw new IllegalStateException(
                    "Missing Polymer particle model for Farmer's Delight particle " + particlePath);
        }

        ItemStack carrier = new ItemStack(Items.PAPER);
        carrier.set(DataComponents.ITEM_MODEL,
                Identifier.fromNamespaceAndPath(FarmersDelightPolymerPatch.MOD_ID, "particle/" + particlePath));
        return new ItemParticleOption(ParticleTypes.ITEM,
                new ItemStackTemplate(carrier.typeHolder(), carrier.getCount(), carrier.getComponentsPatch()));
    }

    public static ParticleOptions vanillaFallback(String particlePath) {
        return switch (particlePath) {
            case "star" -> ParticleTypes.FIREWORK;
            case "steam" -> ParticleTypes.CLOUD;
            case "sparkle" -> ParticleTypes.HAPPY_VILLAGER;
            default -> throw new IllegalStateException(
                    "Missing vanilla particle carrier for Farmer's Delight particle " + particlePath);
        };
    }
}
