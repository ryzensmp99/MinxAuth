package dev.minx.auth.command;

import dev.minx.auth.config.ConfigManager;
import dev.minx.auth.manager.AuthManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public final class ChangePasswordCommand implements CommandExecutor {

    private final AuthManager authManager;
    private final ConfigManager configManager;

    public ChangePasswordCommand(AuthManager authManager, ConfigManager configManager) {
        this.authManager = authManager;
        this.configManager = configManager;
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use /changepassword.", NamedTextColor.RED));
            return true;
        }

        if (args.length != 2) {
            authManager.sendMessage(player, configManager.prefixed("<red>Usage: <white>/changepassword <oldPassword> <newPassword></white></red>"));
            return true;
        }

        authManager.attemptChangePassword(player, args[0], args[1]);
        return true;
    }
}
