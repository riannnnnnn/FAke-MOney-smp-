package com.donuteconomy.shop;

public enum ShopCategory {
    WEAPONS("Spawn Shop - Weapons"),
    ARMOR("Spawn Shop - Armor (Diamond Max)"),
    CONSUMABLES("Spawn Shop - Consumables"),
    SUPPLIES("Spawn Shop - Combat Supplies");

    private final String title;

    ShopCategory(String title) {
        this.title = title;
    }

    public String getTitle() {
        return title;
    }
}
