package dev.minx.auth.storage;

import dev.minx.auth.MinxAuthPlugin;
import dev.minx.auth.security.PasswordHasher;
import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class AccountStorage {

    private final MinxAuthPlugin plugin;
    private final File file;
    private final Map<UUID, AccountData> accounts = new HashMap<>();

    public AccountStorage(MinxAuthPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "accounts.yml");
    }

    public synchronized void load() {
        accounts.clear();
        if (!file.exists()) {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            return;
        }

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = config.getConfigurationSection("accounts");
        if (section == null) {
            return;
        }

        for (String key : section.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                ConfigurationSection entry = section.getConfigurationSection(key);
                if (entry == null) {
                    continue;
                }
                String username = entry.getString("username", "Unknown");
                String salt = entry.getString("salt");
                String hash = entry.getString("hash");
                long registeredAt = entry.getLong("registered-at", 0L);
                long lastLogin = entry.getLong("last-login", 0L);
                String lastIp = entry.getString("last-ip", "unknown");

                if (salt == null || hash == null) {
                    plugin.getLogger().warning("Skipping corrupt account entry for UUID " + key);
                    continue;
                }

                accounts.put(uuid, new AccountData(uuid, username, salt, hash, registeredAt, lastLogin, lastIp));
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Skipping invalid UUID entry in accounts.yml: " + key);
            }
        }

        plugin.getLogger().info("Loaded " + accounts.size() + " registered account(s).");
    }

    public synchronized void save() {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        YamlConfiguration config = new YamlConfiguration();
        for (AccountData data : accounts.values()) {
            String path = "accounts." + data.getUuid().toString();
            config.set(path + ".username", data.getUsername());
            config.set(path + ".salt", data.getSalt());
            config.set(path + ".hash", data.getPasswordHash());
            config.set(path + ".registered-at", data.getRegisteredAt());
            config.set(path + ".last-login", data.getLastLogin());
            config.set(path + ".last-ip", data.getLastIp());
        }

        try {
            config.save(file);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save accounts.yml", ex);
        }
    }

    public synchronized boolean isRegistered(UUID uuid) {
        return accounts.containsKey(uuid);
    }

    public synchronized AccountData getAccount(UUID uuid) {
        return accounts.get(uuid);
    }

    public synchronized AccountData findByName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        for (AccountData data : accounts.values()) {
            if (data.getUsername().equalsIgnoreCase(name)) {
                return data;
            }
        }
        return null;
    }

    public synchronized AccountData register(UUID uuid, String username, String rawPassword, String ip) {
        long now = System.currentTimeMillis();
        String salt = PasswordHasher.generateSalt();
        String hash = PasswordHasher.hashPassword(rawPassword, salt);
        AccountData data = new AccountData(uuid, username, salt, hash, now, now, ip == null ? "unknown" : ip);
        accounts.put(uuid, data);
        save();
        return data;
    }

    public synchronized void updatePassword(UUID uuid, String newRawPassword) {
        AccountData data = accounts.get(uuid);
        if (data == null) {
            return;
        }
        String salt = PasswordHasher.generateSalt();
        String hash = PasswordHasher.hashPassword(newRawPassword, salt);
        data.setSalt(salt);
        data.setPasswordHash(hash);
        save();
    }

    public synchronized void recordLogin(UUID uuid, String username, String ip) {
        AccountData data = accounts.get(uuid);
        if (data == null) {
            return;
        }
        data.setUsername(username);
        data.setLastLogin(System.currentTimeMillis());
        if (ip != null) {
            data.setLastIp(ip);
        }
        save();
    }

    public synchronized boolean unregister(UUID uuid) {
        AccountData removed = accounts.remove(uuid);
        if (removed != null) {
            save();
            return true;
        }
        return false;
    }

    public synchronized Collection<AccountData> getAllAccounts() {
        return Collections.unmodifiableCollection(new HashMap<>(accounts).values());
    }
}
