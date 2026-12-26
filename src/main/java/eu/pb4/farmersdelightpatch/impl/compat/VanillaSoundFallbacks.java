package eu.pb4.farmersdelightpatch.impl.compat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * Maps Farmer's Delight sound events to vanilla registry entries for clients
 * that do not have the matching resource pack.
 *
 * The server continues to play the original sound event. This mapping only
 * changes the sound identifier serialized for the receiving client.
 */
public final class VanillaSoundFallbacks {
    private static final String DEFAULT_SOUND = "block.note_block.hat";

    private VanillaSoundFallbacks() {
    }

    public static SoundEvent get(String farmersDelightSoundPath) {
        String vanillaPath = switch (farmersDelightSoundPath) {
            case "block.stove.crackle", "block.skillet.sizzle" ->
                    "block.campfire.crackle";
            case "block.cooking_pot.boil", "block.cooking_pot.boil_soup" ->
                    "block.brewing_stand.brew";
            case "block.cutting_board.place_item", "block.cutting_board.carve_tool" ->
                    "block.wood.place";
            case "block.cutting_board.remove_item" ->
                    "block.wood.hit";
            case "block.rope_fence_gate.open" ->
                    "block.wooden_door.open";
            case "block.rope_fence_gate.close" ->
                    "block.wooden_door.close";
            case "block.cabinet.open" ->
                    "block.barrel.open";
            case "block.cabinet.close" ->
                    "block.barrel.close";
            case "block.skillet.add_food" ->
                    "block.campfire.crackle";
            case "item.skillet.attack.strong" ->
                    "entity.player.attack.strong";
            case "item.skillet.attack.weak" ->
                    "entity.player.attack.weak";
            case "block.tomatoes.pick_tomatoes" ->
                    "block.sweet_berry_bush.pick_berries";
            case "block.food.take_portion" ->
                    "item.armor.equip_generic";
            case "block.food.slice" ->
                    "block.wool.break";
            case "entity.rotten_tomato.throw" ->
                    "entity.snowball.throw";
            case "entity.rotten_tomato.hit" ->
                    "entity.slime.attack";
            default -> DEFAULT_SOUND;
        };

        SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getValue(
                Identifier.fromNamespaceAndPath("minecraft", vanillaPath)
        );
        if (sound != null) {
            return sound;
        }

        return BuiltInRegistries.SOUND_EVENT.getValue(
                Identifier.fromNamespaceAndPath("minecraft", DEFAULT_SOUND)
        );
    }
}
