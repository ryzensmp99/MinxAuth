package com.minxforge.minxauth.world;

import com.minxforge.minxauth.MinxAuthPlugin;
import com.minxforge.minxauth.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;

public final class LimboWorldManager {

    private static final int PLATFORM_X = 0;
    private static final int PLATFORM_Y = 64;
    private static final int PLATFORM_Z = 0;

    private final MinxAuthPlugin plugin;
    private final ConfigManager configManager;
    private World limboWorld;

    public LimboWorldManager(MinxAuthPlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
    }

    public void initialize() {
        String worldName = configManager.getLimboWorldName();
        World existing = Bukkit.getWorld(worldName);
        if (existing != null) {
            this.limboWorld = existing;
        } else {
            WorldCreator creator = new WorldCreator(worldName);
            creator.generator(new LimboChunkGenerator());
            creator.environment(World.Environment.NORMAL);
            creator.generateStructures(false);
            this.limboWorld = creator.createWorld();
        }

        if (this.limboWorld == null) {
            throw new IllegalStateException("Failed to create or load limbo world: " + worldName);
        }

        configureWorldRules(this.limboWorld);
        ensurePlatform();
        plugin.getLogger().info("Isolated limbo world '" + worldName + "' is ready.");
    }

    public void applySettings() {
        if (this.limboWorld != null) {
            this.limboWorld.setTime(configManager.getLimboTime());
            ensurePlatform();
        }
    }

    private void configureWorldRules(World world) {
        world.setDifficulty(Difficulty.PEACEFUL);
        world.setSpawnFlags(false, false);
        world.setPVP(false);
        world.setAutoSave(true);
        world.setStorm(false);
        world.setThundering(false);
        world.setTime(configManager.getLimboTime());
        world.setSpawnLocation(PLATFORM_X, PLATFORM_Y + 1, PLATFORM_Z);

        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        world.setGameRule(GameRule.DO_FIRE_TICK, false);
        world.setGameRule(GameRule.KEEP_INVENTORY, true);
        world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
        world.setGameRule(GameRule.FALL_DAMAGE, false);
        world.setGameRule(GameRule.RANDOM_TICK_SPEED, 0);
        world.setGameRule(GameRule.DO_INSOMNIA, false);
    }

    public void ensurePlatform() {
        if (limboWorld == null) {
            return;
        }
        Block base = limboWorld.getBlockAt(PLATFORM_X, PLATFORM_Y, PLATFORM_Z);
        if (base.getType() != Material.BARRIER) {
            base.setType(Material.BARRIER, false);
        }
        Block feet = limboWorld.getBlockAt(PLATFORM_X, PLATFORM_Y + 1, PLATFORM_Z);
        if (feet.getType() != Material.AIR) {
            feet.setType(Material.AIR, false);
        }
        Block head = limboWorld.getBlockAt(PLATFORM_X, PLATFORM_Y + 2, PLATFORM_Z);
        if (head.getType() != Material.AIR) {
            head.setType(Material.AIR, false);
        }
    }

    public Location getLimboSpawn() {
        ensurePlatform();
        return new Location(limboWorld, PLATFORM_X + 0.5, PLATFORM_Y + 1.0, PLATFORM_Z + 0.5, 0.0f, 0.0f);
    }

    public World getLimboWorld() {
        return limboWorld;
    }

    public String getLimboWorldName() {
        return limboWorld != null ? limboWorld.getName() : configManager.getLimboWorldName();
    }

    public boolean isInLimbo(Location location) {
        return location != null && location.getWorld() != null && isLimboWorld(location.getWorld());
    }

    public boolean isLimboWorld(World world) {
        return world != null && limboWorld != null && world.getUID().equals(limboWorld.getUID());
    }

    public Location getFallbackSpawn() {
        String configuredFallback = configManager.getFallbackWorldName();
        if (configuredFallback != null && !configuredFallback.isEmpty()) {
            World configured = Bukkit.getWorld(configuredFallback);
            if (configured != null && !isLimboWorld(configured)) {
                return configured.getSpawnLocation();
            }
        }

        for (World world : Bukkit.getWorlds()) {
            if (!isLimboWorld(world)) {
                return world.getSpawnLocation();
            }
        }

        return getLimboSpawn();
    }
}
