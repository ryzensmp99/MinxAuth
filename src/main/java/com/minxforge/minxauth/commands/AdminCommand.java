package com.minxforge.minxauth.commands;

import com.minxforge.minxauth.MinxAuthPlugin;
import com.minxforge.minxauth.config.ConfigManager;
import com.minxforge.minxauth.config.MessagesManager;
import com.minxforge.minxauth.managers.AuthManager;
import com.minxforge.minxauth.managers.SessionManager;
import com.minxforge.minxauth.storage.StorageProvider;
import com.minxforge.minxauth.storage.UserRecord;
import com.minxforge.minxauth.world.LimboWorldManager;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AdminCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN_PERMISSION = "minxauth.admin";
    private static final List<String> SUBCOMMANDS = Arrays.asList("reload", "info", "unregister");

    private final MinxAuthPlugin plugin;
    private final ConfigManager configManager;
    private final MessagesManager messagesManager;
    private final StorageProvider storageProvider;
    private final AuthManager authManager;
    private final SessionManager sessionManager;
    private final LimboWorldManager limboWorldManager;

    public AdminCommand(
            MinxAuthPlugin plugin,
            ConfigManager configManager,
            MessagesManager messagesManager,
            StorageProvider storageProvider,
            AuthManager authManager,
            SessionManager sessionManager,
            LimboWorldManager limboWorldManager
    ) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.messagesManager = messagesManager;
        this.storageProvider = storageProvider;
        this.authManager = authManager;
        this.sessionManager = sessionManager;
        this.limboWorldManager = limboWorldManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            sender.sendMessage(messagesManager.getPrefixed("errors.no-permission"));
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage(messagesManager.getPrefixed("admin.usage"));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> handleReload(sender);
            case "info" -> handleInfo(sender);
            case "unregister" -> handleUnregister(sender, args);
            default -> sender.sendMessage(messagesManager.getPrefixed("admin.usage"));
        }
        return true;
    }

    private void handleReload(CommandSender sender) {
        configManager.load();
        messagesManager.load();
        storageProvider.reload();
        limboWorldManager.applySettings();
        sender.sendMessage(messagesManager.getPrefixed("admin.reloaded"));
    }

    private void handleInfo(CommandSender sender) {
        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("version", plugin.getPluginMeta().getVersion());
        placeholders.put("storage", storageProvider.getStorageType());
        placeholders.put("count", String.valueOf(storageProvider.getUserCount()));
        placeholders.put("authenticated", String.valueOf(sessionManager.getAuthenticatedCount()));
        placeholders.put("limbo", String.valueOf(sessionManager.getPendingCount()));
        placeholders.put("world", limboWorldManager.getLimboWorldName());

        sender.sendMessage(messagesManager.get("admin.info-header"));
        sender.sendMessage(messagesManager.get("admin.info-version", placeholders));
        sender.sendMessage(messagesManager.get("admin.info-storage", placeholders));
        sender.sendMessage(messagesManager.get("admin.info-registered", placeholders));
        sender.sendMessage(messagesManager.get("admin.info-authenticated", placeholders));
        sender.sendMessage(messagesManager.get("admin.info-limbo", placeholders));
        sender.sendMessage(messagesManager.get("admin.info-world", placeholders));
        sender.sendMessage(messagesManager.get("admin.info-footer"));
    }

    private void handleUnregister(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(messagesManager.getPrefixed("admin.unregister-usage"));
            return;
        }

        String targetName = args[1];
        UserRecord record = storageProvider.getUserByName(targetName);
        if (record == null) {
            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("player", targetName);
            sender.sendMessage(messagesManager.getPrefixed("admin.unregister-not-found", placeholders));
            return;
        }

        String resolvedName = record.getUsername() != null && !record.getUsername().isEmpty()
                ? record.getUsername()
                : targetName;

        storageProvider.deleteUser(record.getUuid());

        Player online = Bukkit.getPlayer(record.getUuid());
        if (online != null && online.isOnline()) {
            authManager.handleUnregisteredOnlinePlayer(online);
        }

        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("player", resolvedName);
        sender.sendMessage(messagesManager.getPrefixed("admin.unregister-success", placeholders));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            return Collections.emptyList();
        }

        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> matches = new ArrayList<>();
            for (String sub : SUBCOMMANDS) {
                if (sub.startsWith(prefix)) {
                    matches.add(sub);
                }
            }
            return matches;
        }

        if (args.length == 2 && "unregister".equalsIgnoreCase(args[0])) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> matches = new ArrayList<>();
            for (UserRecord record : storageProvider.getAllUsers()) {
                String name = record.getUsername();
                if (name != null && name.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    matches.add(name);
                }
            }
            Collections.sort(matches, String.CASE_INSENSITIVE_ORDER);
            return matches;
        }

        return Collections.emptyList();
    }
}
