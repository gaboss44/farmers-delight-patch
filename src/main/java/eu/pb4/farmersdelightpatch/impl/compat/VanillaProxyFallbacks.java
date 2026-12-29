package eu.pb4.farmersdelightpatch.impl.compat;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import vectorwing.farmersdelight.common.item.RottenTomatoItem;

import java.util.List;

/**
 * Fixed vanilla analogues for clients which do not have a registry-compatible
 * Farmer's Delight installation. These mappings are code policy, not config.
 */
public final class VanillaProxyFallbacks {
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

    public static Item item(ItemStack sourceStack, Item sourceItem) {
        String path = BuiltInRegistries.ITEM.getKey(sourceItem).getPath();

        if (sourceItem instanceof RottenTomatoItem) {
            return Items.SNOWBALL;
        }
        // Consumables keep the source stack's FoodProperties on the carrier,
        // so choose a vanilla food carrier before considering block placement.
        if (sourceStack.has(DataComponents.FOOD)) {
            return nearestFood(sourceStack.get(DataComponents.FOOD));
        }
        if (sourceItem instanceof BlockItem blockItem) {
            Item analog = block(blockItem.getBlock()).asItem();
            if (analog != Items.AIR) {
                return analog;
            }
        }

        if (path.equals("skillet") || path.endsWith("_knife") || path.equals("barbecue_stick")) {
            return Items.IRON_SWORD;
        }
        if (path.equals("milk_bottle")) {
            return Items.MILK_BUCKET;
        }
        if (path.equals("hot_cocoa") || path.equals("apple_cider") || path.equals("melon_juice")) {
            return Items.HONEY_BOTTLE;
        }
        if (path.equals("rope")) {
            return Blocks.VINE.asItem();
        }
        if (path.endsWith("_seeds")) {
            return Items.WHEAT_SEEDS;
        }
        if (path.equals("straw") || path.equals("rice_panicle")) {
            return Items.WHEAT;
        }
        if (path.equals("canvas") || path.equals("tree_bark")) {
            return Items.PAPER;
        }
        if (path.equals("earthworm")) {
            return Items.WHEAT_SEEDS;
        }
        if (path.equals("rotten_tomato")) {
            return Items.SNOWBALL;
        }
        if (path.equals("flint_knife") || path.equals("copper_knife")) {
            return Items.IRON_SWORD;
        }
        return Items.PAPER;
    }

    private static Item nearestFood(FoodProperties target) {
        Item best = Items.BREAD;
        double bestScore = Double.MAX_VALUE;

        for (Item candidate : FOOD_CANDIDATES) {
            FoodProperties food = candidate.getDefaultInstance().get(DataComponents.FOOD);
            if (food == null) {
                continue;
            }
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
        String path = BuiltInRegistries.BLOCK.getKey(source).getPath();

        if (path.equals("stove") || path.equals("cooking_pot")) {
            return Blocks.SMOKER;
        }
        if (path.equals("wooden_basket") || path.equals("bamboo_basket")
                || path.endsWith("_cabinet")) {
            return Blocks.BARREL;
        }
        if (path.equals("rope_fence_gate")) {
            return Blocks.OAK_FENCE_GATE;
        }
        if (path.equals("rope_fence")) {
            return Blocks.OAK_FENCE;
        }
        if (path.equals("rope")) {
            return Blocks.VINE;
        }
        if (path.equals("canvas_rug") || path.equals("full_tatami_mat")
                || path.equals("half_tatami_mat")) {
            return Blocks.CARPET.white();
        }
        if (path.equals("tatami")) {
            return Blocks.WOOL.white();
        }
        if (path.equals("organic_compost")) {
            return Blocks.COMPOSTER;
        }
        if (path.equals("rich_soil_farmland")) {
            return Blocks.FARMLAND;
        }
        if (path.equals("rich_soil")) {
            return Blocks.DIRT;
        }
        if (path.equals("safety_net")) {
            // A thin carpet-like carrier best matches the two-pixel horizontal
            // collision plane; the server still applies the actual bounce.
            return Blocks.WHITE_CARPET;
        }
        if (path.equals("rice_bale") || path.equals("straw_bale")) {
            return Blocks.HAY_BLOCK;
        }
        if (path.endsWith("_crate") || path.equals("rice_bag")) {
            return Blocks.BARREL;
        }
        if (path.equals("rice")) {
            return Blocks.KELP;
        }
        if (path.equals("rice_panicles")) {
            return Blocks.WHEAT;
        }
        if (path.equals("wild_tomatoes")) {
            return Blocks.SWEET_BERRY_BUSH;
        }
        if (path.equals("sandy_shrub")) {
            return Blocks.DEAD_BUSH;
        }
        if (path.equals("brown_mushroom_colony")) {
            return Blocks.BROWN_MUSHROOM;
        }
        if (path.equals("red_mushroom_colony")) {
            return Blocks.RED_MUSHROOM;
        }
        if (path.equals("wild_cabbages") || path.equals("wild_onions")) {
            return path.equals("wild_onions") ? Blocks.ALLIUM : Blocks.FERN;
        }
        if (path.equals("wild_carrots")) {
            return Blocks.CARROTS;
        }
        if (path.equals("wild_potatoes")) {
            return Blocks.POTATOES;
        }
        if (path.equals("wild_beetroots")) {
            return Blocks.BEETROOTS;
        }
        if (path.equals("wild_rice")) {
            return Blocks.SEAGRASS;
        }
        if (path.equals("tomatoes") || path.equals("budding_tomatoes")
                || path.equals("tomatoes_on_rope")) {
            return Blocks.WHEAT;
        }
        if (path.equals("cabbages")) {
            return Blocks.CARROTS;
        }
        if (path.equals("onions")) {
            return Blocks.POTATOES;
        }
        if (path.equals("straw_bed")) {
            return Blocks.BED.red();
        }
        if (path.equals("apple_pie") || path.equals("sweet_berry_cheesecake")
                || path.equals("chocolate_pie") || path.equals("pumpkin_pie")
                || path.endsWith("_pie_block") || path.endsWith("_feast")) {
            return Blocks.CAKE;
        }
        if (path.equals("cutting_board") || path.equals("skillet")) {
            return Blocks.OAK_TRAPDOOR;
        }
        if (path.endsWith("wall_hanging_canvas_sign")) {
            return Blocks.OAK_WALL_HANGING_SIGN;
        }
        if (path.endsWith("hanging_canvas_sign")) {
            return Blocks.OAK_HANGING_SIGN;
        }
        if (path.endsWith("canvas_wall_sign")) {
            return Blocks.OAK_WALL_SIGN;
        }
        if (path.endsWith("canvas_sign")) {
            return Blocks.OAK_SIGN;
        }
        if (path.equals("carrot_crate") || path.equals("potato_crate")
                || path.equals("beetroot_crate") || path.equals("cabbage_crate")
                || path.equals("tomato_crate") || path.equals("onion_crate")) {
            return Blocks.BARREL;
        }

        return Blocks.OAK_PLANKS;
    }

    public static BlockState state(BlockState sourceState) {
        Block analog = block(sourceState.getBlock());
        return analog.defaultBlockState().withPropertiesOf(sourceState);
    }
}
