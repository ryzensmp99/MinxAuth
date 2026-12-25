package com.minxforge.minxauth.config;

import com.minxforge.minxauth.MinxAuthPlugin;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Locale;

public final class ConfigManager {

    private final MinxAuthPlugin plugin;

    private String storageType;
    private String sqliteFileName;
    private String yamlFileName;

    private int minPasswordLength;
    private int maxPasswordLength;
    private int maxFailedAttempts;
    private int pbkdf2Iterations;
    private boolean blockDuplicateNames;

    private String limboWorldName;
    private String fallbackWorldName;
    private long limboTime;
    private int authTimeoutSeconds;
    private boolean broadcastJoinMessage;

    private boolean sessionResumeEnabled;
    private long sessionResumeTimeoutSeconds;

    private boolean blindnessFade;
    private int blindnessTicks;
    private boolean soundsEnabled;
    private BossBar.Color bossBarColorHigh;
    private BossBar.Color bossBarColorMedium;
    private BossBar.Color bossBarColorLow;
    private BossBar.Overlay bossBarOverlay;

    public ConfigManager(MinxAuthPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        FileConfiguration cfg = plugin.getConfig();

        this.storageType = cfg.getString("storage.type", "yaml").trim().toLowerCase(Locale.ROOT);
        this.sqliteFileName = cfg.getString("storage.sqlite-file", "users.db").trim();
        this.yamlFileName = cfg.getString("storage.yaml-file", "users.yml").trim();

        this.minPasswordLength = Math.max(1, cfg.getInt("security.min-password-length", 6));
        this.maxPasswordLength = Math.max(this.minPasswordLength, cfg.getInt("security.max-password-length", 32));
        this.maxFailedAttempts = Math.max(1, cfg.getInt("security.max-failed-attempts", 5));
        this.pbkdf2Iterations = Math.max(10000, cfg.getInt("security.pbkdf2-iterations", 120000));
        this.blockDuplicateNames = cfg.getBoolean("security.block-duplicate-names", true);

        this.limboWorldName = cfg.getString("limbo.world-name", "minxauth_limbo").trim();
        if (this.limboWorldName.isEmpty()) {
            this.limboWorldName = "minxauth_limbo";
        }
        this.fallbackWorldName = cfg.getString("limbo.fallback-world", "").trim();
        this.limboTime = cfg.getLong("limbo.time", 18000L);
        this.authTimeoutSeconds = Math.max(10, cfg.getInt("limbo.auth-timeout-seconds", 60));
        this.broadcastJoinMessage = cfg.getBoolean("limbo.broadcast-join-message", true);

        this.sessionResumeEnabled = cfg.getBoolean("session.resume-enabled", true);
        this.sessionResumeTimeoutSeconds = Math.max(0L, cfg.getLong("session.resume-timeout-seconds", 300L));

        this.blindnessFade = cfg.getBoolean("effects.blindness-fade", true);
        this.blindnessTicks = Math.max(5, cfg.getInt("effects.blindness-ticks", 25));
        this.soundsEnabled = cfg.getBoolean("effects.sounds-enabled", true);
        this.bossBarColorHigh = parseBossBarColor(cfg.getString("effects.bossbar-color-high", "GREEN"), BossBar.Color.GREEN);
        this.bossBarColorMedium = parseBossBarColor(cfg.getString("effects.bossbar-color-medium", "YELLOW"), BossBar.Color.YELLOW);
        this.bossBarColorLow = parseBossBarColor(cfg.getString("effects.bossbar-color-low", "RED"), BossBar.Color.RED);
        this.bossBarOverlay = parseBossBarOverlay(cfg.getString("effects.bossbar-overlay", "PROGRESS"), BossBar.Overlay.PROGRESS);
    }

    private BossBar.Color parseBossBarColor(String value, BossBar.Color fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return BossBar.Color.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("Invalid BossBar color '" + value + "', defaulting to " + fallback.name() + ".");
            return fallback;
        }
    }

    private BossBar.Overlay parseBossBarOverlay(String value, BossBar.Overlay fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return BossBar.Overlay.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("Invalid BossBar overlay '" + value + "', defaulting to " + fallback.name() + ".");
            return fallback;
        }
    }

    public String getStorageType() {
        return storageType;
    }

    public String getSqliteFileName() {
        return sqliteFileName;
    }

    public String getYamlFileName() {
        return yamlFileName;
    }

    public int getMinPasswordLength() {
        return minPasswordLength;
    }

    public int getMaxPasswordLength() {
        return maxPasswordLength;
    }

    public int getMaxFailedAttempts() {
        return maxFailedAttempts;
    }

    public int getPbkdf2Iterations() {
        return pbkdf2Iterations;
    }

    public boolean isBlockDuplicateNames() {
        return blockDuplicateNames;
    }

    public String getLimboWorldName() {
        return limboWorldName;
    }

    public String getFallbackWorldName() {
        return fallbackWorldName;
    }

    public long getLimboTime() {
        return limboTime;
    }

    public int getAuthTimeoutSeconds() {
        return authTimeoutSeconds;
    }

    public boolean isBroadcastJoinMessage() {
        return broadcastJoinMessage;
    }

    public boolean isSessionResumeEnabled() {
        return sessionResumeEnabled;
    }

    public long getSessionResumeTimeoutSeconds() {
        return sessionResumeTimeoutSeconds;
    }

    public boolean isBlindnessFade() {
        return blindnessFade;
    }

    public int getBlindnessTicks() {
        return blindnessTicks;
    }

    public boolean isSoundsEnabled() {
        return soundsEnabled;
    }

    public BossBar.Color getBossBarColorHigh() {
        return bossBarColorHigh;
    }

    public BossBar.Color getBossBarColorMedium() {
        return bossBarColorMedium;
    }

    public BossBar.Color getBossBarColorLow() {
        return bossBarColorLow;
    }

    public BossBar.Overlay getBossBarOverlay() {
        return bossBarOverlay;
    }
}
