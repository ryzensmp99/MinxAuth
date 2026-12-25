package com.minxforge.minxauth.config;

import com.minxforge.minxauth.MinxAuthPlugin;
import com.minxforge.minxauth.utils.ColorUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

public final class MessagesManager {

    private final MinxAuthPlugin plugin;
    private File messagesFile;
    private FileConfiguration config;
    private String prefixRaw;

    public MessagesManager(MinxAuthPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        this.messagesFile = new File(plugin.getDataFolder(), "messages.yml");
        if (!messagesFile.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        this.config = YamlConfiguration.loadConfiguration(messagesFile);

        try (InputStream defaultStream = plugin.getResource("messages.yml")) {
            if (defaultStream != null) {
                YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(defaultStream, StandardCharsets.UTF_8)
                );
                this.config.setDefaults(defaults);
            }
        } catch (Exception ex) {
            plugin.getLogger().warning("Failed to load default messages.yml: " + ex.getMessage());
        }

        this.prefixRaw = this.config.getString("prefix", "&8[&#4ADE80MinxAuth&8] &r");
    }

    public String getRaw(String path) {
        return config.getString(path, "&cMissing message: " + path);
    }

    public Component get(String path) {
        return get(path, Collections.emptyMap(), false);
    }

    public Component getPrefixed(String path) {
        return get(path, Collections.emptyMap(), true);
    }

    public Component get(String path, Map<String, String> placeholders) {
        return get(path, placeholders, false);
    }

    public Component getPrefixed(String path, Map<String, String> placeholders) {
        return get(path, placeholders, true);
    }

    public Component get(String path, Map<String, String> placeholders, boolean withPrefix) {
        String raw = getRaw(path);
        if (withPrefix && prefixRaw != null && !prefixRaw.isEmpty()) {
            raw = prefixRaw + raw;
        }
        return ColorUtil.parse(raw, placeholders);
    }
}
