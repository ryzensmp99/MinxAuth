package dev.minx.auth.listener;

import dev.minx.auth.config.ConfigManager;
import dev.minx.auth.manager.AuthManager;
import java.util.Collection;
import java.util.Set;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class AuthConnectionListener implements Listener {

    private static final Set<String> ALLOWED_COMMANDS = Set.of(
            "login", "l", "register", "reg",
            "minxauth:login", "minxauth:l", "minxauth:register", "minxauth:reg"
    );

    private final AuthManager authManager;
    private final ConfigManager configManager;

    public AuthConnectionListener(AuthManager authManager, ConfigManager configManager) {
        this.authManager = authManager;
        this.configManager = configManager;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        // Suppress default join message completely until authentication succeeds.
        event.joinMessage(null);
        authManager.handleJoin(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (!authManager.isAuthenticated(player.getUniqueId())) {
            event.quitMessage(null);
        }
        authManager.handleQuit(player);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (authManager.isAuthenticated(player.getUniqueId())) {
            return;
        }

        String message = event.getMessage();
        if (message.startsWith("/")) {
            message = message.substring(1);
        }
        String[] parts = message.trim().split("\\s+");
        String label = parts.length == 0 ? "" : parts[0].toLowerCase();

        if (!ALLOWED_COMMANDS.contains(label)) {
            event.setCancelled(true);
            authManager.sendMessage(player, configManager.prefixed(configManager.getCommandBlocked()));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommandSend(PlayerCommandSendEvent event) {
        Player player = event.getPlayer();
        if (authManager.isAuthenticated(player.getUniqueId())) {
            return;
        }

        Collection<String> commands = event.getCommands();
        commands.clear();
        if (authManager.isRegistered(player.getUniqueId())) {
            commands.add("login");
            commands.add("l");
        } else {
            commands.add("register");
            commands.add("reg");
        }
    }
}
