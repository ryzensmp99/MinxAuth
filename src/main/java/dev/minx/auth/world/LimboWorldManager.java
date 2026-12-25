package dev.minx.auth.world;

import dev.minx.auth.MinxAuthPlugin;
import dev.minx.auth.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.block.Block;

public final class LimboWorldManager {

    private static final int PLATFORM_X = 0;
    private static final int PLATFORM_Y = 63;
    private static final int PLATFORM_Z = 0;

    private final MinxAuthPlugin plugin;
    private final ConfigManager configManager;
    private World limboWorld;

    public LimboWorldManager(MinxAuthPlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
    }

    public void initializeLimboWorld() {
        String worldName = configManager.getLimboWorldName();
        World existing = Bukkit.getWorld(worldName);
        if (existing != null) {
            this.limboWorld = existing;
        } else {
            WorldCreator creator = new WorldCreator(worldName);
            creator.environment(World.Environment.NORMAL);
            creator.type(WorldType.FLAT);
            creator.generateStructures(false);
            creator.generator(new VoidChunkGenerator());
            this.limboWorld = creator.createWorld();
        }

        if (this.limboWorld == null) {
            throw new IllegalStateException("Failed to initialize limbo void world '" + worldName + "'");
        }

        applyWorldSettings();
        plugin.getLogger().info("Limbo void world '" + worldName + "' ready.");
    }

    public void applyWorldSettings() {
        if (limboWorld == null) {
            return;
        }

        limboWorld.setAutoSave(false);
        limboWorld.setDifficulty(Difficulty.PEACEFUL);
        limboWorld.setPVP(false);
        limboWorld.setStorm(false);
        limboWorld.setThundering(false);
        limboWorld.setTime(configManager.getLimboTime());
        limboWorld.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        limboWorld.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        limboWorld.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        limboWorld.setGameRule(GameRule.DO_FIRE_TICK, false);
        limboWorld.setGameRule(GameRule.FALL_DAMAGE, false);
        limboWorld.setGameRule(GameRule.MOB_GRIEFING, false);
        limboWorld.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
        limboWorld.setGameRule(GameRule.SHOW_DEATH_MESSAGES, false);
        limboWorld.setGameRule(GameRule.RANDOM_TICK_SPEED, 0);
        limboWorld.setGameRule(GameRule.KEEP_INVENTORY, true);
        limboWorld.setSpawnLocation(PLATFORM_X, PLATFORM_Y + 1, PLATFORM_Z);

        ensureBarrierPlatform();
    }

    public void ensureBarrierPlatform() {
        if (limboWorld == null) {
            return;
        }
        Block block = limboWorld.getBlockAt(PLATFORM_X, PLATFORM_Y, PLATFORM_Z);
        if (block.getType() != Material.BARRIER) {
            block.setType(Material.BARRIER, false);
        }
    }

    public World getLimboWorld() {
        return limboWorld;
    }

    public Location getSpawnLocation() {
        if (limboWorld == null) {
            initializeLimboWorld();
        }
        ensureBarrierPlatform();
        return new Location(limboWorld, PLATFORM_X + 0.5, PLATFORM_Y + 1.0, PLATFORM_Z + 0.5, 0.0f, 0.0f);
    }

    public boolean isLimboWorld(World world) {
        return world != null && limboWorld != null && world.getUID().equals(limboWorld.getUID());
    }
}
