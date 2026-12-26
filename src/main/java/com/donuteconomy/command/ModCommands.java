package com.donuteconomy.command;

import com.donuteconomy.DonutEconomyMod;
import com.donuteconomy.config.ModConfig;
import com.donuteconomy.economy.EconomyManager;
import com.donuteconomy.shop.ShopManager;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.List;
import java.util.UUID;

public final class ModCommands {

    private ModCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher,
                                ModConfig config,
                                EconomyManager economyManager,
                                ShopManager shopManager) {

        SuggestionProvider<CommandSourceStack> onlinePlayerSuggestions = (ctx, builder) -> {
            MinecraftServer server = ctx.getSource().getServer();
            List<String> names = server.getPlayerList().getPlayers().stream()
                    .map(p -> p.getName().getString())
                    .toList();
            return SharedSuggestionProvider.suggest(names, builder);
        };

        SuggestionProvider<CommandSourceStack> priceKeySuggestions = (ctx, builder) ->
                SharedSuggestionProvider.suggest(shopManager.getItemKeys(), builder);

        // /bal [player]
        dispatcher.register(Commands.literal("bal")
                .executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    long bal = economyManager.getBalance(player.getUUID());
                    ctx.getSource().sendSuccess(() -> Component.literal("[Economy] ")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                            .append(Component.literal("Balance: ").withStyle(ChatFormatting.GRAY))
                            .append(Component.literal(EconomyManager.formatDollars(bal)).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)), false);
                    return 1;
                })
                .then(Commands.argument("player", StringArgumentType.word())
                        .requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                        .suggests(onlinePlayerSuggestions)
                        .executes(ctx -> {
                            String targetName = StringArgumentType.getString(ctx, "player");
                            UUID targetId = economyManager.resolvePlayerUuid(ctx.getSource().getServer(), targetName);
                            if (targetId == null) {
                                ctx.getSource().sendFailure(Component.literal("[Economy] Player not found: " + targetName));
                                return 0;
                            }
                            long bal = economyManager.getBalance(targetId);
                            ctx.getSource().sendSuccess(() -> Component.literal("[Economy] ")
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                                    .append(Component.literal(targetName + "'s Balance: ").withStyle(ChatFormatting.GRAY))
                                    .append(Component.literal(EconomyManager.formatDollars(bal)).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)), false);
                            return 1;
                        }))
        );

        // /pay <player> <amount>
        dispatcher.register(Commands.literal("pay")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                .executes(ctx -> {
                                    ServerPlayer sender = ctx.getSource().getPlayerOrException();
                                    ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
                                    long amount = LongArgumentType.getLong(ctx, "amount");

                                    EconomyManager.TransferResult result = economyManager.transfer(sender.getUUID(), target.getUUID(), amount);
                                    switch (result) {
                                        case INVALID_AMOUNT -> {
                                            ctx.getSource().sendFailure(Component.literal("[Pay] Amount must be at least $1."));
                                            return 0;
                                        }
                                        case SELF_TRANSFER -> {
                                            ctx.getSource().sendFailure(Component.literal("[Pay] You cannot pay yourself."));
                                            return 0;
                                        }
                                        case INSUFFICIENT_FUNDS -> {
                                            ctx.getSource().sendFailure(Component.literal("[Pay] Insufficient funds! Your balance is "
                                                    + EconomyManager.formatDollars(economyManager.getBalance(sender.getUUID()))));
                                            return 0;
                                        }
                                        case RECIPIENT_CAP_EXCEEDED -> {
                                            ctx.getSource().sendFailure(Component.literal("[Pay] Transfer exceeds recipient's maximum balance cap."));
                                            return 0;
                                        }
                                        case SUCCESS -> {
                                            String formatted = EconomyManager.formatDollars(amount);
                                            if (sender.level() instanceof ServerLevel senderLevel) {
                                                senderLevel.playSound(null, sender.getX(), sender.getY(), sender.getZ(),
                                                        SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7f, 1.1f);
                                            }
                                            if (target.level() instanceof ServerLevel targetLevel) {
                                                targetLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                                                        SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 1.3f);
                                            }

                                            sender.sendSystemMessage(Component.literal("[Pay] ")
                                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                                                    .append(Component.literal("Sent ").withStyle(ChatFormatting.GRAY))
                                                    .append(Component.literal(formatted).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
                                                    .append(Component.literal(" to ").withStyle(ChatFormatting.GRAY))
                                                    .append(Component.literal(target.getName().getString()).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                                                    .append(Component.literal(" | New Balance: ").withStyle(ChatFormatting.DARK_GRAY))
                                                    .append(Component.literal(EconomyManager.formatDollars(economyManager.getBalance(sender.getUUID()))).withStyle(ChatFormatting.GREEN)));

                                            target.sendSystemMessage(Component.literal("[Pay] ")
                                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                                                    .append(Component.literal("Received ").withStyle(ChatFormatting.GRAY))
                                                    .append(Component.literal(formatted).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
                                                    .append(Component.literal(" from ").withStyle(ChatFormatting.GRAY))
                                                    .append(Component.literal(sender.getName().getString()).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                                                    .append(Component.literal(" | New Balance: ").withStyle(ChatFormatting.DARK_GRAY))
                                                    .append(Component.literal(EconomyManager.formatDollars(economyManager.getBalance(target.getUUID()))).withStyle(ChatFormatting.GREEN)));
                                            return 1;
                                        }
                                    }
                                    return 0;
                                })))
        );

        // /setbal <player> <amount> (Admin command to set any player's balance)
        dispatcher.register(Commands.literal("setbal")
                .requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                .then(Commands.argument("player", StringArgumentType.word())
                        .suggests(onlinePlayerSuggestions)
                        .then(Commands.argument("amount", LongArgumentType.longArg(0L))
                                .executes(ctx -> setPlayerBalance(
                                        ctx.getSource(),
                                        economyManager,
                                        StringArgumentType.getString(ctx, "player"),
                                        LongArgumentType.getLong(ctx, "amount")
                                ))))
        );

        // /eco <set|add|take|setkillreward|setkillsteal|setprice|reload>
        dispatcher.register(Commands.literal("eco")
                .requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                .then(Commands.literal("set")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .suggests(onlinePlayerSuggestions)
                                .then(Commands.argument("amount", LongArgumentType.longArg(0L))
                                        .executes(ctx -> setPlayerBalance(
                                                ctx.getSource(),
                                                economyManager,
                                                StringArgumentType.getString(ctx, "player"),
                                                LongArgumentType.getLong(ctx, "amount")
                                        )))))
                .then(Commands.literal("add")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .suggests(onlinePlayerSuggestions)
                                .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                        .executes(ctx -> {
                                            String name = StringArgumentType.getString(ctx, "player");
                                            long amount = LongArgumentType.getLong(ctx, "amount");
                                            UUID id = economyManager.resolvePlayerUuid(ctx.getSource().getServer(), name);
                                            if (id == null) {
                                                ctx.getSource().sendFailure(Component.literal("[Admin] Player not found: " + name));
                                                return 0;
                                            }
                                            long added = economyManager.addBalance(id, amount);
                                            ctx.getSource().sendSuccess(() -> Component.literal("[Admin] ")
                                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                                                    .append(Component.literal("Added ").withStyle(ChatFormatting.GRAY))
                                                    .append(Component.literal(EconomyManager.formatDollars(added)).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
                                                    .append(Component.literal(" to " + name + " | Balance: ").withStyle(ChatFormatting.GRAY))
                                                    .append(Component.literal(EconomyManager.formatDollars(economyManager.getBalance(id))).withStyle(ChatFormatting.GREEN)), true);
                                            return 1;
                                        }))))
                .then(Commands.literal("take")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .suggests(onlinePlayerSuggestions)
                                .then(Commands.argument("amount", LongArgumentType.longArg(1L))
                                        .executes(ctx -> {
                                            String name = StringArgumentType.getString(ctx, "player");
                                            long amount = LongArgumentType.getLong(ctx, "amount");
                                            UUID id = economyManager.resolvePlayerUuid(ctx.getSource().getServer(), name);
                                            if (id == null) {
                                                ctx.getSource().sendFailure(Component.literal("[Admin] Player not found: " + name));
                                                return 0;
                                            }
                                            long taken = economyManager.takeUpTo(id, amount);
                                            ctx.getSource().sendSuccess(() -> Component.literal("[Admin] ")
                                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                                                    .append(Component.literal("Deducted ").withStyle(ChatFormatting.GRAY))
                                                    .append(Component.literal(EconomyManager.formatDollars(taken)).withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
                                                    .append(Component.literal(" from " + name + " | Balance: ").withStyle(ChatFormatting.GRAY))
                                                    .append(Component.literal(EconomyManager.formatDollars(economyManager.getBalance(id))).withStyle(ChatFormatting.GREEN)), true);
                                            return 1;
                                        }))))
                .then(Commands.literal("setkillreward")
                        .then(Commands.argument("amount", LongArgumentType.longArg(0L))
                                .executes(ctx -> {
                                    long reward = LongArgumentType.getLong(ctx, "amount");
                                    config.setKillReward(reward);
                                    ctx.getSource().sendSuccess(() -> Component.literal("[Admin] ")
                                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                                            .append(Component.literal("PvP kill reward set to ").withStyle(ChatFormatting.GRAY))
                                            .append(Component.literal(EconomyManager.formatDollars(config.getKillReward())).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)), true);
                                    return 1;
                                })))
                .then(Commands.literal("setkillsteal")
                        .then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                                .executes(ctx -> {
                                    int pct = IntegerArgumentType.getInteger(ctx, "percent");
                                    config.setKillStealPercent(pct);
                                    ctx.getSource().sendSuccess(() -> Component.literal("[Admin] ")
                                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                                            .append(Component.literal("PvP victim balance steal set to ").withStyle(ChatFormatting.GRAY))
                                            .append(Component.literal(pct + "%").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)), true);
                                    return 1;
                                })))
                .then(Commands.literal("setprice")
                        .then(Commands.argument("item", StringArgumentType.word())
                                .suggests(priceKeySuggestions)
                                .then(Commands.argument("price", LongArgumentType.longArg(1L))
                                        .executes(ctx -> {
                                            String key = StringArgumentType.getString(ctx, "item").toLowerCase();
                                            long price = LongArgumentType.getLong(ctx, "price");
                                            if (!shopManager.updatePrice(key, price)) {
                                                ctx.getSource().sendFailure(Component.literal("[Admin] Unknown shop item key: " + key));
                                                return 0;
                                            }
                                            ctx.getSource().sendSuccess(() -> Component.literal("[Admin] ")
                                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                                                    .append(Component.literal("Updated price of " + key + " to ").withStyle(ChatFormatting.GRAY))
                                                    .append(Component.literal(EconomyManager.formatDollars(price)).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)), true);
                                            return 1;
                                        }))))
                .then(Commands.literal("reload")
                        .executes(ctx -> {
                            config.reload();
                            shopManager.applyConfigPrices();
                            ctx.getSource().sendSuccess(() -> Component.literal("[Admin] ")
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                                    .append(Component.literal("Reloaded config/donuteconomy.json and shop prices.").withStyle(ChatFormatting.GREEN)), true);
                            return 1;
                        }))
        );

        // /spawnshop <spawn|remove>
        dispatcher.register(Commands.literal("spawnshop")
                .requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                .then(Commands.literal("spawn")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            ServerLevel level = ctx.getSource().getLevel();
                            Villager villager = EntityType.VILLAGER.create(level, EntitySpawnReason.COMMAND);
                            if (villager == null) {
                                ctx.getSource().sendFailure(Component.literal("[Admin] Failed to create Spawn Shop villager."));
                                return 0;
                            }

                            villager.setPos(player.getX(), player.getY(), player.getZ());
                            villager.setYRot(player.getYRot());
                            villager.setYHeadRot(player.getYRot());
                            villager.setNoAi(true);
                            villager.setInvulnerable(true);
                            villager.setSilent(true);
                            villager.setPersistenceRequired();
                            villager.setCustomName(Component.literal("Spawn Shop").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                            villager.setCustomNameVisible(true);
                            villager.setVillagerData(villager.getVillagerData()
                                    .withProfession(level.registryAccess(), VillagerProfession.WEAPONSMITH)
                                    .withLevel(5));
                            villager.setOffers(new MerchantOffers());
                            villager.addTag(DonutEconomyMod.SHOP_VILLAGER_TAG);

                            level.addFreshEntity(villager);
                            ctx.getSource().sendSuccess(() -> Component.literal("[Admin] ")
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                                    .append(Component.literal("Spawn Shop villager created at your location.").withStyle(ChatFormatting.GREEN)), true);
                            return 1;
                        }))
                .then(Commands.literal("remove")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            ServerLevel level = ctx.getSource().getLevel();
                            List<Villager> nearby = level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(5.0));
                            int removed = 0;
                            for (Villager v : nearby) {
                                if (v.getTags().contains(DonutEconomyMod.SHOP_VILLAGER_TAG)) {
                                    v.discard();
                                    removed++;
                                }
                            }
                            final int count = removed;
                            ctx.getSource().sendSuccess(() -> Component.literal("[Admin] ")
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                                    .append(Component.literal("Removed " + count + " Spawn Shop villager(s) within 5 blocks.").withStyle(ChatFormatting.YELLOW)), true);
                            return 1;
                        }))
        );
    }

    private static int setPlayerBalance(CommandSourceStack source, EconomyManager economyManager,
                                        String targetName, long amount) {
        MinecraftServer server = source.getServer();
        UUID targetId = economyManager.resolvePlayerUuid(server, targetName);
        if (targetId == null) {
            source.sendFailure(Component.literal("[Admin] Player not found (they must have joined at least once): " + targetName));
            return 0;
        }

        economyManager.setBalance(targetId, amount);
        String formatted = EconomyManager.formatDollars(economyManager.getBalance(targetId));

        source.sendSuccess(() -> Component.literal("[Admin] ")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal("Set ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(targetName).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD))
                .append(Component.literal("'s balance to ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(formatted).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)), true);

        ServerPlayer onlineTarget = server.getPlayerList().getPlayer(targetId);
        if (onlineTarget != null && onlineTarget != source.getEntity()) {
            onlineTarget.sendSystemMessage(Component.literal("[Economy] ")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                    .append(Component.literal("Your balance was set to ").withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(formatted).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)));
        }
        return 1;
    }
}
