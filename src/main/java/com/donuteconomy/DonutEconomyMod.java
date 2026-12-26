package com.donuteconomy;

import com.donuteconomy.command.ModCommands;
import com.donuteconomy.config.ModConfig;
import com.donuteconomy.economy.EconomyManager;
import com.donuteconomy.shop.ShopManager;
import com.donuteconomy.shop.ShopMenu;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class DonutEconomyMod implements ModInitializer {

    public static final String MOD_ID = "donuteconomy";
    public static final String SHOP_VILLAGER_TAG = "donut_spawn_shop";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static ModConfig config;
    private static EconomyManager economyManager;
    private static ShopManager shopManager;

    @Override
    public void onInitialize() {
        config = ModConfig.load();
        economyManager = new EconomyManager(config);
        shopManager = new ShopManager(config);

        registerLifecycleEvents();
        registerGameplayEvents();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                ModCommands.register(dispatcher, config, economyManager, shopManager));

        LOGGER.info("DonutEconomy Fabric 1.21.11 initialized (Diamond Armor Max | PvP-Only Economy).");
    }

    private void registerLifecycleEvents() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            config.reload();
            shopManager.applyConfigPrices();
            economyManager.loadForServer(server);
            LOGGER.info("DonutEconomy loaded persistent balances for world.");
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            economyManager.save();
            config.save();
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                economyManager.registerPlayer(handler.getPlayer()));
    }

    private void registerGameplayEvents() {
        // Protect Spawn Shop villager from all damage
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !entity.getTags().contains(SHOP_VILLAGER_TAG));

        // PvP-ONLY kill reward (flat bounty + optional victim balance steal %)
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (!(entity instanceof ServerPlayer victim)) {
                return;
            }
            ServerPlayer killer = null;
            if (damageSource.getEntity() instanceof ServerPlayer directKiller) {
                killer = directKiller;
            } else if (victim.getLastHurtByMob() instanceof ServerPlayer lastAttacker) {
                killer = lastAttacker;
            }

            if (killer == null || killer.getUUID().equals(victim.getUUID())) {
                return;
            }

            long reward = config.getKillReward();
            long stolen = 0L;

            int stealPercent = config.getKillStealPercent();
            if (stealPercent > 0) {
                long victimBal = economyManager.getBalance(victim.getUUID());
                long calcSteal = (victimBal / 100L) * stealPercent + ((victimBal % 100L) * stealPercent) / 100L;
                if (calcSteal > 0L) {
                    stolen = economyManager.takeUpTo(victim.getUUID(), calcSteal);
                    if (stolen > 0L) {
                        victim.sendSystemMessage(Component.literal("[PvP] ")
                                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                                .append(Component.literal("You were killed by ").withStyle(ChatFormatting.GRAY))
                                .append(Component.literal(killer.getName().getString()).withStyle(ChatFormatting.YELLOW))
                                .append(Component.literal(" and lost ").withStyle(ChatFormatting.GRAY))
                                .append(Component.literal(EconomyManager.formatDollars(stolen)).withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
                                .append(Component.literal(" | Balance: ").withStyle(ChatFormatting.DARK_GRAY))
                                .append(Component.literal(EconomyManager.formatDollars(economyManager.getBalance(victim.getUUID()))).withStyle(ChatFormatting.GREEN)));
                    }
                }
            }

            long totalEarned = reward + stolen;
            if (totalEarned > 0L) {
                long added = economyManager.addBalance(killer.getUUID(), totalEarned);
                if (added > 0L) {
                    if (killer.level() instanceof ServerLevel killerLevel) {
                        killerLevel.playSound(null, killer.getX(), killer.getY(), killer.getZ(),
                                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 1.2f);
                    }
                    killer.sendSystemMessage(Component.literal("[PvP] ")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                            .append(Component.literal("Killed ").withStyle(ChatFormatting.GRAY))
                            .append(Component.literal(victim.getName().getString()).withStyle(ChatFormatting.YELLOW))
                            .append(Component.literal(" -> ").withStyle(ChatFormatting.DARK_GRAY))
                            .append(Component.literal("+" + EconomyManager.formatDollars(added)).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
                            .append(Component.literal(" | Balance: ").withStyle(ChatFormatting.DARK_GRAY))
                            .append(Component.literal(EconomyManager.formatDollars(economyManager.getBalance(killer.getUUID()))).withStyle(ChatFormatting.GREEN)));
                }
            }
        });

        // Right-click Spawn Shop villager -> open custom GUI; non-shop villagers -> strip emerald sell trades
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClientSide() || hand != InteractionHand.MAIN_HAND) {
                return InteractionResult.PASS;
            }
            if (!(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }

            if (entity.getTags().contains(SHOP_VILLAGER_TAG)) {
                ShopMenu.openMainMenu(serverPlayer, entity, economyManager, shopManager);
                return InteractionResult.SUCCESS;
            }

            // Strictly enforce "No selling items to villagers" on all normal villagers
            if (entity instanceof Villager villager) {
                MerchantOffers offers = villager.getOffers();
                offers.removeIf(offer -> offer.getResult().is(Items.EMERALD));
            }
            return InteractionResult.PASS;
        });
    }

    public static ModConfig getConfig() {
        return config;
    }

    public static EconomyManager getEconomyManager() {
        return economyManager;
    }

    public static ShopManager getShopManager() {
        return shopManager;
    }
}
