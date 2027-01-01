package eu.pb4.farmersdelightpatch.impl.compat;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import vectorwing.farmersdelight.common.block.FeastBlock;
import vectorwing.farmersdelight.common.block.PieBlock;
import vectorwing.farmersdelight.common.block.state.CanvasSign;
import vectorwing.farmersdelight.common.item.RottenTomatoItem;

import java.util.List;

/**
 * Exact vanilla carriers for Farmer's Delight content.
 *
 * These mappings are intentionally exhaustive. A newly added FD registry entry
 * without a reviewed analogue fails during server startup instead of silently
 * becoming an unrelated item/block.
 */
public final class VanillaProxyFallbacks {
    private static final java.util.Set<String> PLATED_MEALS = java.util.Set.of(
            "roast_chicken", "stuffed_pumpkin", "honey_glazed_ham",
            "shepherds_pie", "gleaming_salad"
    );

    private static final List<Item> FOOD_CANDIDATES = List.of(
            Items.APPLE, Items.CARROT, Items.BAKED_POTATO, Items.BREAD, Items.COOKIE,
            Items.COOKED_CHICKEN, Items.COOKED_COD, Items.COOKED_MUTTON,
            Items.COOKED_PORKCHOP, Items.COOKED_BEEF, Items.COOKED_RABBIT,
            Items.COOKED_SALMON, Items.GOLDEN_CARROT, Items.PUMPKIN_PIE,
            Items.RABBIT_STEW, Items.MUSHROOM_STEW, Items.BEETROOT_SOUP,
            Items.SUSPICIOUS_STEW, Items.DRIED_KELP
    );

    private VanillaProxyFallbacks() {
    }

    public static boolean isPlatedMeal(String path) {
        return PLATED_MEALS.contains(path);
    }

    /**
     * The item carrier for a placeable FD item is always derived from the same
     * vanilla block carrier used for its placed block. Food components do not
     * override this rule: onion is still a crop BlockItem, not a food-shaped
     * standalone item.
     */
    public static Item item(ItemStack sourceStack, Item sourceItem) {
        Identifier sourceId = BuiltInRegistries.ITEM.getKey(sourceItem);
        String path = sourceId.getPath();

        if (sourceItem instanceof RottenTomatoItem || path.equals("rotten_tomato")) {
            return Items.SNOWBALL;
        }

        // Drink analogues must be selected before FOOD: apple cider also carries
        // nutrition, but should retain the bottle presentation.
        if (path.equals("milk_bottle")) {
            return Items.MILK_BUCKET;
        }
        if (path.equals("hot_cocoa") || path.equals("apple_cider") || path.equals("melon_juice")) {
            return Items.HONEY_BOTTLE;
        }

        if (path.equals("skillet")) {
            return Blocks.OAK_TRAPDOOR.asItem();
        }

        if (path.endsWith("wall_hanging_canvas_sign")) {
            return Blocks.SPRUCE_WALL_HANGING_SIGN.asItem();
        }
        if (path.endsWith("hanging_canvas_sign")) {
            return Blocks.SPRUCE_HANGING_SIGN.asItem();
        }
        if (path.endsWith("canvas_wall_sign")) {
            return Blocks.SPRUCE_WALL_SIGN.asItem();
        }
        if (path.endsWith("canvas_sign")) {
            return Blocks.SPRUCE_SIGN.asItem();
        }

        if (sourceItem instanceof BlockItem blockItem) {
            Block carrierBlock = block(blockItem.getBlock());
            Item carrierItem = carrierBlock.asItem();
            if (carrierItem == Items.AIR) {
                throw new IllegalStateException("Farmer's Delight block " +
                        BuiltInRegistries.BLOCK.getKey(blockItem.getBlock()) +
                        " has no placeable vanilla item carrier");
            }
            return carrierItem;
        }

        if (path.equals("flint_knife")) return Items.STONE_SWORD;
        if (path.equals("copper_knife")) return Items.COPPER_SWORD;
        if (path.equals("iron_knife")) return Items.IRON_SWORD;
        if (path.equals("diamond_knife")) return Items.DIAMOND_SWORD;
        if (path.equals("netherite_knife")) return Items.NETHERITE_SWORD;
        if (path.equals("golden_knife")) return Items.GOLDEN_SWORD;

        if (path.equals("straw") || path.equals("rice_panicle") || path.equals("horse_feed")) {
            return Items.WHEAT;
        }
        if (path.equals("canvas")) {
            return Items.PAPER;
        }
        if (path.equals("tree_bark")) {
            return Items.STICK;
        }

        // Polymer copies FOOD and CONSUMABLE from the authoritative source stack.
        // The vanilla client therefore obeys the same hunger gate, nutrition,
        // saturation and consume effects as the native FD item.
        FoodProperties food = sourceStack.get(DataComponents.FOOD);
        if (food != null) {
            if (PLATED_MEALS.contains(path)) {
                return Items.RABBIT_STEW;
            }
            return nearestFood(food);
        }

        throw new IllegalStateException("Missing vanilla item carrier for Farmer's Delight item " + sourceId);
    }

    private static Item nearestFood(FoodProperties target) {
        Item best = Items.BREAD;
        double bestScore = Double.MAX_VALUE;

        for (Item candidate : FOOD_CANDIDATES) {
            FoodProperties food = candidate.getDefaultInstance().get(DataComponents.FOOD);
            if (food == null) continue;

            double nutrition = Math.abs(food.nutrition() - target.nutrition());
            double saturation = Math.abs(food.saturation() - target.saturation());
            double score = nutrition * 2.0 + saturation;
            if (score < bestScore) {
                best = candidate;
                bestScore = score;
            }
        }
        return best;
    }

    public static Block block(Block source) {
        Identifier sourceId = BuiltInRegistries.BLOCK.getKey(source);
        String path = sourceId.getPath();

        // CanvasSign uses the vanilla spruce sign block-entity format. Retain
        // the correct sign family and orientation instead of using a plant proxy.
        if (source instanceof CanvasSign) {
            if (path.endsWith("wall_hanging_canvas_sign")) return Blocks.SPRUCE_WALL_HANGING_SIGN;
            if (path.endsWith("hanging_canvas_sign")) return Blocks.SPRUCE_HANGING_SIGN;
            if (path.endsWith("canvas_wall_sign")) return Blocks.SPRUCE_WALL_SIGN;
            if (path.endsWith("canvas_sign")) return Blocks.SPRUCE_SIGN;
            throw new IllegalStateException("Unclassified CanvasSign block " + sourceId);
        }

        // Placeable meals are represented by the actual vanilla cake block.
        if (source instanceof FeastBlock || source instanceof PieBlock) {
            return Blocks.CAKE;
        }

        if (path.equals("stove")) return Blocks.BRICKS;
        if (path.equals("cooking_pot")) return Blocks.PLAYER_HEAD;
        if (path.equals("skillet") || path.equals("cutting_board")) return Blocks.OAK_TRAPDOOR;

        if (path.equals("wooden_basket") || path.equals("bamboo_basket") || path.endsWith("_cabinet")) {
            return Blocks.BARREL;
        }
        if (path.equals("rope_fence_gate")) return Blocks.OAK_FENCE_GATE;
        if (path.equals("rope_fence")) return Blocks.OAK_FENCE;
        if (path.equals("rope")) return Blocks.VINE;

        if (path.equals("safety_net")) return Blocks.CARPET.brown();
        if (path.equals("canvas_rug") || path.equals("full_tatami_mat") || path.equals("half_tatami_mat")) {
            return Blocks.CARPET.white();
        }
        if (path.equals("tatami")) return Blocks.WOOL.white();

        if (path.equals("organic_compost")) return Blocks.COMPOSTER;
        // Vanilla farmland has no BlockItem. Use dirt for both the placed
        // carrier and inventory representation so the item/block identity rule
        // remains valid; the server still owns the real FD farmland state.
        if (path.equals("rich_soil_farmland") || path.equals("rich_soil")) return Blocks.DIRT;

        if (path.equals("rice_bale") || path.equals("straw_bale")) return Blocks.HAY_BLOCK;
        if (path.equals("rice_bag")) return Blocks.WOOL.white();
        if (path.endsWith("_crate")) return Blocks.OAK_PLANKS;

        if (path.equals("sandy_shrub")) return Blocks.DEAD_BUSH;
        if (path.equals("brown_mushroom_colony")) return Blocks.BROWN_MUSHROOM;
        if (path.equals("red_mushroom_colony")) return Blocks.RED_MUSHROOM;

        if (path.equals("wild_rice")) return Blocks.SEAGRASS;
        if (path.equals("wild_tomatoes")) return Blocks.AZURE_BLUET;
        if (path.equals("wild_cabbages") || path.equals("wild_onions")
                || path.equals("wild_carrots") || path.equals("wild_potatoes") || path.equals("wild_beetroots")) {
            return Blocks.TALL_GRASS;
        }

        // Crops and their growable/trellised forms. These match the BlockItem
        // carriers used by cabbage seeds, onion and tomato seeds.
        // These three FD crops are BlockItems. Vanilla wheat is a crop
        // block whose harvest item is wheat/seeds, not a placeable wheat-crop
        // BlockItem, so using Blocks.WHEAT would violate item/block parity.
        if (path.equals("cabbages")) return Blocks.POPPY;
        if (path.equals("onions")) return Blocks.DANDELION;
        if (path.equals("rice_panicles")) return Blocks.BLUE_ORCHID;
        if (path.equals("budding_tomatoes") || path.equals("tomatoes")) return Blocks.POPPY;
        if (path.equals("tomatoes_on_rope")) return Blocks.VINE;
        if (path.equals("rice")) return Blocks.KELP;

        if (path.equals("straw_bed")) return Blocks.BED.red();

        throw new IllegalStateException("Missing vanilla block carrier for Farmer's Delight block " + sourceId);
    }

    public static BlockState state(BlockState sourceState) {
        return copyCompatibleProperties(sourceState, block(sourceState.getBlock()).defaultBlockState());
    }

    /**
     * Copies only same-named properties with values accepted by the target
     * property domain. The target's intentional defaults (such as waterlogged
     * fallback state) remain intact for every property that cannot be copied.
     */
    public static BlockState copyCompatibleProperties(BlockState sourceState, BlockState targetState) {
        BlockState target = targetState;
        for (var sourceProperty : sourceState.getProperties()) {
            var targetProperty = target.getProperties().stream()
                    .filter(property -> property.getName().equals(sourceProperty.getName()))
                    .findFirst()
                    .orElse(null);
            if (targetProperty == null) {
                continue;
            }
            target = copyCompatibleProperty(sourceState, target, sourceProperty, targetProperty);
        }
        return target;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static BlockState copyCompatibleProperty(BlockState source, BlockState target,
                                                     net.minecraft.world.level.block.state.properties.Property sourceProperty,
                                                     net.minecraft.world.level.block.state.properties.Property targetProperty) {
        Comparable value = (Comparable) source.getValue(sourceProperty);
        if (targetProperty.getPossibleValues().contains(value)) {
            return target.setValue(targetProperty, value);
        }
        return target;
    }

    /**
     * Validate every FD block/item and its auxiliary particle/sound mappings
     * before players can join. This deliberately makes registry additions
     * visible as startup failures until an analogue has been reviewed.
     */
    public static void validateRegisteredContent() {
        int blockCount = 0;
        for (Block entry : BuiltInRegistries.BLOCK) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(entry);
            if (id != null && id.getNamespace().equals("farmersdelight")) {
                Block carrier = block(entry);
                requireMinecraftCarrier(id, BuiltInRegistries.BLOCK.getKey(carrier));
                blockCount++;
            }
        }

        int itemCount = 0;
        for (Item entry : BuiltInRegistries.ITEM) {
            Identifier id = BuiltInRegistries.ITEM.getKey(entry);
            if (id != null && id.getNamespace().equals("farmersdelight")) {
                Item carrier = item(entry.getDefaultInstance(), entry);
                requireMinecraftCarrier(id, BuiltInRegistries.ITEM.getKey(carrier));

                // Every placeable Farmer's Delight item must be the item form
                // of the exact vanilla block sent when that item is placed.
                if (entry instanceof BlockItem blockItem) {
                    Item placedBlockCarrier = block(blockItem.getBlock()).asItem();
                    if (placedBlockCarrier != carrier) {
                        throw new IllegalStateException("Farmer's Delight BlockItem " + id
                                + " maps to " + BuiltInRegistries.ITEM.getKey(carrier)
                                + " but its placed block maps to "
                                + BuiltInRegistries.ITEM.getKey(placedBlockCarrier));
                    }
                }
                itemCount++;
            }
        }

        int particleCount = 0;
        for (var entry : BuiltInRegistries.PARTICLE_TYPE) {
            Identifier id = BuiltInRegistries.PARTICLE_TYPE.getKey(entry);
            if (id != null && id.getNamespace().equals("farmersdelight")) {
                ParticleProxyFallbacks.vanillaFallback(id.getPath());
                particleCount++;
            }
        }

        int soundCount = 0;
        for (var entry : BuiltInRegistries.SOUND_EVENT) {
            Identifier id = BuiltInRegistries.SOUND_EVENT.getKey(entry);
            if (id != null && id.getNamespace().equals("farmersdelight")) {
                VanillaSoundFallbacks.get(id.getPath());
                soundCount++;
            }
        }

        var rottenTomato = vectorwing.farmersdelight.common.registry.ModEntityTypes.ROTTEN_TOMATO.get();
        Identifier entityId = BuiltInRegistries.ENTITY_TYPE.getKey(rottenTomato);
        if (!Identifier.fromNamespaceAndPath("farmersdelight", "rotten_tomato").equals(entityId)) {
            throw new IllegalStateException("Unexpected Farmer's Delight rotten tomato entity id: " + entityId);
        }
        for (var entry : BuiltInRegistries.ENTITY_TYPE) {
            Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(entry);
            if (id != null && id.getNamespace().equals("farmersdelight") && !id.equals(entityId)) {
                throw new IllegalStateException("Missing vanilla entity carrier for Farmer's Delight entity " + id);
            }
        }

        eu.pb4.farmersdelightpatch.impl.FarmersDelightPolymerPatch.LOGGER.info(
                "Validated Farmer's Delight vanilla carriers: {} blocks, {} items, {} particles, {} sounds, 1 entity",
                blockCount, itemCount, particleCount, soundCount
        );
    }

    private static void requireMinecraftCarrier(Identifier source, Identifier carrier) {
        if (carrier == null || !carrier.getNamespace().equals("minecraft")) {
            throw new IllegalStateException("Invalid vanilla carrier for Farmer's Delight entry " +
                    source + ": " + carrier);
        }
    }
}
