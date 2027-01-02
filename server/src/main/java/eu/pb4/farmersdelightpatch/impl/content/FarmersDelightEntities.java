package eu.pb4.farmersdelightpatch.impl.content;

import net.minecraft.world.entity.EntityTypes;
import vectorwing.farmersdelight.common.registry.ModEntityTypes;
import vectorwing.farmersdelight.common.entity.RottenTomatoEntity;

/** Direct typed rules for Farmer's Delight entity types. */
public final class FarmersDelightEntities {
    private FarmersDelightEntities() {}

    public static final EntityRule<RottenTomatoEntity> ROTTEN_TOMATO =
            EntityRule.register(ModEntityTypes.ROTTEN_TOMATO.get(), EntityTypes.SNOWBALL);

    public static void initialize() {}
}
