package com.donuteconomy.economy;

import com.donuteconomy.DonutEconomyMod;
import com.donuteconomy.config.ModConfig;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class EconomyManager {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final ModConfig config;
    private final Map<UUID, Long> balances = new HashMap<>();
    private final Map<String, UUID> knownNames = new HashMap<>();
    private Path storagePath;

    public EconomyManager(ModConfig config) {
        this.config = config;
    }

    public synchronized void loadForServer(MinecraftServer server) {
        balances.clear();
        knownNames.clear();
        this.storagePath = server.getWorldPath(LevelResource.ROOT)
                .resolve("donuteconomy")
                .resolve("balances.json");

        if (!Files.exists(storagePath)) {
            save();
            return;
        }

        try {
            String raw = Files.readString(storagePath, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();

            if (root.has("balances") && root.get("balances").isJsonObject()) {
                JsonObject balObj = root.getAsJsonObject("balances");
                for (Map.Entry<String, JsonElement> entry : balObj.entrySet()) {
                    try {
                        UUID id = UUID.fromString(entry.getKey());
                        long val = Math.max(0L, Math.min(config.getMaxBalance(), entry.getValue().getAsLong()));
                        balances.put(id, val);
                    } catch (Exception ignored) {
                    }
                }
            }

            if (root.has("names") && root.get("names").isJsonObject()) {
                JsonObject namesObj = root.getAsJsonObject("names");
                for (Map.Entry<String, JsonElement> entry : namesObj.entrySet()) {
                    try {
                        knownNames.put(entry.getKey().toLowerCase(Locale.ROOT),
                                UUID.fromString(entry.getValue().getAsString()));
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception e) {
            DonutEconomyMod.LOGGER.error("Failed to load balances.json: {}", e.getMessage());
        }
    }

    public synchronized void save() {
        if (storagePath == null) {
            return;
        }
        try {
            Files.createDirectories(storagePath.getParent());
            JsonObject root = new JsonObject();

            JsonObject balObj = new JsonObject();
            for (Map.Entry<UUID, Long> entry : balances.entrySet()) {
                balObj.addProperty(entry.getKey().toString(), entry.getValue());
            }
            root.add("balances", balObj);

            JsonObject namesObj = new JsonObject();
            for (Map.Entry<String, UUID> entry : knownNames.entrySet()) {
                namesObj.addProperty(entry.getKey(), entry.getValue().toString());
            }
            root.add("names", namesObj);

            Files.writeString(storagePath, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            DonutEconomyMod.LOGGER.error("Failed to save balances.json: {}", e.getMessage());
        }
    }

    public synchronized void registerPlayer(ServerPlayer player) {
        knownNames.put(player.getName().getString().toLowerCase(Locale.ROOT), player.getUUID());
        balances.putIfAbsent(player.getUUID(), 0L);
        save();
    }

    public synchronized UUID resolvePlayerUuid(MinecraftServer server, String name) {
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) {
            knownNames.put(online.getName().getString().toLowerCase(Locale.ROOT), online.getUUID());
            return online.getUUID();
        }
        return knownNames.get(name.toLowerCase(Locale.ROOT));
    }

    public synchronized long getBalance(UUID uuid) {
        return balances.getOrDefault(uuid, 0L);
    }

    public synchronized void setBalance(UUID uuid, long amount) {
        long clamped = Math.max(0L, Math.min(config.getMaxBalance(), amount));
        balances.put(uuid, clamped);
        save();
    }

    public synchronized long addBalance(UUID uuid, long amount) {
        if (amount <= 0L) {
            return 0L;
        }
        long current = getBalance(uuid);
        long headroom = Math.max(0L, config.getMaxBalance() - current);
        long actual = Math.min(amount, headroom);
        balances.put(uuid, current + actual);
        save();
        return actual;
    }

    public synchronized boolean withdraw(UUID uuid, long amount) {
        if (amount <= 0L) {
            return false;
        }
        long current = getBalance(uuid);
        if (current < amount) {
            return false;
        }
        balances.put(uuid, current - amount);
        save();
        return true;
    }

    public synchronized long takeUpTo(UUID uuid, long amount) {
        if (amount <= 0L) {
            return 0L;
        }
        long current = getBalance(uuid);
        long taken = Math.min(current, amount);
        balances.put(uuid, current - taken);
        save();
        return taken;
    }

    public synchronized TransferResult transfer(UUID from, UUID to, long amount) {
        if (amount <= 0L) {
            return TransferResult.INVALID_AMOUNT;
        }
        if (from.equals(to)) {
            return TransferResult.SELF_TRANSFER;
        }
        long senderBal = getBalance(from);
        if (senderBal < amount) {
            return TransferResult.INSUFFICIENT_FUNDS;
        }
        long recipientBal = getBalance(to);
        if (amount > (config.getMaxBalance() - recipientBal)) {
            return TransferResult.RECIPIENT_CAP_EXCEEDED;
        }
        balances.put(from, senderBal - amount);
        balances.put(to, recipientBal + amount);
        save();
        return TransferResult.SUCCESS;
    }

    public static String formatDollars(long amount) {
        return "$" + NumberFormat.getIntegerInstance(Locale.US).format(amount);
    }

    public enum TransferResult {
        SUCCESS,
        INVALID_AMOUNT,
        SELF_TRANSFER,
        INSUFFICIENT_FUNDS,
        RECIPIENT_CAP_EXCEEDED
    }
}
