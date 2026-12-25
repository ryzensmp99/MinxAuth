package dev.minx.auth.manager;

import dev.minx.auth.MinxAuthPlugin;
import dev.minx.auth.config.ConfigManager;
import dev.minx.auth.network.PacketChatFilter;
import dev.minx.auth.security.PasswordHasher;
import dev.minx.auth.storage.AccountData;
import dev.minx.auth.storage.AccountStorage;
import dev.minx.auth.storage.PlayerStateBackup;
import dev.minx.auth.world.LimboWorldManager;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;

public final class AuthManager {

    private final MinxAuthPlugin plugin;
    private final ConfigManager configManager;
    private final AccountStorage accountStorage;
    private final PlayerStateBackup stateBackup;
    private final LimboWorldManager limboWorldManager;
    private final PacketChatFilter packetChatFilter;

    private final Set<UUID> authenticatedPlayers = new HashSet<>();
    private final Set<UUID> allowedTeleports = new HashSet<>();
    private final Map<UUID, AuthSession> sessions = new HashMap<>();

    public AuthManager(
            MinxAuthPlugin plugin,
            ConfigManager configManager,
            AccountStorage accountStorage,
            PlayerStateBackup stateBackup,
            LimboWorldManager limboWorldManager,
            PacketChatFilter packetChatFilter
    ) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.accountStorage = accountStorage;
        this.stateBackup = stateBackup;
        this.limboWorldManager = limboWorldManager;
        this.packetChatFilter = packetChatFilter;
    }

    public boolean isAuthenticated(UUID uuid) {
        return authenticatedPlayers.contains(uuid);
    }

    public void markAuthenticated(UUID uuid) {
        authenticatedPlayers.add(uuid);
    }

    public boolean isTeleportAllowed(UUID uuid) {
        return allowedTeleports.contains(uuid);
    }

    public boolean isRegistered(UUID uuid) {
        return accountStorage.isRegistered(uuid);
    }

    public AuthSession getSession(UUID uuid) {
        return sessions.get(uuid);
    }

    public void sendMessage(Player player, Component component) {
        if (configManager.isPacketChatIsolation() && !isAuthenticated(player.getUniqueId())) {
            packetChatFilter.allowOutgoingComponent(player.getUniqueId(), component);
        }
        player.sendMessage(component);
    }

    public void handleJoin(Player player) {
        UUID uuid = player.getUniqueId();
        authenticatedPlayers.remove(uuid);
        endSession(player, false);

        // 1. Save player's real inventory, armor, offhand, XP, and location (without overwriting an existing crash backup).
        stateBackup.captureAndSave(player, true);

        // 2. Attach packet-level chat/system-message suppressor immediately.
        if (configManager.isPacketChatIsolation()) {
            packetChatFilter.attach(player, this::isAuthenticated);
        }

        // 3. Hide this player from all online players, and hide all online players from them.
        hideFromEveryone(player);

        // 4. Clear inventory & XP visually so screen/hotbar remain completely empty.
        clearPlayerDisplayState(player);

        // 5. Assign completely blank scoreboard.
        applyBlankScoreboard(player);

        // 6. Teleport immediately to dedicated void limbo.
        teleportSafely(player, limboWorldManager.getSpawnLocation());

        // 7. Refresh command suggestions so only auth commands appear.
        player.updateCommands();

        // 8. Start countdown BossBar & prompt UI.
        boolean registered = accountStorage.isRegistered(uuid);
        int timeout = configManager.getLoginTimeoutSeconds();
        BossBar bossBar = BossBar.bossBar(
                configManager.parse(configManager.getBossBarTimer(), Placeholder.unparsed("seconds", String.valueOf(timeout))),
                1.0f,
                BossBar.Color.PURPLE,
                BossBar.Overlay.PROGRESS
        );
        AuthSession session = new AuthSession(uuid, timeout, bossBar);
        sessions.put(uuid, session);
        player.showBossBar(bossBar);

        sendPromptTitleAndCard(player, registered);
        startTimerTask(player, session);

        // Re-enforce isolation after 2 ticks in case other plugins modify scoreboard/visibility on join.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline() || isAuthenticated(uuid)) {
                return;
            }
            hideFromEveryone(player);
            applyBlankScoreboard(player);
            clearPlayerDisplayState(player);
            player.updateCommands();
            if (!limboWorldManager.isLimboWorld(player.getWorld())) {
                teleportSafely(player, limboWorldManager.getSpawnLocation());
            }
        }, 2L);
    }

    public void handleQuit(Player player) {
        UUID uuid = player.getUniqueId();
        endSession(player, true);
        packetChatFilter.detach(uuid);
        allowedTeleports.remove(uuid);
        authenticatedPlayers.remove(uuid);
    }

    public void handleLogout(Player player) {
        UUID uuid = player.getUniqueId();
        if (!isAuthenticated(uuid)) {
            sendMessage(player, configManager.prefixed("<red>You are not currently logged in.</red>"));
            return;
        }

        // Save current state before returning to limbo.
        stateBackup.deleteBackup(uuid);
        stateBackup.captureAndSave(player, true);
        authenticatedPlayers.remove(uuid);

        if (configManager.isPacketChatIsolation()) {
            packetChatFilter.attach(player, this::isAuthenticated);
        }

        hideFromEveryone(player);
        clearPlayerDisplayState(player);
        applyBlankScoreboard(player);
        teleportSafely(player, limboWorldManager.getSpawnLocation());
        player.updateCommands();

        int timeout = configManager.getLoginTimeoutSeconds();
        BossBar bossBar = BossBar.bossBar(
                configManager.parse(configManager.getBossBarTimer(), Placeholder.unparsed("seconds", String.valueOf(timeout))),
                1.0f,
                BossBar.Color.PURPLE,
                BossBar.Overlay.PROGRESS
        );
        AuthSession session = new AuthSession(uuid, timeout, bossBar);
        sessions.put(uuid, session);
        player.showBossBar(bossBar);

        sendMessage(player, configManager.prefixed("<yellow>You have been logged out.</yellow>"));
        sendPromptTitleAndCard(player, true);
        startTimerTask(player, session);
    }

    public void attemptLogin(Player player, String password) {
        UUID uuid = player.getUniqueId();
        if (isAuthenticated(uuid)) {
            sendMessage(player, configManager.prefixed("<gray>You are already logged in.</gray>"));
            return;
        }

        AuthSession session = sessions.get(uuid);
        if (session != null && session.isCompleting()) {
            return;
        }

        AccountData account = accountStorage.getAccount(uuid);
        if (account == null) {
            sendMessage(player, configManager.prefixed("<yellow>You are not registered yet. Use <white>/register <password> <confirm></white>.</yellow>"));
            return;
        }

        if (!PasswordHasher.verifyPassword(password, account.getSalt(), account.getPasswordHash())) {
            int maxAttempts = configManager.getMaxAttempts();
            int attempts = session == null ? 1 : session.incrementFailedAttempts();

            Title wrongTitle = Title.title(
                    configManager.parse(configManager.getWrongPasswordTitle()),
                    configManager.parse(
                            configManager.getWrongPasswordSubtitle(),
                            Placeholder.unparsed("attempt", String.valueOf(attempts)),
                            Placeholder.unparsed("max", String.valueOf(maxAttempts))
                    ),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(2200), Duration.ofMillis(300))
            );
            player.showTitle(wrongTitle);
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            sendMessage(player, configManager.prefixed(
                    "<red>Incorrect password! Attempt <white><attempt></white>/<white><max></white>.</red>",
                    Placeholder.unparsed("attempt", String.valueOf(attempts)),
                    Placeholder.unparsed("max", String.valueOf(maxAttempts))
            ));

            if (attempts >= maxAttempts) {
                Component kickMsg = configManager.parse(
                        configManager.getKickMaxAttempts(),
                        Placeholder.unparsed("max", String.valueOf(maxAttempts))
                );
                endSession(player, true);
                player.kick(kickMsg);
            }
            return;
        }

        accountStorage.recordLogin(uuid, player.getName(), extractIp(player));
        completeAuthentication(player, false);
    }

    public void attemptRegister(Player player, String password, String confirm) {
        UUID uuid = player.getUniqueId();
        if (isAuthenticated(uuid)) {
            sendMessage(player, configManager.prefixed("<gray>You are already logged in.</gray>"));
            return;
        }

        AuthSession session = sessions.get(uuid);
        if (session != null && session.isCompleting()) {
            return;
        }

        if (accountStorage.isRegistered(uuid)) {
            sendMessage(player, configManager.prefixed("<yellow>You are already registered! Use <white>/login <password></white>.</yellow>"));
            return;
        }

        if (!password.equals(confirm)) {
            sendMessage(player, configManager.prefixed("<red>Passwords do not match! Please try again.</red>"));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            return;
        }

        int minLen = configManager.getMinPasswordLength();
        int maxLen = configManager.getMaxPasswordLength();
        if (password.length() < minLen) {
            sendMessage(player, configManager.prefixed(
                    "<red>Password must be at least <white><min></white> characters long.</red>",
                    Placeholder.unparsed("min", String.valueOf(minLen))
            ));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            return;
        }
        if (password.length() > maxLen) {
            sendMessage(player, configManager.prefixed(
                    "<red>Password must be at most <white><max></white> characters long.</red>",
                    Placeholder.unparsed("max", String.valueOf(maxLen))
            ));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            return;
        }

        accountStorage.register(uuid, player.getName(), password, extractIp(player));
        completeAuthentication(player, true);
    }

    public void attemptChangePassword(Player player, String oldPassword, String newPassword) {
        UUID uuid = player.getUniqueId();
        if (!isAuthenticated(uuid)) {
            sendMessage(player, configManager.prefixed(configManager.getCommandBlocked()));
            return;
        }

        AccountData account = accountStorage.getAccount(uuid);
        if (account == null) {
            sendMessage(player, configManager.prefixed("<red>Account record not found.</red>"));
            return;
        }

        if (!PasswordHasher.verifyPassword(oldPassword, account.getSalt(), account.getPasswordHash())) {
            sendMessage(player, configManager.prefixed("<red>Your current password is incorrect.</red>"));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 1.0f);
            return;
        }

        int minLen = configManager.getMinPasswordLength();
        int maxLen = configManager.getMaxPasswordLength();
        if (newPassword.length() < minLen || newPassword.length() > maxLen) {
            sendMessage(player, configManager.prefixed(
                    "<red>New password must be between <white><min></white> and <white><max></white> characters.</red>",
                    Placeholder.unparsed("min", String.valueOf(minLen)),
                    Placeholder.unparsed("max", String.valueOf(maxLen))
            ));
            return;
        }

        accountStorage.updatePassword(uuid, newPassword);
        sendMessage(player, configManager.prefixed("<green>Your password has been updated successfully.</green>"));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
    }

    private void completeAuthentication(Player player, boolean newlyRegistered) {
        UUID uuid = player.getUniqueId();
        AuthSession session = sessions.get(uuid);
        if (session != null) {
            session.setCompleting(true);
            session.cancelTask();
            player.hideBossBar(session.getBossBar());
            sessions.remove(uuid);
        }

        // Brief (~1s) fade/blindness transition & confirmation sound.
        player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 25, 0, false, false, false));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.15f);

        Title successTitle = Title.title(
                configManager.parse(configManager.getSuccessTitle()),
                configManager.parse(configManager.getSuccessSubtitle()),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1600), Duration.ofMillis(400))
        );
        player.showTitle(successTitle);

        String confirmRaw = newlyRegistered ? configManager.getRegisterSuccess() : configManager.getLoginSuccess();
        sendMessage(player, configManager.prefixed(confirmRaw));

        // Complete transition smoothly on next short tick so fade looks crisp.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }

            Location targetLocation = stateBackup.getSavedLocationOrFallback(uuid);

            // Restore exact saved inventory, armor, offhand, and XP.
            stateBackup.restoreAndClear(player);

            // Mark authenticated & remove packet chat filter.
            authenticatedPlayers.add(uuid);
            packetChatFilter.detach(uuid);

            // Reset scoreboard back to main server scoreboard.
            ScoreboardManager scoreboardManager = Bukkit.getScoreboardManager();
            if (scoreboardManager != null) {
                player.setScoreboard(scoreboardManager.getMainScoreboard());
            }

            // Restore full command tab-completion.
            player.updateCommands();

            // Teleport back to previous location (or main spawn).
            if (targetLocation != null) {
                teleportSafely(player, targetLocation);
            }

            // Reveal player to all authenticated players (and show authenticated players to them).
            revealToAuthenticated(player);

            // Broadcast styled join message only to authenticated players (and console).
            Component joinBroadcast = configManager.parse(
                    configManager.getJoinBroadcast(),
                    Placeholder.unparsed("player", player.getName())
            );
            Bukkit.getConsoleSender().sendMessage(joinBroadcast);
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (isAuthenticated(online.getUniqueId())) {
                    online.sendMessage(joinBroadcast);
                }
            }
        }, 12L);
    }

    private void sendPromptTitleAndCard(Player player, boolean registered) {
        Title title = registered
                ? Title.title(
                        configManager.parse(configManager.getReturningTitle()),
                        configManager.parse(configManager.getReturningSubtitle()),
                        Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(60), Duration.ofMillis(500))
                )
                : Title.title(
                        configManager.parse(configManager.getNewPlayerTitle()),
                        configManager.parse(configManager.getNewPlayerSubtitle()),
                        Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(60), Duration.ofMillis(500))
                );
        player.showTitle(title);

        List<String> lines = registered ? configManager.getReturningChatCard() : configManager.getNewPlayerChatCard();
        for (String line : lines) {
            sendMessage(player, configManager.parse(line));
        }
    }

    private void startTimerTask(Player player, AuthSession session) {
        UUID uuid = player.getUniqueId();
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || isAuthenticated(uuid) || session.isCompleting()) {
                session.cancelTask();
                return;
            }

            session.decrementSecond();
            int remaining = session.getRemainingSeconds();

            // Keep scoreboard completely blank while unauthenticated.
            applyBlankScoreboardIfNeeded(player);

            if (remaining <= 0) {
                Component kickMsg = configManager.parse(
                        configManager.getKickTimeout(),
                        Placeholder.unparsed("seconds", String.valueOf(session.getTotalSeconds()))
                );
                endSession(player, true);
                player.kick(kickMsg);
                return;
            }

            float progress = Math.max(0.0f, Math.min(1.0f, (float) remaining / (float) session.getTotalSeconds()));
            BossBar bar = session.getBossBar();
            bar.progress(progress);
            bar.name(configManager.parse(
                    configManager.getBossBarTimer(),
                    Placeholder.unparsed("seconds", String.valueOf(remaining))
            ));
            if (remaining <= 10) {
                bar.color(BossBar.Color.RED);
            } else if (remaining <= 30) {
                bar.color(BossBar.Color.YELLOW);
            } else {
                bar.color(BossBar.Color.PURPLE);
            }
        }, 20L, 20L);
        session.setTimerTask(task);
    }

    private void endSession(Player player, boolean hideBar) {
        AuthSession session = sessions.remove(player.getUniqueId());
        if (session != null) {
            session.cancelTask();
            if (hideBar && session.getBossBar() != null) {
                player.hideBossBar(session.getBossBar());
            }
        }
    }

    public void hideFromEveryone(Player target) {
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.getUniqueId().equals(target.getUniqueId())) {
                continue;
            }
            other.hidePlayer(plugin, target);
            target.hidePlayer(plugin, other);
        }
    }

    public void revealToAuthenticated(Player target) {
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.getUniqueId().equals(target.getUniqueId())) {
                continue;
            }
            if (isAuthenticated(other.getUniqueId())) {
                other.showPlayer(plugin, target);
                target.showPlayer(plugin, other);
            } else {
                other.hidePlayer(plugin, target);
                target.hidePlayer(plugin, other);
            }
        }
    }

    private void clearPlayerDisplayState(Player player) {
        player.closeInventory();
        player.getInventory().clear();
        player.getInventory().setArmorContents(new org.bukkit.inventory.ItemStack[4]);
        player.getInventory().setItemInOffHand(null);
        player.setLevel(0);
        player.setExp(0.0f);
        player.setTotalExperience(0);
        player.updateInventory();
    }

    public void applyBlankScoreboard(Player player) {
        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager != null) {
            player.setScoreboard(manager.getNewScoreboard());
        }
    }

    private void applyBlankScoreboardIfNeeded(Player player) {
        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager == null) {
            return;
        }
        Scoreboard current = player.getScoreboard();
        if (current.equals(manager.getMainScoreboard()) || !current.getObjectives().isEmpty()) {
            player.setScoreboard(manager.getNewScoreboard());
        }
    }

    public void teleportSafely(Player player, Location location) {
        if (location == null || location.getWorld() == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        allowedTeleports.add(uuid);
        try {
            player.teleport(location);
        } finally {
            allowedTeleports.remove(uuid);
        }
    }

    private String extractIp(Player player) {
        InetSocketAddress addr = player.getAddress();
        if (addr == null || addr.getAddress() == null) {
            return "unknown";
        }
        return addr.getAddress().getHostAddress();
    }

    public void handleAdminUnregister(Player onlineTarget) {
        UUID uuid = onlineTarget.getUniqueId();
        if (!isAuthenticated(uuid)) {
            stateBackup.restoreAndClear(onlineTarget);
        }
        endSession(onlineTarget, true);
        packetChatFilter.detach(uuid);
        authenticatedPlayers.remove(uuid);
        onlineTarget.kick(configManager.parse(configManager.getKickUnregistered()));
    }

    public void shutdown() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            endSession(player, true);
            packetChatFilter.detach(player.getUniqueId());
        }
        sessions.clear();
        allowedTeleports.clear();
    }
}
