package com.minxforge.minxauth.storage;

import com.minxforge.minxauth.MinxAuthPlugin;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class YamlStorage implements StorageProvider {

    private final MinxAuthPlugin plugin;
    private final String fileName;
    private final Map<UUID, UserRecord> usersById = new ConcurrentHashMap<>();
    private final Map<String, UUID> idByName = new ConcurrentHashMap<>();

    private File file;
    private YamlConfiguration yaml;

    public YamlStorage(MinxAuthPlugin plugin, String fileName) {
        this.plugin = plugin;
        this.fileName = (fileName == null || fileName.isBlank()) ? "users.yml" : fileName;
    }

    @Override
    public String getStorageType() {
        return "YAML (" + fileName + ")";
    }

    @Override
    public synchronized void initialize() {
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            plugin.getLogger().warning("Could not create plugin data directory: " + plugin.getDataFolder());
        }
        this.file = new File(plugin.getDataFolder(), fileName);
        if (!this.file.exists()) {
            try {
                if (!this.file.createNewFile()) {
                    plugin.getLogger().warning("Could not create storage file: " + file.getAbsolutePath());
                }
            } catch (IOException ex) {
                plugin.getLogger().severe("Failed to create " + fileName + ": " + ex.getMessage());
            }
        }
        reload();
    }

    @Override
    public synchronized void reload() {
        this.yaml = YamlConfiguration.loadConfiguration(file);
        this.usersById.clear();
        this.idByName.clear();

        ConfigurationSection usersSection = yaml.getConfigurationSection("users");
        if (usersSection == null) {
            return;
        }

        for (String key : usersSection.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                ConfigurationSection section = usersSection.getConfigurationSection(key);
                if (section == null) {
                    continue;
                }

                String username = section.getString("username", "");
                String passwordHash = section.getString("password-hash", "");
                long registeredAt = section.getLong("registered-at", 0L);

                UserRecord record = new UserRecord(uuid, username, passwordHash, registeredAt);
                record.setLastIp(section.getString("last-ip", null));
                record.setLastLogout(section.getLong("last-logout", 0L));

                if (section.isConfigurationSection("last-location")) {
                    ConfigurationSection loc = section.getConfigurationSection("last-location");
                    if (loc != null) {
                        record.setRawLocation(
                                loc.getString("world", null),
                                loc.getDouble("x", 0.0),
                                loc.getDouble("y", 0.0),
                                loc.getDouble("z", 0.0),
                                (float) loc.getDouble("yaw", 0.0),
                                (float) loc.getDouble("pitch", 0.0),
                                true
                        );
                    }
                }

                usersById.put(uuid, record);
                if (!username.isEmpty()) {
                    idByName.put(username.toLowerCase(Locale.ROOT), uuid);
                }
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping invalid UUID entry in " + fileName + ": " + key);
            }
        }
    }

    @Override
    public synchronized void saveUser(UserRecord record) {
        if (record == null) {
            return;
        }

        UserRecord previous = usersById.put(record.getUuid(), record);
        if (previous != null && previous.getUsername() != null && !previous.getUsername().isEmpty()) {
            idByName.remove(previous.getUsername().toLowerCase(Locale.ROOT), record.getUuid());
        }
        if (record.getUsername() != null && !record.getUsername().isEmpty()) {
            idByName.put(record.getUsername().toLowerCase(Locale.ROOT), record.getUuid());
        }

        String base = "users." + record.getUuid();
        yaml.set(base + ".username", record.getUsername());
        yaml.set(base + ".password-hash", record.getPasswordHash());
        yaml.set(base + ".registered-at", record.getRegisteredAt());
        yaml.set(base + ".last-ip", record.getLastIp());
        yaml.set(base + ".last-logout", record.getLastLogout());

        if (record.hasLastLocation()) {
            yaml.set(base + ".last-location.world", record.getLastWorld());
            yaml.set(base + ".last-location.x", record.getLastX());
            yaml.set(base + ".last-location.y", record.getLastY());
            yaml.set(base + ".last-location.z", record.getLastZ());
            yaml.set(base + ".last-location.yaw", record.getLastYaw());
            yaml.set(base + ".last-location.pitch", record.getLastPitch());
        } else {
            yaml.set(base + ".last-location", null);
        }

        persist();
    }

    @Override
    public synchronized void deleteUser(UUID uuid) {
        if (uuid == null) {
            return;
        }
        UserRecord removed = usersById.remove(uuid);
        if (removed != null && removed.getUsername() != null && !removed.getUsername().isEmpty()) {
            idByName.remove(removed.getUsername().toLowerCase(Locale.ROOT), uuid);
        }
        yaml.set("users." + uuid, null);
        persist();
    }

    @Override
    public UserRecord getUser(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        return usersById.get(uuid);
    }

    @Override
    public UserRecord getUserByName(String username) {
        if (username == null || username.isEmpty()) {
            return null;
        }
        UUID uuid = idByName.get(username.toLowerCase(Locale.ROOT));
        return uuid == null ? null : usersById.get(uuid);
    }

    @Override
    public Collection<UserRecord> getAllUsers() {
        return Collections.unmodifiableList(new ArrayList<>(usersById.values()));
    }

    @Override
    public int getUserCount() {
        return usersById.size();
    }

    @Override
    public synchronized void close() {
        if (yaml != null && file != null) {
            persist();
        }
    }

    private void persist() {
        try {
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Failed to save " + fileName + ": " + ex.getMessage());
        }
    }
}
