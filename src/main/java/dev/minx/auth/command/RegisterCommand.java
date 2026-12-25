package dev.minx.auth.command;

import dev.minx.auth.manager.AuthManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public final class RegisterCommand implements CommandExecutor {

    private final AuthManager authManager;

    public RegisterCommand(AuthManager authManager) {
        this.authManager = authManager;
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use /register.", NamedTextColor.RED));
            return true;
        }

        if (args.length != 2) {
            authManager.sendMessage(player, Component.text("Usage: /register <password> <confirm>", NamedTextColor.RED));
            return true;
        }

        authManager.attemptRegister(player, args[0], args[1]);
        return true;
    }
}
