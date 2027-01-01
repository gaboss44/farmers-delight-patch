package eu.pb4.farmersdelightpatch.impl;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.VanillaProxyFallbacks;
import eu.pb4.farmersdelightpatch.impl.compat.ClientTranslationsPayload;
import eu.pb4.farmersdelightpatch.impl.config.TranslationConfig;
import eu.pb4.farmersdelightpatch.impl.config.TranslationConfigCommand;
import eu.pb4.farmersdelightpatch.impl.polydex.PolydexCompat;
import eu.pb4.farmersdelightpatch.impl.res.*;
import eu.pb4.polymer.core.api.utils.PolymerSyncedObject;
import eu.pb4.polymer.core.api.item.PolymerItemUtils;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import eu.pb4.polymer.resourcepack.extras.api.ResourcePackExtras;
import eu.pb4.polymer.resourcepack.extras.api.format.item.ItemAsset;
import eu.pb4.polymer.resourcepack.extras.api.format.item.model.BasicItemModel;
import eu.pb4.polymer.resourcepack.extras.api.format.item.model.ItemModel;
import eu.pb4.polymer.resourcepack.extras.api.format.item.property.bool.BooleanProperty;
import eu.pb4.polymer.resourcepack.extras.api.format.item.special.SpecialModel;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vectorwing.farmersdelight.FarmersDelight;
import vectorwing.farmersdelight.common.registry.ModEffects;

public class FarmersDelightPolymerPatch implements ModInitializer {
    public static final String MOD_ID = "farmers-delight-polymer-patch";
    public static final Logger LOGGER = LoggerFactory.getLogger("farmers-delight-polymer-patch");

    @Override
    public void onInitialize() {
        TranslationConfig.initialize();
        TranslationConfigCommand.register();
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
            if (success && !TranslationConfigCommand.reloadAndRefresh(server)) {
                LOGGER.warn("The data pack reload succeeded, but the translation config was invalid; previous translations remain active.");
            }
        });

        ClientVisualProfileProvider.register();

        // Polymer already copies FOOD and CONSUMABLE. Add the use-remainder
        // component as well so bowl/bottle containers survive vanilla proxying.
        PolymerItemUtils.addCopiedComponent(DataComponents.USE_REMAINDER);

        // Refuse to start with unreviewed, generic fallback mappings.
        ServerLifecycleEvents.SERVER_STARTED.register(server ->
                VanillaProxyFallbacks.validateRegisteredContent());

        // Translation overrides remain PLAY data, but capability discovery and
        // profile selection are completed before the connection enters PLAY.
        PayloadTypeRegistry.clientboundPlay().register(
                ClientTranslationsPayload.TYPE,
                ClientTranslationsPayload.CODEC
        );

        PolymerResourcePackUtils.addModAssets("farmersdelight");
        PolymerResourcePackUtils.addModAssets(MOD_ID);
        ResourcePackExtras.forDefault().addBridgedModelsFolder(Identifier.fromNamespaceAndPath("farmersdelight", "block"));
        ResourcePackExtras.forDefault().addBridgedModelsFolder(Identifier.fromNamespaceAndPath("farmersdelight", "item"));
        ResourcePackExtras.forDefault().addBridgedModelsFolder(Identifier.fromNamespaceAndPath("farmers-delight-patch", "sgui"), (id, b) -> {
            return new ItemAsset(new BasicItemModel(id), new ItemAsset.Properties(true, true));
        });
        //ResourcePackExtras.forDefault().addBridgedModelsFolder(Identifier.fromNamespaceAndPath("farmers-delight-patch", "block"));

        PolymerSyncedObject.setSyncedObject(BuiltInRegistries.MOB_EFFECT, ModEffects.COMFORT.value(), (s, c) -> null);
        PolymerSyncedObject.setSyncedObject(BuiltInRegistries.MOB_EFFECT, ModEffects.NOURISHMENT.value(), (s, c) -> null);

        BooleanProperty.TYPES.put(FarmersDelight.id("skillet/is_cooking"), SkilletCookingConditionalItemModelProperty.MAP_CODEC);
        SpecialModel.TYPES.put(FarmersDelight.id("skillet"), SkilletSpecialModel.CODEC);
        ItemModel.TYPES.put(FarmersDelight.id("skillet_flip"), SkilletFlipItemModel.CODEC);

        ResourcePackGenerator.setup();
        GuiTextures.register();
        PolydexCompat.register();
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("farmers-delight-patch", path);
    }
}
