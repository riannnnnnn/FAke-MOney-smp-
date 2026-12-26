# DonutEconomy (Fabric 1.21.11 Mod)

DonutSMP-inspired PvP economy and Diamond-max Spawn Shop for **Minecraft Java Edition 1.21.11 (Fabric)**.

## Requirements
- Fabric Loader 0.18.4+
- Fabric API (`fabric-api` for 1.21.11)

## Build via GitHub Actions
1. Create a new GitHub repository and upload the files **inside** `DonutEconomy-Fabric/` (`build.gradle`, `gradle.properties`, `settings.gradle`, `src`, `README.md`).
2. Create `.github/workflows/build.yml` on GitHub if hidden folders were skipped during browser upload.
3. Open **Actions -> Build DonutEconomy Fabric JAR** and download `donuteconomy-fabric-1.21.11-jar`.
4. Unzip and place `donuteconomy-fabric-1.0.0+1.21.11.jar` into your `mods/` folder alongside Fabric API.

## Commands
- `/bal [player]` — Check dollar balance
- `/pay <player> <amount>` — Transfer dollars to another online player
- `/setbal <player> <amount>` — Set any player's balance (OP)
- `/eco <set|add|take> <player> <amount>` — Modify balances (OP)
- `/eco setkillreward <amount>` — Set PvP kill reward (OP)
- `/eco setkillsteal <0-100>` — Set % stolen from victim on kill (OP)
- `/eco setprice <item_key> <price>` — Update any shop item price live (OP)
- `/eco reload` — Reload `config/donuteconomy.json` (OP)
- `/spawnshop <spawn|remove>` — Spawn or remove the Spawn Shop villager (OP)
