package com.donuteconomy.shop;

import com.donuteconomy.economy.EconomyManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ShopMenu extends ChestMenu {

    private static final Map<UUID, Long> LAST_CLICK_MS = new HashMap<>();

    private final Entity shopEntity;
    private final ShopCategory category; // null = main menu
    private final EconomyManager economyManager;
    private final ShopManager shopManager;
    private final SimpleContainer shopContainer;

    private ShopMenu(int syncId, Inventory playerInventory, SimpleContainer shopContainer,
                     Entity shopEntity, ShopCategory category,
                     EconomyManager economyManager, ShopManager shopManager) {
        super(MenuType.GENERIC_9x3, syncId, playerInventory, shopContainer, 3);
        this.shopEntity = shopEntity;
        this.category = category;
        this.economyManager = economyManager;
        this.shopManager = shopManager;
        this.shopContainer = shopContainer;
    }

    public static void openMainMenu(ServerPlayer player, Entity shopEntity,
                                    EconomyManager economyManager, ShopManager shopManager) {
        SimpleContainer container = new SimpleContainer(27);
        fillBackground(container);

        container.setItem(10, createButton(Items.NETHERITE_SWORD, "Weapons", ChatFormatting.AQUA,
                List.of("Diamond & Netherite Swords/Axes", "Bow & Crossbow (No Maces)")));
        container.setItem(12, createButton(Items.DIAMOND_CHESTPLATE, "Armor (Diamond Max)", ChatFormatting.AQUA,
                List.of("Full Diamond Armor Set", "No Netherite Armor")));
        container.setItem(14, createButton(Items.ENCHANTED_GOLDEN_APPLE, "Consumables", ChatFormatting.GOLD,
                List.of("Golden Apples &", "Enchanted Golden Apples")));
        container.setItem(16, createButton(Items.ENDER_PEARL, "Combat Supplies", ChatFormatting.LIGHT_PURPLE,
                List.of("Arrows, Ender Pearls &", "PvP Potions")));
        container.setItem(22, createBalanceIcon(player, economyManager));

        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new ShopMenu(syncId, inv, container, shopEntity, null, economyManager, shopManager),
                Component.literal("Spawn Shop").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
        ));
    }

    public static void openCategoryMenu(ServerPlayer player, Entity shopEntity, ShopCategory category,
                                        EconomyManager economyManager, ShopManager shopManager) {
        SimpleContainer container = new SimpleContainer(27);
        fillBackground(container);

        for (ShopItem item : shopManager.getItems(category)) {
            container.setItem(item.getSlot(), item.createDisplayIcon(EconomyManager.formatDollars(item.getPrice())));
        }

        container.setItem(18, createButton(Items.ARROW, "Back to Categories", ChatFormatting.YELLOW,
                List.of("Return to Spawn Shop main menu")));
        container.setItem(22, createBalanceIcon(player, economyManager));

        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new ShopMenu(syncId, inv, container, shopEntity, category, economyManager, shopManager),
                Component.literal(category.getTitle()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
        ));
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        // Block ALL default container manipulation (prevents item theft, shift-click, hotbar swap, drag dupes)
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (slotId >= 0 && slotId < 27 && clickType == ClickType.PICKUP) {
            if (category == null) {
                handleMainMenuClick(serverPlayer, slotId);
            } else {
                handleCategoryClick(serverPlayer, slotId);
            }
        }
        this.sendAllDataToRemote();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return false;
    }

    @Override
    public boolean stillValid(Player player) {
        return shopEntity != null && !shopEntity.isRemoved() && player.distanceToSqr(shopEntity) <= 64.0;
    }

    private void handleMainMenuClick(ServerPlayer player, int slot) {
        switch (slot) {
            case 10 -> openCategoryMenu(player, shopEntity, ShopCategory.WEAPONS, economyManager, shopManager);
            case 12 -> openCategoryMenu(player, shopEntity, ShopCategory.ARMOR, economyManager, shopManager);
            case 14 -> openCategoryMenu(player, shopEntity, ShopCategory.CONSUMABLES, economyManager, shopManager);
            case 16 -> openCategoryMenu(player, shopEntity, ShopCategory.SUPPLIES, economyManager, shopManager);
            default -> {
            }
        }
    }

    private void handleCategoryClick(ServerPlayer player, int slot) {
        if (slot == 18) {
            openMainMenu(player, shopEntity, economyManager, shopManager);
            return;
        }

        ShopItem item = shopManager.getItemAtSlot(category, slot);
        if (item == null) {
            return;
        }

        // Anti-duplicate / spam click cooldown
        long now = System.currentTimeMillis();
        long prev = LAST_CLICK_MS.getOrDefault(player.getUUID(), 0L);
        if (now - prev < shopManager.getPurchaseCooldownMs()) {
            return;
        }
        LAST_CLICK_MS.put(player.getUUID(), now);

        long price = item.getPrice();
        if (price < 1L) {
            player.sendSystemMessage(Component.literal("[Shop] ")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                    .append(Component.literal("Invalid item price. Purchase blocked.").withStyle(ChatFormatting.GRAY)));
            return;
        }

        // 1. Check balance BEFORE purchase
        long balance = economyManager.getBalance(player.getUUID());
        if (balance < price) {
            playSound(player, SoundEvents.VILLAGER_NO, 0.8f, 1.0f);
            player.sendSystemMessage(Component.literal("[Shop] ")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                    .append(Component.literal("Insufficient funds! Need ").withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(EconomyManager.formatDollars(price)).withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
                    .append(Component.literal(", you have ").withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(EconomyManager.formatDollars(balance)).withStyle(ChatFormatting.GREEN)));
            return;
        }

        // 2. Check at least 1 free inventory slot BEFORE charging
        if (player.getInventory().getFreeSlot() == -1) {
            playSound(player, SoundEvents.VILLAGER_NO, 0.8f, 1.0f);
            player.sendSystemMessage(Component.literal("[Shop] ")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                    .append(Component.literal("Your inventory is full! Free a slot before buying.").withStyle(ChatFormatting.GRAY)));
            return;
        }

        // 3. Deliver item first and verify full delivery BEFORE deducting money
        ItemStack purchased = item.createPurchaseStack();
        boolean added = player.getInventory().add(purchased);
        if (!added || !purchased.isEmpty()) {
            playSound(player, SoundEvents.VILLAGER_NO, 0.8f, 1.0f);
            player.sendSystemMessage(Component.literal("[Shop] ")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                    .append(Component.literal("Could not deliver item. No money was deducted.").withStyle(ChatFormatting.GRAY)));
            return;
        }

        // 4. Deduct money ONLY after confirmed item delivery
        if (!economyManager.withdraw(player.getUUID(), price)) {
            player.sendSystemMessage(Component.literal("[Shop] ")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                    .append(Component.literal("Payment verification failed.").withStyle(ChatFormatting.GRAY)));
            return;
        }

        long newBal = economyManager.getBalance(player.getUUID());
        playSound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
        player.sendSystemMessage(Component.literal("[Shop] ")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal("Purchased ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(item.getDisplayName()).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
                .append(Component.literal(" for ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(EconomyManager.formatDollars(price)).withStyle(ChatFormatting.RED))
                .append(Component.literal(" | Balance: ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(EconomyManager.formatDollars(newBal)).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)));

        // Refresh balance emerald icon in open menu
        shopContainer.setItem(22, createBalanceIcon(player, economyManager));
        player.inventoryMenu.broadcastChanges();
    }

    private static void playSound(ServerPlayer player, net.minecraft.sounds.SoundEvent sound, float vol, float pitch) {
        if (player.level() instanceof ServerLevel serverLevel) {
            serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                    sound, SoundSource.PLAYERS, vol, pitch);
        }
    }

    private static void fillBackground(SimpleContainer container) {
        ItemStack glass = new ItemStack(Items.GRAY_STAINED_GLASS_PANE);
        glass.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
        for (int i = 0; i < container.getContainerSize(); i++) {
            container.setItem(i, glass.copy());
        }
    }

    private static ItemStack createButton(Item item, String name, ChatFormatting color, List<String> loreLines) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME,
                Component.literal(name).withStyle(style -> style.withColor(color).withBold(true).withItalic(false)));
        List<Component> lore = loreLines.stream()
                .map(line -> (Component) Component.literal(line)
                        .withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false)))
                .toList();
        stack.set(DataComponents.LORE, new ItemLore(lore));
        return stack;
    }

    private static ItemStack createBalanceIcon(ServerPlayer player, EconomyManager economyManager) {
        long bal = economyManager.getBalance(player.getUUID());
        ItemStack emerald = new ItemStack(Items.EMERALD);
        emerald.set(DataComponents.CUSTOM_NAME,
                Component.literal("Your Balance: ")
                        .withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false))
                        .append(Component.literal(EconomyManager.formatDollars(bal))
                                .withStyle(style -> style.withColor(ChatFormatting.GREEN).withBold(true).withItalic(false))));
        return emerald;
    }
}
