package com.minxforge.minxauth.commands;

import com.minxforge.minxauth.config.MessagesManager;
import com.minxforge.minxauth.managers.AuthManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class ChangePasswordCommand implements CommandExecutor {

    private final AuthManager authManager;
    private final MessagesManager messagesManager;

    public ChangePasswordCommand(AuthManager authManager, MessagesManager messagesManager) {
        this.authManager = authManager;
        this.messagesManager = messagesManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messagesManager.getPrefixed("errors.only-players"));
            return true;
        }

        if (args.length != 2) {
            player.sendMessage(messagesManager.getPrefixed("errors.changepassword-usage"));
            return true;
        }

        authManager.attemptChangePassword(player, args[0], args[1]);
        return true;
    }
}
