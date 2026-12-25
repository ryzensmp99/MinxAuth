package com.minxforge.minxauth.listeners;

import com.minxforge.minxauth.config.ConfigManager;
import com.minxforge.minxauth.config.MessagesManager;
import com.minxforge.minxauth.managers.AuthManager;
import com.minxforge.minxauth.managers.SessionManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

public final class ConnectionListener implements Listener {

    private final ConfigManager configManager;
    private final MessagesManager messagesManager;
    private final AuthManager authManager;
    private final SessionManager sessionManager;

    public ConnectionListener(
            ConfigManager configManager,
            MessagesManager messagesManager,
            AuthManager authManager,
            SessionManager sessionManager
    ) {
        this.configManager = configManager;
        this.messagesManager = messagesManager;
        this.authManager = authManager;
        this.sessionManager = sessionManager;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAsyncPreLogin(AsyncPlayerPreLoginEvent event) {
        if (!configManager.isBlockDuplicateNames()) {
            return;
        }
        String connectingName = event.getName();
        UUID connectingId = event.getUniqueId();

        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getName().equalsIgnoreCase(connectingName) && !online.getUniqueId().equals(connectingId)) {
                event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, messagesManager.get("errors.kick-duplicate-name"));
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        event.joinMessage(null);
        authManager.handleJoin(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (!sessionManager.isAuthenticated(player.getUniqueId())) {
            event.quitMessage(null);
        }
        authManager.handleQuit(player);
    }
}
