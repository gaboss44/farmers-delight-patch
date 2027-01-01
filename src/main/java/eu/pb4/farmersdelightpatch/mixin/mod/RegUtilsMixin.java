package eu.pb4.farmersdelightpatch.mixin.mod;

import eu.pb4.factorytools.api.block.FactoryBlock;
import eu.pb4.factorytools.api.block.model.SignModel;
import eu.pb4.factorytools.api.block.model.generic.BlockStateModelManager;
import eu.pb4.farmersdelightpatch.impl.block.*;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.farmersdelightpatch.impl.compat.VanillaSoundFallbacks;
import eu.pb4.farmersdelightpatch.impl.compat.VanillaProxyFallbacks;
import eu.pb4.farmersdelightpatch.impl.compat.ParticleProxyFallbacks;
import eu.pb4.farmersdelightpatch.impl.item.PolyBaseItem;
import eu.pb4.farmersdelightpatch.impl.item.PolySkilletItem;
import eu.pb4.farmersdelightpatch.impl.model.CuttingBoardModel;
import eu.pb4.farmersdelightpatch.impl.model.SkilletModel;
import eu.pb4.farmersdelightpatch.impl.model.StoveModel;
import eu.pb4.polymer.common.api.PolymerCommonUtils;
import eu.pb4.polymer.core.api.block.PolymerBlock;
import eu.pb4.polymer.core.api.block.PolymerBlockUtils;
import eu.pb4.polymer.core.api.entity.PolymerEntityUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.core.HolderLookup;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import eu.pb4.polymer.core.api.item.PolymerItemUtils;
import eu.pb4.polymer.core.api.entity.PolymerEntity;
import eu.pb4.polymer.core.api.item.PolymerItem;
import eu.pb4.polymer.core.api.item.PolymerCreativeModeTabUtils;
import eu.pb4.polymer.core.api.other.PolymerComponent;
import eu.pb4.polymer.core.api.other.PolymerConsumeEffect;
import eu.pb4.polymer.core.api.other.PolymerParticleType;
import eu.pb4.polymer.core.api.utils.PolymerSyncedObject;
import eu.pb4.polymer.virtualentity.api.BlockWithElementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.consume_effects.ConsumeEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vectorwing.farmersdelight.FarmersDelight;
import vectorwing.farmersdelight.common.block.*;
import vectorwing.farmersdelight.common.entity.RottenTomatoEntity;
import vectorwing.farmersdelight.common.block.state.CanvasSign;
import vectorwing.farmersdelight.refabricated.RegUtils;

import java.util.function.Consumer;
import java.util.function.Supplier;

import static eu.pb4.farmersdelightpatch.impl.FarmersDelightPolymerPatch.id;

@Mixin(RegUtils.class)
public class RegUtilsMixin {
    @Inject(method = "regItem", at = @At("RETURN"))
    private static void onItemRegistered(ResourceKey<Block> key, Supplier<Item> supplier, CallbackInfoReturnable<Supplier<Item>> cir) {
        var name = key.identifier().getPath();

        PolymerItem polymerItem;
        if (name.equals("skillet")) {
            polymerItem = new PolySkilletItem();
        } else {
            polymerItem = new PolyBaseItem(cir.getReturnValue().get());
        }

        PolymerItem.registerOverlay(cir.getReturnValue().get(), polymerItem);
    }

    @Inject(method = "regBlock", at = @At("RETURN"))
    private static void onBlockRegistered(ResourceKey<Block> key, Supplier<Block> supplier, CallbackInfoReturnable<Supplier<Block>> cir) {
        var block = cir.getReturnValue().get();
        FactoryBlock polymerBlock;

        var name = key.identifier().getPath();

        if (block instanceof FeastBlock || block instanceof PieBlock) {
            // All feasts and all pies (including apple/pumpkin pie variants) use
            // the vanilla cake carrier with synchronized bites/servings.
            polymerBlock = CakeFoodFactoryBlock.create(block, key.identifier());
        } else if (name.equals("straw_bed")) {
            polymerBlock = StrawBedFactoryBlock.INSTANCE;
        } else if (name.equals("cooking_pot")) {
            polymerBlock = CookingPotFactoryBlock.INSTANCE;
        } else if (name.equals("canvas_rug")) {
            polymerBlock = BaseFactoryBlock.BOTTOM_TRAPDOOR;
        } else if (name.equals("wild_tomatoes")) {
            polymerBlock = BaseFactoryBlock.SAPLING.withVanillaState(Blocks.AZURE_BLUET.defaultBlockState());
        } else if (block instanceof CuttingBoardBlock) {
            polymerBlock = BaseFactoryBlock.BOTTOM_TRAPDOOR.withModel(CuttingBoardModel::new);
        } else if (block instanceof SkilletBlock) {
            polymerBlock = WaterloggableFactoryBlock.BOTTOM_TRAPDOOR.withModel(SkilletModel::new);
        } else if (block instanceof StoveBlock) {
            // AbstractStoveBlock is a full-cube BaseEntityBlock. A campfire proxy
            // has a shorter collision shape and causes client-side outline/movement
            // corrections. Keep a full-cube carrier for non-native viewers.
            polymerBlock = BaseFactoryBlock.BARRIER.withVanillaState(Blocks.STONE.defaultBlockState())
                    .withModel(StoveModel::new).withTick(true);
        } else if (block instanceof RopeBlock) {
            polymerBlock = BaseFactoryBlock.VINE;
        } else if (block instanceof FenceGateBlock) {
            polymerBlock = PolymerFenceGateBlock.INSTANCE;
        } else if (block instanceof CrossCollisionBlock) {
            polymerBlock = MapPolymerBlock.ofFenceLike(block);
        } else if (name.equals("half_tatami_mat") || name.equals("full_tatami_mat")) {
            polymerBlock = BaseFactoryBlock.BOTTOM_TRAPDOOR;
        } else if (block instanceof CanvasSign) {
            // Physical state is a matching vanilla spruce sign. The per-color
            // canvas surface is a pack-only display layer, not a PLANT carrier.
            if (name.endsWith("wall_hanging_canvas_sign")) {
                polymerBlock = CanvasSignFactoryBlock.HANGING_WALL_SIGN;
            } else if (name.endsWith("hanging_canvas_sign")) {
                polymerBlock = CanvasSignFactoryBlock.HANGING_SIGN;
            } else if (name.endsWith("canvas_wall_sign")) {
                polymerBlock = CanvasSignFactoryBlock.WALL_SIGN;
            } else if (name.endsWith("canvas_sign")) {
                polymerBlock = CanvasSignFactoryBlock.SIGN;
            } else {
                throw new IllegalStateException("Unclassified Farmer's Delight CanvasSign block " + key.identifier());
            }
        } else if (block instanceof SafetyNetBlock) {
            polymerBlock = WaterloggableFactoryBlock.TOP_TRAPDOOR;
        } else if (block instanceof WildRiceBlock) {
            polymerBlock = WaterloggableFactoryBlock.PLANT;
        } else if (block instanceof RiceBlock) {
            polymerBlock = BaseFactoryBlock.KELP;
        } else if (block.defaultBlockState().getCollisionShape(PolymerCommonUtils.getFakeWorld(), BlockPos.ZERO).isEmpty()) {
            polymerBlock = BaseFactoryBlock.SAPLING;
        } else {
            polymerBlock = block instanceof SimpleWaterloggedBlock ? WaterloggableFactoryBlock.BARRIER : BaseFactoryBlock.BARRIER;
        }

        // The vanilla fallback and the item analogue share one fixed mapping.
        // Choose a real vanilla block with compatible interaction/shape semantics
        // where possible (barrels, trapdoors, gates, signs, crops, cake, bed);
        // pack clients use the baked model carrier when that pool is safe.
        if (polymerBlock instanceof BaseFactoryBlock base) {
            polymerBlock = base.withVanillaState(VanillaProxyFallbacks.state(block.defaultBlockState()));
        } else if (polymerBlock instanceof WaterloggableFactoryBlock waterloggable) {
            BlockState fallback = VanillaProxyFallbacks.state(block.defaultBlockState());
            BlockState waterloggedFallback = fallback.hasProperty(BlockStateProperties.WATERLOGGED)
                    ? fallback.setValue(BlockStateProperties.WATERLOGGED, true)
                    : fallback;
            polymerBlock = waterloggable.withVanillaStates(fallback, waterloggedFallback);
        }

        PolymerBlock.registerOverlay(block, polymerBlock);
        BlockWithElementHolder.registerOverlay(block, polymerBlock);
        BlockStateModelManager.addBlock(FarmersDelight.id(name), block);
        // Every FD block model gets a reserved vanilla-state carrier. For
        // cake meals and Straw Bed these carriers are used only by the vanilla
        // destruction event; their world state remains cake/red bed so mining
        // prediction, outline and collision stay vanilla-native.
        ClientBlockModelCarrierRegistry.register(block, key.identifier(), polymerBlock);
    }

    @Inject(method = "regEntity", at = @At("RETURN"))
    private static void onEntityTypeRegistered(ResourceKey<EntityType<?>> key, Supplier<?> supplier, CallbackInfoReturnable<Supplier<EntityType<?>>> cir) {
        EntityType<?> entityType = cir.getReturnValue().get();
        Identifier resourceId = BuiltInRegistries.ENTITY_TYPE.getKey(entityType);
        @SuppressWarnings("unchecked")
        EntityType<RottenTomatoEntity> rottenTomatoType =
                (EntityType<RottenTomatoEntity>) (EntityType<?>) entityType;
        PolymerEntityUtils.registerOverlay(rottenTomatoType,
                (RottenTomatoEntity entity) -> new PolymerEntity() {
                    @Override
                    public EntityType<?> getPolymerEntityType(PacketContext context) {
                        return ClientVisualProfileProvider.hasNativeEntityCompatibility(context)
                                && ClientVisualProfileProvider.hasNativeItemCompatibility(context)
                                ? entity.getType()
                                : EntityTypes.SNOWBALL;
                    }

                    @Override
                    @SuppressWarnings({"rawtypes", "unchecked"})
                    public void modifyRawTrackedData(java.util.List<SynchedEntityData.DataValue<?>> data,
                                                     ServerPlayer player, boolean initial) {
                        if (ClientVisualProfileProvider.hasNativeEntityCompatibility(player)
                                && ClientVisualProfileProvider.hasNativeItemCompatibility(player)) {
                            return;
                        }

                        PacketContext context = player.connection.getPacketContext();
                        HolderLookup.Provider lookup = player.registryAccess();
                        for (int i = 0; i < data.size(); i++) {
                            SynchedEntityData.DataValue<?> value = data.get(i);
                            if (value.value() instanceof ItemStack stack && !stack.isEmpty()) {
                                ItemStack clientStack = PolymerItemUtils.getPolymerItemStack(stack, context, lookup);
                                data.set(i, new SynchedEntityData.DataValue(
                                        value.id(), value.serializer(), clientStack));
                            }
                        }
                    }
                });
    }

    @Inject(method = "regEffect", at = @At("RETURN"))
    private static void onStatusEffectRegistered(String name, Supplier<MobEffect> supplier, CallbackInfoReturnable<Supplier<MobEffect>> cir) {
        PolymerSyncedObject.setSyncedObject(BuiltInRegistries.MOB_EFFECT, cir.getReturnValue().get(), (s, c) -> null);
    }

    @Inject(method = "regBlockEntity", at = @At("RETURN"))
    private static void onBlockEntityTypeRegistered(String name, Supplier<BlockEntityType<?>> supplier, CallbackInfoReturnable<Supplier<BlockEntityType<?>>> cir) {
        PolymerBlockUtils.registerBlockEntity(cir.getReturnValue().get(), (original, context) -> {
            if (ClientVisualProfileProvider.hasNativeBlockEntityCompatibility(context)) {
                return original;
            }

            // CanvasSign subclasses the vanilla sign BEs and serializes the same
            // front/back SignText payload. Send the vanilla type after mapping
            // the physical block state to a spruce sign, so unmodded clients can
            // use native sign rendering/editing rather than an unknown modded BE.
            if (name.equals("canvas_sign")) {
                return BuiltInRegistries.BLOCK_ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("minecraft", "sign"));
            }
            if (name.equals("hanging_canvas_sign")) {
                return BuiltInRegistries.BLOCK_ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("minecraft", "hanging_sign"));
            }
            return null;
        });
    }

    @Inject(method = "regSound", at = @At("RETURN"))
    private static void onSoundEventRegistered(String name, Supplier<SoundEvent> supplier, CallbackInfoReturnable<Supplier<SoundEvent>> cir) {
        var sound = cir.getReturnValue().get();
        PolymerSyncedObject.setSyncedObject(BuiltInRegistries.SOUND_EVENT, sound,
                (original, context) -> {
                    var player = PolymerCommonUtils.getPlayer(context);
                    boolean nativeAssets = player != null
                            && ClientVisualProfileProvider.hasMatchingLocalAssetsClientCandidate(player);
                    return nativeAssets || ClientVisualProfileProvider.usesPolymerPack(context)
                            ? original
                            : VanillaSoundFallbacks.get(name);
                });
    }

    @Inject(method = "regComponent(Ljava/lang/String;Ljava/util/function/Supplier;)Ljava/util/function/Supplier;", at = @At("RETURN"))
    private static void onComponentRegistered(String name, Supplier<DataComponentType<?>> supplier, CallbackInfoReturnable<Supplier<DataComponentType<?>>> cir) {
        PolymerComponent.registerDataComponent(cir.getReturnValue().get());
    }

    @Inject(method = "regComponent(Ljava/lang/String;Ljava/util/function/Consumer;)Ljava/util/function/Supplier;", at = @At("RETURN"))
    private static void onComponentRegistered2(String name, Consumer<DataComponentType.Builder<?>> stuff, CallbackInfoReturnable<Supplier<DataComponentType<?>>> cir) {
        PolymerComponent.registerDataComponent(cir.getReturnValue().get());
    }

    @Inject(method = "regEnchComponent", at = @At("RETURN"))
    private static void onEnchComponentRegistered(String name, Consumer<DataComponentType.Builder<?>> stuff, CallbackInfoReturnable<Supplier<DataComponentType<?>>> cir) {
        PolymerComponent.registerEnchantmentEffectComponent(cir.getReturnValue().get());
    }

    @Inject(method = "regConsumeEffectType", at = @At("RETURN"))
    private static void onConsumeEffectTypeRegistered(String name, Supplier<ConsumeEffect.Type<?>> supplier, CallbackInfoReturnable<Supplier<ConsumeEffect.Type<?>>> cir) {
        PolymerConsumeEffect.registerConsumeEffect(cir.getReturnValue().get());
    }

    @Inject(method = "regParticle", at = @At("RETURN"))
    private static void onParticleRegistered(String name, Supplier<ParticleType<?>> supplier, CallbackInfoReturnable<Supplier<ParticleType<?>>> cir) {
        ParticleType<?> particleType = cir.getReturnValue().get();
        PolymerParticleType.setOverlay(particleType, (options, context) ->
                ClientVisualProfileProvider.hasNativeParticleCompatibility(context)
                        ? options
                        : ParticleProxyFallbacks.get(name, context));
    }

    @Inject(method = "regTab", at = @At("HEAD"), cancellable = true)
    private static void onItemGroupRegistered(String name, Supplier<CreativeModeTab> supplier, CallbackInfoReturnable<Supplier<CreativeModeTab>> cir) {
        var group = supplier.get();
        PolymerCreativeModeTabUtils.registerPolymerCreativeModeTab(FarmersDelight.id(name), group);
        cir.setReturnValue(() -> group);
    }

    @Inject(method = "regRecipeBookCategory", at = @At("HEAD"), cancellable = true)
    private static void onRecipeBookCategoryRegistered(String name, Supplier<RecipeBookCategory> supplier, CallbackInfoReturnable<Supplier<RecipeBookCategory>> cir) {
        cir.setReturnValue(() -> RecipeBookCategories.CAMPFIRE);
    }

    @Inject(method = "regRecipeDisplay", at = @At("HEAD"), cancellable = true)
    private static void onRecipeDisplayRegistered(String name, Supplier<RecipeDisplay.Type<?>> supplier, CallbackInfoReturnable<Supplier<RecipeDisplay.Type<?>>> cir) {
        cir.setReturnValue(() -> null);
    }

}
