package eu.pb4.farmersdelightpatch.impl.content;

import net.minecraft.sounds.SoundEvents;
import vectorwing.farmersdelight.common.registry.ModSounds;

/** Direct typed rules for Farmer's Delight sound events. */
public final class FarmersDelightSounds {
    private FarmersDelightSounds() {}

    public static final SoundRule BLOCK_STOVE_CRACKLE = SoundRule.register(ModSounds.BLOCK_STOVE_CRACKLE.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_COOKING_POT_BOIL = SoundRule.register(ModSounds.BLOCK_COOKING_POT_BOIL.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_COOKING_POT_BOIL_SOUP = SoundRule.register(ModSounds.BLOCK_COOKING_POT_BOIL_SOUP.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_CUTTING_BOARD_PLACE = SoundRule.register(ModSounds.BLOCK_CUTTING_BOARD_PLACE.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_CUTTING_BOARD_REMOVE = SoundRule.register(ModSounds.BLOCK_CUTTING_BOARD_REMOVE.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_CUTTING_BOARD_CARVE = SoundRule.register(ModSounds.BLOCK_CUTTING_BOARD_CARVE.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_CUTTING_BOARD_KNIFE = SoundRule.register(ModSounds.BLOCK_CUTTING_BOARD_KNIFE.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_ROPE_FENCE_GATE_OPEN = SoundRule.register(ModSounds.BLOCK_ROPE_FENCE_GATE_OPEN.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_ROPE_FENCE_GATE_CLOSE = SoundRule.register(ModSounds.BLOCK_ROPE_FENCE_GATE_CLOSE.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_CABINET_OPEN = SoundRule.register(ModSounds.BLOCK_CABINET_OPEN.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_CABINET_CLOSE = SoundRule.register(ModSounds.BLOCK_CABINET_CLOSE.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_SKILLET_SIZZLE = SoundRule.register(ModSounds.BLOCK_SKILLET_SIZZLE.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_SKILLET_ADD_FOOD = SoundRule.register(ModSounds.BLOCK_SKILLET_ADD_FOOD.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule ITEM_SKILLET_ATTACK_STRONG = SoundRule.register(ModSounds.ITEM_SKILLET_ATTACK_STRONG.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule ITEM_SKILLET_ATTACK_WEAK = SoundRule.register(ModSounds.ITEM_SKILLET_ATTACK_WEAK.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_TOMATOES_PICK_TOMATOES = SoundRule.register(ModSounds.BLOCK_TOMATOES_PICK_TOMATOES.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_FOOD_TAKE_PORTION = SoundRule.register(ModSounds.BLOCK_FOOD_TAKE_PORTION.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule BLOCK_FOOD_SLICE = SoundRule.register(ModSounds.BLOCK_FOOD_SLICE.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule ENTITY_ROTTEN_TOMATO_THROW = SoundRule.register(ModSounds.ENTITY_ROTTEN_TOMATO_THROW.get(), SoundEvents.UI_BUTTON_CLICK.value());
    public static final SoundRule ENTITY_ROTTEN_TOMATO_HIT = SoundRule.register(ModSounds.ENTITY_ROTTEN_TOMATO_HIT.get(), SoundEvents.UI_BUTTON_CLICK.value());

    public static void initialize() {}
}
