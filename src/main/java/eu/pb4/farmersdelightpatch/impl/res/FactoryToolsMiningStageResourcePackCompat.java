package eu.pb4.farmersdelightpatch.impl.res;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import eu.pb4.factorytools.api.util.VirtualDestroyStage;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import eu.pb4.polymer.resourcepack.api.ResourcePackBuilder;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;

/**
 * Keeps FactoryTools' virtual mining-stage overlays compatible with the
 * separate item and block texture atlases introduced by modern resource packs.
 *
 * <p>FactoryTools renders its crack stages as item displays, but its generated
 * item models reference the vanilla block-atlas crack sprites. Item models
 * must resolve all of their textures from one atlas. We therefore copy the
 * vanilla crack sprites into this mod's item texture folder, register those
 * sprites in the items atlas, and redirect the generated stage models to them.
 */
public final class FactoryToolsMiningStageResourcePackCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger("farmers-delight-polymer-patch");
    private static final String FACTORYTOOLS_MODEL_PREFIX =
            "assets/factorytools/models/block/special/destroy_stage_";
    private static final String VANILLA_TEXTURE_PREFIX =
            "assets/minecraft/textures/block/destroy_stage_";
    private static final String PATCH_TEXTURE_PREFIX =
            "assets/farmers-delight-polymer-patch/textures/item/destroy_stage_";
    private static final String ITEMS_ATLAS = "assets/minecraft/atlases/items.json";
    private static final int STAGE_COUNT = 10;

    private FactoryToolsMiningStageResourcePackCompat() {
    }

    public static void register() {
        // Force FactoryTools' static setup before the pack is built. This
        // registers its stage ItemStacks and the block-model-to-item bridge.
        VirtualDestroyStage.destroy(null);

        PolymerResourcePackUtils.RESOURCE_PACK_AFTER_INITIAL_CREATION_EVENT.register(
                FactoryToolsMiningStageResourcePackCompat::addPackAssets
        );
    }

    private static void addPackAssets(ResourcePackBuilder builder) {
        JsonArray atlasSources = new JsonArray();
        int added = 0;

        for (int stage = 0; stage < STAGE_COUNT; stage++) {
            String fileName = "destroy_stage_" + stage;
            String vanillaTexturePath = VANILLA_TEXTURE_PREFIX + stage + ".png";
            byte[] texture = builder.getDataOrSource(vanillaTexturePath);
            if (texture == null) {
                LOGGER.error("Cannot prepare FactoryTools mining overlay {}: vanilla texture {} was not found",
                        stage, vanillaTexturePath);
                continue;
            }

            String patchTexturePath = PATCH_TEXTURE_PREFIX + stage + ".png";
            if (!builder.addData(patchTexturePath, texture)) {
                LOGGER.error("Cannot add FactoryTools mining overlay texture {}", patchTexturePath);
                continue;
            }

            // Preserve texture metadata if a future vanilla version supplies it.
            byte[] textureMetadata = builder.getDataOrSource(vanillaTexturePath + ".mcmeta");
            if (textureMetadata != null) {
                builder.addData(patchTexturePath + ".mcmeta", textureMetadata);
            }

            Identifier textureId = Identifier.fromNamespaceAndPath(
                    "farmers-delight-polymer-patch", "item/" + fileName
            );

            JsonObject atlasSource = new JsonObject();
            atlasSource.addProperty("type", "minecraft:single");
            atlasSource.addProperty("resource", textureId.toString());
            atlasSources.add(atlasSource);

            String model = """
                    {
                      "parent": "minecraft:block/cube_all",
                      "textures": {
                        "all": "%s"
                      }
                    }
                    """.formatted(textureId);

            String modelPath = FACTORYTOOLS_MODEL_PREFIX + stage + ".json";
            if (!builder.addData(modelPath, model.getBytes(StandardCharsets.UTF_8))) {
                LOGGER.error("Cannot replace FactoryTools mining-stage model {}", modelPath);
                continue;
            }

            added++;
        }

        if (!atlasSources.isEmpty()) {
            JsonObject atlas = new JsonObject();
            atlas.add("sources", atlasSources);
            if (!builder.addData(ITEMS_ATLAS, atlas.toString().getBytes(StandardCharsets.UTF_8))) {
                LOGGER.error("Cannot register FactoryTools mining-stage sprites in the minecraft:items atlas");
            }
        }

        if (added == STAGE_COUNT) {
            LOGGER.info("Prepared all {} FactoryTools mining-stage overlays using the item atlas", added);
        } else {
            LOGGER.warn("Prepared {}/{} FactoryTools mining-stage overlays; missing textures may still appear for some stages",
                    added, STAGE_COUNT);
        }
    }
}
