package eu.pb4.farmersdelightpatch.impl.content;

import eu.pb4.factorytools.api.block.FactoryBlock;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ClientContentProfile;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;

public final class CookingPotBlockRule extends BlockRule {
    public enum InventoryView { NATIVE_MENU, PACK_GUI, VANILLA_GUI }

    private CookingPotBlockRule(Block block, FactoryBlock fallback, String minimumNativeVersion) {
        super(block, fallback, minimumNativeVersion);
    }

    public static CookingPotBlockRule register(Block block) {
        return register(block, ResourceRule.DEFAULT_NATIVE_VERSION);
    }

    public static CookingPotBlockRule register(Block block, String minimumNativeVersion) {
        CookingPotBlockRule rule = new CookingPotBlockRule(
                block, requireFallback(block), minimumNativeVersion
        );
        rule.install();
        return rule;
    }

    public InventoryView inventoryView(ServerPlayer player) {
        return switch (this.resolveFor(player)) {
            case NATIVE -> InventoryView.NATIVE_MENU;
            case PACK -> InventoryView.PACK_GUI;
            case VANILLA -> InventoryView.VANILLA_GUI;
        };
    }

    public boolean usesNativeInventory(ServerPlayer player) {
        return this.inventoryView(player) == InventoryView.NATIVE_MENU;
    }
}
