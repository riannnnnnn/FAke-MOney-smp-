package com.donuteconomy.shop;

import com.donuteconomy.config.ModConfig;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ShopManager {

    private final ModConfig config;
    private final Map<String, ShopItem> itemsByKey = new LinkedHashMap<>();
    private final Map<ShopCategory, List<ShopItem>> itemsByCategory = new EnumMap<>(ShopCategory.class);

    public ShopManager(ModConfig config) {
        this.config = config;
        registerCatalog();
        applyConfigPrices();
    }

    private void registerCatalog() {
        for (ShopCategory cat : ShopCategory.values()) {
            itemsByCategory.put(cat, new ArrayList<>());
        }

        // WEAPONS (Diamond & Netherite Swords/Axes, Bow, Crossbow — NO Maces)
        register(new ShopItem("diamond_sword", "Diamond Sword", ShopCategory.WEAPONS, 10, Items.DIAMOND_SWORD, 1, null, 2000L));
        register(new ShopItem("netherite_sword", "Netherite Sword", ShopCategory.WEAPONS, 11, Items.NETHERITE_SWORD, 1, null, 10000L));
        register(new ShopItem("diamond_axe", "Diamond Axe", ShopCategory.WEAPONS, 12, Items.DIAMOND_AXE, 1, null, 2000L));
        register(new ShopItem("netherite_axe", "Netherite Axe", ShopCategory.WEAPONS, 14, Items.NETHERITE_AXE, 1, null, 8000L));
        register(new ShopItem("bow", "Bow", ShopCategory.WEAPONS, 15, Items.BOW, 1, null, 1500L));
        register(new ShopItem("crossbow", "Crossbow", ShopCategory.WEAPONS, 16, Items.CROSSBOW, 1, null, 2000L));

        // ARMOR (Diamond ONLY — Maximum armor tier is DIAMOND)
        register(new ShopItem("diamond_helmet", "Diamond Helmet", ShopCategory.ARMOR, 10, Items.DIAMOND_HELMET, 1, null, 2000L));
        register(new ShopItem("diamond_chestplate", "Diamond Chestplate", ShopCategory.ARMOR, 12, Items.DIAMOND_CHESTPLATE, 1, null, 4000L));
        register(new ShopItem("diamond_leggings", "Diamond Leggings", ShopCategory.ARMOR, 14, Items.DIAMOND_LEGGINGS, 1, null, 3500L));
        register(new ShopItem("diamond_boots", "Diamond Boots", ShopCategory.ARMOR, 16, Items.DIAMOND_BOOTS, 1, null, 2000L));

        // CONSUMABLES
        register(new ShopItem("golden_apple", "Golden Apple", ShopCategory.CONSUMABLES, 12, Items.GOLDEN_APPLE, 1, null, 250L));
        register(new ShopItem("enchanted_golden_apple", "Enchanted Golden Apple", ShopCategory.CONSUMABLES, 14, Items.ENCHANTED_GOLDEN_APPLE, 1, null, 5000L));

        // COMBAT SUPPLIES
        register(new ShopItem("arrows_16", "Arrows (16x)", ShopCategory.SUPPLIES, 10, Items.ARROW, 16, null, 200L));
        register(new ShopItem("ender_pearl", "Ender Pearl", ShopCategory.SUPPLIES, 11, Items.ENDER_PEARL, 1, null, 300L));
        register(new ShopItem("potion_strength_2", "Potion of Strength II", ShopCategory.SUPPLIES, 12, Items.POTION, 1, Potions.STRONG_STRENGTH, 500L));
        register(new ShopItem("potion_swiftness_2", "Potion of Swiftness II", ShopCategory.SUPPLIES, 13, Items.POTION, 1, Potions.STRONG_SWIFTNESS, 400L));
        register(new ShopItem("potion_healing_2", "Splash Instant Health II", ShopCategory.SUPPLIES, 14, Items.SPLASH_POTION, 1, Potions.STRONG_HEALING, 350L));
        register(new ShopItem("potion_fire_res", "Potion of Fire Resistance (8:00)", ShopCategory.SUPPLIES, 15, Items.POTION, 1, Potions.LONG_FIRE_RESISTANCE, 400L));
        register(new ShopItem("potion_turtle_master", "Splash Turtle Master", ShopCategory.SUPPLIES, 16, Items.SPLASH_POTION, 1, Potions.TURTLE_MASTER, 600L));
    }

    private void register(ShopItem item) {
        itemsByKey.put(item.getConfigKey(), item);
        itemsByCategory.get(item.getCategory()).add(item);
    }

    public void applyConfigPrices() {
        for (ShopItem item : itemsByKey.values()) {
            item.setPrice(config.getPrice(item.getConfigKey(), item.getDefaultPrice()));
        }
    }

    public boolean updatePrice(String key, long newPrice) {
        if (!config.setPrice(key, newPrice)) {
            return false;
        }
        ShopItem item = itemsByKey.get(key);
        if (item != null) {
            item.setPrice(newPrice);
        }
        return true;
    }

    public List<ShopItem> getItems(ShopCategory category) {
        return Collections.unmodifiableList(itemsByCategory.get(category));
    }

    public ShopItem getItemAtSlot(ShopCategory category, int slot) {
        for (ShopItem item : itemsByCategory.get(category)) {
            if (item.getSlot() == slot) {
                return item;
            }
        }
        return null;
    }

    public Set<String> getItemKeys() {
        return Collections.unmodifiableSet(itemsByKey.keySet());
    }

    public long getPurchaseCooldownMs() {
        return config.getPurchaseCooldownMs();
    }
}
