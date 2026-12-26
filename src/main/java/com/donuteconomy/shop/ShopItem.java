package com.donuteconomy.shop;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;

public final class ShopItem {

    private final String configKey;
    private final String displayName;
    private final ShopCategory category;
    private final int slot;
    private final Item item;
    private final int count;
    private final Holder<Potion> potion;
    private final long defaultPrice;
    private long price;

    public ShopItem(String configKey, String displayName, ShopCategory category, int slot,
                    Item item, int count, Holder<Potion> potion, long defaultPrice) {
        if (item == Items.MACE
                || item == Items.NETHERITE_HELMET
                || item == Items.NETHERITE_CHESTPLATE
                || item == Items.NETHERITE_LEGGINGS
                || item == Items.NETHERITE_BOOTS) {
            throw new IllegalArgumentException("Forbidden shop item: " + item);
        }
        this.configKey = configKey;
        this.displayName = displayName;
        this.category = category;
        this.slot = slot;
        this.item = item;
        this.count = count;
        this.potion = potion;
        this.defaultPrice = defaultPrice;
        this.price = defaultPrice;
    }

    public String getConfigKey() {
        return configKey;
    }

    public String getDisplayName() {
        return displayName;
    }

    public ShopCategory getCategory() {
        return category;
    }

    public int getSlot() {
        return slot;
    }

    public long getDefaultPrice() {
        return defaultPrice;
    }

    public long getPrice() {
        return price;
    }

    public void setPrice(long price) {
        this.price = price;
    }

    public ItemStack createPurchaseStack() {
        ItemStack stack = new ItemStack(item, count);
        if (potion != null) {
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(potion));
        }
        return stack;
    }

    public ItemStack createDisplayIcon(String formattedPrice) {
        ItemStack stack = createPurchaseStack();
        stack.set(DataComponents.CUSTOM_NAME,
                Component.literal(displayName)
                        .withStyle(style -> style.withColor(ChatFormatting.AQUA).withBold(true).withItalic(false)));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Price: ")
                        .withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false))
                        .append(Component.literal(formattedPrice)
                                .withStyle(style -> style.withColor(ChatFormatting.GREEN).withBold(true).withItalic(false))),
                Component.literal("Quantity: ")
                        .withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false))
                        .append(Component.literal(count + "x")
                                .withStyle(style -> style.withColor(ChatFormatting.YELLOW).withItalic(false))),
                Component.empty(),
                Component.literal("Click to purchase")
                        .withStyle(style -> style.withColor(ChatFormatting.GOLD).withItalic(false))
        )));
        return stack;
    }
}
