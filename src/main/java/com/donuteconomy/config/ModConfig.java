package com.donuteconomy.config;

import com.donuteconomy.DonutEconomyMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ModConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path configPath;

    private long killReward = 1000L;
    private int killStealPercent = 0;
    private long maxBalance = 1_000_000_000_000L;
    private long purchaseCooldownMs = 250L;
    private final Map<String, Long> prices = new LinkedHashMap<>();

    private ModConfig(Path configPath) {
        this.configPath = configPath;
        populateDefaultPrices();
    }

    public static ModConfig load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("donuteconomy.json");
        ModConfig cfg = new ModConfig(path);
        cfg.reload();
        return cfg;
    }

    private void populateDefaultPrices() {
        prices.clear();
        // Weapons (Netherite weapons allowed; NO Maces)
        prices.put("diamond_sword", 2000L);
        prices.put("netherite_sword", 10000L);
        prices.put("diamond_axe", 2000L);
        prices.put("netherite_axe", 8000L);
        prices.put("bow", 1500L);
        prices.put("crossbow", 2000L);

        // Armor (Diamond ONLY — Maximum armor tier is DIAMOND)
        prices.put("diamond_helmet", 2000L);
        prices.put("diamond_chestplate", 4000L);
        prices.put("diamond_leggings", 3500L);
        prices.put("diamond_boots", 2000L);

        // Consumables
        prices.put("golden_apple", 250L);
        prices.put("enchanted_golden_apple", 5000L);

        // Combat Supplies
        prices.put("arrows_16", 200L);
        prices.put("ender_pearl", 300L);
        prices.put("potion_strength_2", 500L);
        prices.put("potion_swiftness_2", 400L);
        prices.put("potion_healing_2", 350L);
        prices.put("potion_fire_res", 400L);
        prices.put("potion_turtle_master", 600L);
    }

    public synchronized void reload() {
        populateDefaultPrices();
        if (!Files.exists(configPath)) {
            save();
            return;
        }
        try {
            String raw = Files.readString(configPath, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();

            if (root.has("kill_reward")) {
                killReward = Math.max(0L, root.get("kill_reward").getAsLong());
            }
            if (root.has("kill_steal_percent")) {
                killStealPercent = Math.max(0, Math.min(100, root.get("kill_steal_percent").getAsInt()));
            }
            if (root.has("max_balance")) {
                maxBalance = Math.max(1L, root.get("max_balance").getAsLong());
            }
            if (root.has("purchase_cooldown_ms")) {
                purchaseCooldownMs = Math.max(100L, root.get("purchase_cooldown_ms").getAsLong());
            }
            if (root.has("prices") && root.get("prices").isJsonObject()) {
                JsonObject priceObj = root.getAsJsonObject("prices");
                for (String key : prices.keySet()) {
                    if (priceObj.has(key)) {
                        long val = priceObj.get(key).getAsLong();
                        // Block free purchases strictly (price must be >= 1)
                        if (val >= 1L) {
                            prices.put(key, val);
                        }
                    }
                }
            }
        } catch (Exception e) {
            DonutEconomyMod.LOGGER.error("Failed to read donuteconomy.json, using defaults: {}", e.getMessage());
        }
        save();
    }

    public synchronized void save() {
        try {
            Files.createDirectories(configPath.getParent());
            JsonObject root = new JsonObject();
            root.addProperty("kill_reward", killReward);
            root.addProperty("kill_steal_percent", killStealPercent);
            root.addProperty("max_balance", maxBalance);
            root.addProperty("purchase_cooldown_ms", purchaseCooldownMs);

            JsonObject priceObj = new JsonObject();
            for (Map.Entry<String, Long> entry : prices.entrySet()) {
                priceObj.addProperty(entry.getKey(), entry.getValue());
            }
            root.add("prices", priceObj);

            Files.writeString(configPath, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            DonutEconomyMod.LOGGER.error("Failed to save donuteconomy.json: {}", e.getMessage());
        }
    }

    public long getKillReward() {
        return killReward;
    }

    public void setKillReward(long reward) {
        this.killReward = Math.max(0L, Math.min(maxBalance, reward));
        save();
    }

    public int getKillStealPercent() {
        return killStealPercent;
    }

    public void setKillStealPercent(int percent) {
        this.killStealPercent = Math.max(0, Math.min(100, percent));
        save();
    }

    public long getMaxBalance() {
        return maxBalance;
    }

    public long getPurchaseCooldownMs() {
        return purchaseCooldownMs;
    }

    public long getPrice(String key, long fallback) {
        long val = prices.getOrDefault(key, fallback);
        return val >= 1L ? val : fallback;
    }

    public boolean setPrice(String key, long price) {
        if (price < 1L || !prices.containsKey(key)) {
            return false;
        }
        prices.put(key, price);
        save();
        return true;
    }
}
