package eu.pb4.farmersdelightpatch.impl;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.config.VisualConfigCommand;
import eu.pb4.farmersdelightpatch.impl.config.VisualResourceConfig;
import eu.pb4.farmersdelightpatch.impl.config.TranslationConfig;
import eu.pb4.farmersdelightpatch.impl.polydex.PolydexCompat;
import eu.pb4.farmersdelightpatch.impl.res.*;
import eu.pb4.polymer.core.api.utils.PolymerSyncedObject;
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
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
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
        VisualResourceConfig.initialize();
        TranslationConfig.initialize();
        VisualConfigCommand.register();
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
            if (success && !VisualConfigCommand.reloadAndRefresh(server)) {
                LOGGER.warn("The data pack reload succeeded, but the visual config was invalid; previous visual rules remain active.");
            }
        });

        ClientVisualProfileProvider.register();

        PayloadTypeRegistry.serverboundPlay().register(
                eu.pb4.farmersdelightpatch.impl.compat.ClientCapabilitiesPayload.TYPE,
                eu.pb4.farmersdelightpatch.impl.compat.ClientCapabilitiesPayload.CODEC
        );
        PayloadTypeRegistry.clientboundPlay().register(
                eu.pb4.farmersdelightpatch.impl.compat.ClientTranslationsPayload.TYPE,
                eu.pb4.farmersdelightpatch.impl.compat.ClientTranslationsPayload.CODEC
        );
        ServerPlayNetworking.registerGlobalReceiver(
                eu.pb4.farmersdelightpatch.impl.compat.ClientCapabilitiesPayload.TYPE,
                (payload, context) -> {
                    ClientVisualProfileProvider.onClientCapabilities(context.player(), payload);
                    TranslationConfig.sendClientOverrides(context.player());
                }
        );

        PolymerResourcePackUtils.addModAssets("farmersdelight");
        PolymerResourcePackUtils.addModAssets(MOD_ID);
        FactoryToolsMiningStageResourcePackCompat.register();
        ResourcePackExtras.forDefault().addBridgedModelsFolder(Identifier.fromNamespaceAndPath("farmersdelight", "block"));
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
