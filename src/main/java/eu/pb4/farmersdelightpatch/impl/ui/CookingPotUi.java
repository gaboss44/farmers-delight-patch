package eu.pb4.farmersdelightpatch.impl.ui;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.polydex.PolydexCompat;
import eu.pb4.farmersdelightpatch.impl.res.GuiTextures;
import eu.pb4.sgui.api.elements.GuiElement;
import eu.pb4.sgui.api.elements.SimpleGuiElement;
import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.SimpleGui;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import vectorwing.farmersdelight.common.block.entity.container.CookingPotMealSlot;
import vectorwing.farmersdelight.common.block.entity.container.CookingPotMenu;
import vectorwing.farmersdelight.common.registry.ModRecipeTypes;
import vectorwing.farmersdelight.common.utility.TextUtils;

public class CookingPotUi extends SimpleGui {
    private final CookingPotMenu wrapped;
    private final boolean polymerPack;

    public CookingPotUi(ServerPlayer player, CookingPotMenu wrapped) {
        super(MenuType.GENERIC_9x3, player, false);
        this.wrapped = wrapped;
        this.polymerPack = ClientVisualProfileProvider.getVisualProfile(player)
                == ClientVisualProfileProvider.VisualProfile.POLYMER_PACK;

        this.setTitle(this.polymerPack
                ? GuiTextures.COOKING_POT.apply(this.wrapped.blockEntity.getDisplayName())
                : Component.literal("Cooking Pot"));

        int slot = 0;
        for (int row = 0; row < 2; ++row) {
            for (int column = 0; column < 3; ++column) {
                this.setSlot(column + row * 9 + 1, wrapped.slots.get(slot++));
            }
        }

        this.setSlot(6, new CookingPotMealDisplay(
                this.wrapped,
                (CookingPotMealSlot) wrapped.slots.get(slot++),
                this.polymerPack
        ));
        this.setSlot(5 + 9 * 2, wrapped.slots.get(slot++));
        this.setSlot(7 + 9 * 2, wrapped.slots.get(slot++));
        this.updateState();

        this.setSlot(2 * 9, this.polymerPack
                ? PolydexCompat.getButton(ModRecipeTypes.COOKING.get())
                : SimpleGuiElement.EMPTY);

        this.open();
    }

    @Override
    public void onTick() {
        super.onTick();
        this.updateState();
    }

    @Override
    public void onRemoved() {
        super.onRemoved();
        this.wrapped.removed(this.player);
    }

    private void updateState() {
        float progress = this.wrapped.getCookProgressionScaled() / 24f;
        if (this.polymerPack) {
            this.setSlot(4, GuiTextures.PROGRESS_COOKING_POT.getCeil(progress));
            this.setSlot(2 + 9 * 2, (this.wrapped.isHeated()
                    ? GuiTextures.HEATED.get()
                    : GuiTextures.EMPTY_BUILDER.get())
                    .setName(TextUtils.getTranslation("container.cooking_pot."
                            + (this.wrapped.isHeated() ? "heated" : "not_heated"))));
            return;
        }

        int percent = Math.max(0, Math.min(100, Math.round(progress * 100)));
        ItemStack progressStack = new ItemStack(Items.CLOCK);
        progressStack.set(DataComponents.ITEM_NAME,
                Component.literal("Cooking progress: " + percent + "%"));
        this.setSlot(4, GuiElementBuilder.from(progressStack).hideDefaultTooltip().build());

        ItemStack heatStack = new ItemStack(this.wrapped.isHeated() ? Items.CAMPFIRE : Items.FURNACE);
        heatStack.set(DataComponents.ITEM_NAME,
                Component.literal(this.wrapped.isHeated() ? "Heated" : "Not heated"));
        this.setSlot(2 + 9 * 2, GuiElementBuilder.from(heatStack).hideDefaultTooltip().build());
    }

    private static String getFallbackName(ItemStack stack) {
        if (stack.isEmpty()) {
            return "";
        }

        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        String[] words = path.replace('_', ' ').split(" ");
        StringBuilder name = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (!name.isEmpty()) {
                name.append(' ');
            }
            name.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) {
                name.append(word.substring(1));
            }
        }
        return name.toString();
    }

    private record CookingPotMealDisplay(CookingPotMenu wrapped, CookingPotMealSlot slot,
                                         boolean polymerPack) implements GuiElement {
        @Override
        public ItemStack getItemStack() {
            var mealStack = slot.getItem();
            var b = GuiElementBuilder.from(mealStack);

            if (this.polymerPack) {
                b.setName(Component.translatable(mealStack.getItem().getDescriptionId())
                        .withStyle(mealStack.getRarity().color()));
                ItemStack containerStack = this.wrapped.blockEntity.getContainer();
                String container = !containerStack.isEmpty()
                        ? Component.translatable(containerStack.getItem().getDescriptionId()).getString()
                        : "";
                b.addLoreLine(TextUtils.getTranslation("container.cooking_pot.served_on", container)
                        .withStyle(ChatFormatting.GRAY));
            } else {
                b.setName(Component.literal(getFallbackName(mealStack))
                        .withStyle(mealStack.getRarity().color()));
                ItemStack containerStack = this.wrapped.blockEntity.getContainer();
                String container = getFallbackName(containerStack);
                if (!container.isEmpty()) {
                    b.addLoreLine(Component.literal("Served on: " + container)
                            .withStyle(ChatFormatting.GRAY));
                }
            }

            b.hideDefaultTooltip();
            b.setMaxCount(99);
            return b.asStack();
        }

        @Override
        public ClickCallback getGuiCallback() {
            return GuiElement.EMPTY_CALLBACK;
        }
    }
}
