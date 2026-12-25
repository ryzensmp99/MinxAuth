package dev.minx.auth.command;

import dev.minx.auth.MinxAuthPlugin;
import dev.minx.auth.config.ConfigManager;
import dev.minx.auth.manager.AuthManager;
import dev.minx.auth.storage.AccountData;
import dev.minx.auth.storage.AccountStorage;
import dev.minx.auth.world.LimboWorldManager;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class MinxAuthAdminCommand implements CommandExecutor, TabCompleter {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    private static final List<String> SUBCOMMANDS = List.of("reload", "info", "unregister");

    private final MinxAuthPlugin plugin;
    private final ConfigManager configManager;
    private final AccountStorage accountStorage;
    private final AuthManager authManager;
    private final LimboWorldManager limboWorldManager;

    public MinxAuthAdminCommand(
            MinxAuthPlugin plugin,
            ConfigManager configManager,
            AccountStorage accountStorage,
            AuthManager authManager,
            LimboWorldManager limboWorldManager
    ) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.accountStorage = accountStorage;
        this.authManager = authManager;
        this.limboWorldManager = limboWorldManager;
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        if (!sender.hasPermission("minxauth.admin")) {
            sender.sendMessage(configManager.prefixed("<red>You do not have permission to execute this command.</red>"));
            return true;
        }

        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                configManager.reload();
                limboWorldManager.applyWorldSettings();
                sender.sendMessage(configManager.prefixed("<green>Configuration reloaded successfully.</green>"));
            }
            case "info" -> {
                if (args.length < 2) {
                    sender.sendMessage(configManager.prefixed("<red>Usage: <white>/minxauth info <player></white></red>"));
                    return true;
                }
                handleInfo(sender, args[1]);
            }
            case "unregister" -> {
                if (args.length < 2) {
                    sender.sendMessage(configManager.prefixed("<red>Usage: <white>/minxauth unregister <player></white></red>"));
                    return true;
                }
                handleUnregister(sender, args[1]);
            }
            default -> sendUsage(sender);
        }
        return true;
    }

    private void handleInfo(CommandSender sender, String targetArg) {
        AccountData account = resolveAccount(targetArg);
        if (account == null) {
            sender.sendMessage(configManager.prefixed(
                    "<red>No registered account found for <white><target></white>.</red>",
                    Placeholder.unparsed("target", targetArg)
            ));
            return;
        }

        Player online = Bukkit.getPlayer(account.getUuid());
        String status;
        if (online == null) {
            status = "<gray>Offline</gray>";
        } else if (authManager.isAuthenticated(account.getUuid())) {
            status = "<green>Online (Authenticated)</green>";
        } else {
            status = "<yellow>Online (In Limbo)</yellow>";
        }

        String registered = account.getRegisteredAt() > 0
                ? DATE_FORMAT.format(Instant.ofEpochMilli(account.getRegisteredAt()))
                : "Unknown";
        String lastLogin = account.getLastLogin() > 0
                ? DATE_FORMAT.format(Instant.ofEpochMilli(account.getLastLogin()))
                : "Unknown";

        sender.sendMessage(configManager.parse("<dark_purple>▍</dark_purple> <gradient:#d946ef:#a855f7><bold>MinxAuth Account Info</bold></gradient> <dark_gray>(v" + plugin.getPluginMeta().getVersion() + ")</dark_gray>"));
        sender.sendMessage(configManager.parse("<dark_purple>▍</dark_purple> <gray>Player:</gray> <white><player></white>", Placeholder.unparsed("player", account.getUsername())));
        sender.sendMessage(configManager.parse("<dark_purple>▍</dark_purple> <gray>UUID:</gray> <white><uuid></white>", Placeholder.unparsed("uuid", account.getUuid().toString())));
        sender.sendMessage(configManager.parse("<dark_purple>▍</dark_purple> <gray>Status:</gray> " + status));
        sender.sendMessage(configManager.parse("<dark_purple>▍</dark_purple> <gray>Registered:</gray> <white><date></white>", Placeholder.unparsed("date", registered)));
        sender.sendMessage(configManager.parse("<dark_purple>▍</dark_purple> <gray>Last Login:</gray> <white><date></white>", Placeholder.unparsed("date", lastLogin)));
        sender.sendMessage(configManager.parse("<dark_purple>▍</dark_purple> <gray>Last IP:</gray> <white><ip></white>", Placeholder.unparsed("ip", account.getLastIp())));
    }

    private void handleUnregister(CommandSender sender, String targetArg) {
        AccountData account = resolveAccount(targetArg);
        if (account == null) {
            sender.sendMessage(configManager.prefixed(
                    "<red>No registered account found for <white><target></white>.</red>",
                    Placeholder.unparsed("target", targetArg)
            ));
            return;
        }

        UUID uuid = account.getUuid();
        String username = account.getUsername();
        boolean removed = accountStorage.unregister(uuid);
        if (!removed) {
            sender.sendMessage(configManager.prefixed("<red>Failed to unregister account.</red>"));
            return;
        }

        Player online = Bukkit.getPlayer(uuid);
        if (online != null && online.isOnline()) {
            authManager.handleAdminUnregister(online);
        }

        sender.sendMessage(configManager.prefixed(
                "<green>Successfully unregistered <white><player></white>.</green>",
                Placeholder.unparsed("player", username)
        ));
    }

    private AccountData resolveAccount(String input) {
        AccountData byName = accountStorage.findByName(input);
        if (byName != null) {
            return byName;
        }
        try {
            UUID uuid = UUID.fromString(input);
            return accountStorage.getAccount(uuid);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(configManager.prefixed("<gray>Usage: <white>/minxauth <reload|info|unregister> [player]</white></gray>"));
    }

    @Override
    @Nullable
    public List<String> onTabComplete(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String alias,
            @NotNull String[] args
    ) {
        if (!sender.hasPermission("minxauth.admin")) {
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

        if (args.length == 2 && (args[1] != null)) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("info") || sub.equals("unregister")) {
                String prefix = args[1].toLowerCase(Locale.ROOT);
                List<String> matches = new ArrayList<>();
                for (AccountData account : accountStorage.getAllAccounts()) {
                    String name = account.getUsername();
                    if (name.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                        matches.add(name);
                    }
                }
                return matches;
            }
        }

        return Collections.emptyList();
    }
}
