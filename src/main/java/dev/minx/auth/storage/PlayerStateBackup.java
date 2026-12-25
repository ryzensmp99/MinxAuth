package dev.minx.auth.storage;

import dev.minx.auth.MinxAuthPlugin;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

public final class PlayerStateBackup {

    private final MinxAuthPlugin plugin;
    private final File backupDir;
    private final Map<UUID, PlayerStateData> memoryBackups = new HashMap<>();

    public PlayerStateBackup(MinxAuthPlugin plugin) {
        this.plugin = plugin;
        this.backupDir = new File(plugin.getDataFolder(), "backups");
        if (!backupDir.exists()) {
            backupDir.mkdirs();
        }
    }

    public boolean hasBackup(UUID uuid) {
        return memoryBackups.containsKey(uuid) || getBackupFile(uuid).exists();
    }

    public PlayerStateData captureAndSave(Player player, boolean avoidLimboLocation) {
        UUID uuid = player.getUniqueId();
        PlayerStateData existing = getOrLoad(uuid);
        if (existing != null) {
            return existing;
        }

        PlayerInventory inv = player.getInventory();
        ItemStack[] contents = cloneItems(inv.getContents());
        ItemStack[] armor = cloneItems(inv.getArmorContents());
        ItemStack offHand = inv.getItemInOffHand() == null ? null : inv.getItemInOffHand().clone();
        int level = player.getLevel();
        float exp = player.getExp();
        int totalExp = player.getTotalExperience();
        Location location = player.getLocation().clone();

        if (avoidLimboLocation && location.getWorld() != null
                && location.getWorld().getName().equalsIgnoreCase(plugin.getConfigManager().getLimboWorldName())) {
            location = getFallbackSpawn();
        }

        PlayerStateData state = new PlayerStateData(contents, armor, offHand, level, exp, totalExp, location);
        memoryBackups.put(uuid, state);
        writeToDisk(uuid, state);
        return state;
    }

    public PlayerStateData getOrLoad(UUID uuid) {
        PlayerStateData cached = memoryBackups.get(uuid);
        if (cached != null) {
            return cached;
        }
        File file = getBackupFile(uuid);
        if (!file.exists()) {
            return null;
        }
        PlayerStateData loaded = readFromDisk(file);
        if (loaded != null) {
            memoryBackups.put(uuid, loaded);
        }
        return loaded;
    }

    public void restoreAndClear(Player player) {
        UUID uuid = player.getUniqueId();
        PlayerStateData state = getOrLoad(uuid);
        if (state == null) {
            return;
        }

        PlayerInventory inv = player.getInventory();
        inv.clear();

        if (state.getContents() != null) {
            ItemStack[] target = new ItemStack[inv.getContents().length];
            int limit = Math.min(target.length, state.getContents().length);
            for (int i = 0; i < limit; i++) {
                target[i] = state.getContents()[i] == null ? null : state.getContents()[i].clone();
            }
            inv.setContents(target);
        }

        if (state.getArmorContents() != null) {
            ItemStack[] armor = new ItemStack[4];
            int limit = Math.min(4, state.getArmorContents().length);
            for (int i = 0; i < limit; i++) {
                armor[i] = state.getArmorContents()[i] == null ? null : state.getArmorContents()[i].clone();
            }
            inv.setArmorContents(armor);
        }

        if (state.getOffHand() != null) {
            inv.setItemInOffHand(state.getOffHand().clone());
        } else {
            inv.setItemInOffHand(null);
        }

        player.setTotalExperience(0);
        player.setLevel(Math.max(0, state.getLevel()));
        float clampedExp = Math.max(0.0f, Math.min(1.0f, state.getExp()));
        player.setExp(clampedExp);
        player.setTotalExperience(Math.max(0, state.getTotalExperience()));
        player.updateInventory();

        deleteBackup(uuid);
    }

    public Location getSavedLocationOrFallback(UUID uuid) {
        PlayerStateData state = getOrLoad(uuid);
        if (state != null && state.getLocation() != null && state.getLocation().getWorld() != null) {
            String limboName = plugin.getConfigManager().getLimboWorldName();
            if (!state.getLocation().getWorld().getName().equalsIgnoreCase(limboName)) {
                return state.getLocation().clone();
            }
        }
        return getFallbackSpawn();
    }

    public Location getFallbackSpawn() {
        String limboName = plugin.getConfigManager().getLimboWorldName();
        for (World world : Bukkit.getWorlds()) {
            if (!world.getName().equalsIgnoreCase(limboName)) {
                return world.getSpawnLocation().clone();
            }
        }
        return null;
    }

    public void deleteBackup(UUID uuid) {
        memoryBackups.remove(uuid);
        File file = getBackupFile(uuid);
        if (file.exists() && !file.delete()) {
            plugin.getLogger().warning("Could not delete backup file: " + file.getName());
        }
    }

    private File getBackupFile(UUID uuid) {
        return new File(backupDir, uuid.toString() + ".yml");
    }

    private void writeToDisk(UUID uuid, PlayerStateData state) {
        if (!backupDir.exists()) {
            backupDir.mkdirs();
        }
        YamlConfiguration config = new YamlConfiguration();
        config.set("inventory.contents", Arrays.asList(state.getContents()));
        config.set("inventory.armor", Arrays.asList(state.getArmorContents()));
        config.set("inventory.offhand", state.getOffHand());
        config.set("xp.level", state.getLevel());
        config.set("xp.exp", (double) state.getExp());
        config.set("xp.total", state.getTotalExperience());

        Location loc = state.getLocation();
        if (loc != null && loc.getWorld() != null) {
            config.set("location.world", loc.getWorld().getName());
            config.set("location.x", loc.getX());
            config.set("location.y", loc.getY());
            config.set("location.z", loc.getZ());
            config.set("location.yaw", (double) loc.getYaw());
            config.set("location.pitch", (double) loc.getPitch());
        }

        try {
            config.save(getBackupFile(uuid));
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Failed to write state backup for " + uuid, ex);
        }
    }

    private PlayerStateData readFromDisk(File file) {
        try {
            YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
            ItemStack[] contents = readItemArray(config.getList("inventory.contents"));
            ItemStack[] armor = readItemArray(config.getList("inventory.armor"));
            ItemStack offHand = config.getItemStack("inventory.offhand");
            int level = config.getInt("xp.level", 0);
            float exp = (float) config.getDouble("xp.exp", 0.0);
            int totalExp = config.getInt("xp.total", 0);

            Location location = null;
            ConfigurationSection locSection = config.getConfigurationSection("location");
            if (locSection != null) {
                String worldName = locSection.getString("world");
                World world = worldName == null ? null : Bukkit.getWorld(worldName);
                if (world != null) {
                    double x = locSection.getDouble("x");
                    double y = locSection.getDouble("y");
                    double z = locSection.getDouble("z");
                    float yaw = (float) locSection.getDouble("yaw");
                    float pitch = (float) locSection.getDouble("pitch");
                    location = new Location(world, x, y, z, yaw, pitch);
                }
            }

            return new PlayerStateData(contents, armor, offHand, level, exp, totalExp, location);
        } catch (Exception ex) {
            plugin.getLogger().log(Level.SEVERE, "Failed to read state backup file " + file.getName(), ex);
            return null;
        }
    }

    private ItemStack[] readItemArray(List<?> rawList) {
        if (rawList == null) {
            return new ItemStack[0];
        }
        List<ItemStack> items = new ArrayList<>(rawList.size());
        for (Object obj : rawList) {
            if (obj instanceof ItemStack item) {
                items.add(item.clone());
            } else {
                items.add(null);
            }
        }
        return items.toArray(new ItemStack[0]);
    }

    private ItemStack[] cloneItems(ItemStack[] source) {
        if (source == null) {
            return new ItemStack[0];
        }
        ItemStack[] copy = new ItemStack[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = source[i] == null ? null : source[i].clone();
        }
        return copy;
    }
}
