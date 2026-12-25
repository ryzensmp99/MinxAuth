package com.minxforge.minxauth.managers;

import com.minxforge.minxauth.MinxAuthPlugin;
import com.minxforge.minxauth.config.ConfigManager;
import com.minxforge.minxauth.config.MessagesManager;
import com.minxforge.minxauth.storage.StorageProvider;
import com.minxforge.minxauth.storage.UserRecord;
import com.minxforge.minxauth.utils.PasswordUtil;
import com.minxforge.minxauth.world.LimboWorldManager;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class AuthManager {

    private final MinxAuthPlugin plugin;
    private final ConfigManager configManager;
    private final MessagesManager messagesManager;
    private final StorageProvider storageProvider;
    private final LimboWorldManager limboWorldManager;
    private final SessionManager sessionManager;

    public AuthManager(
            MinxAuthPlugin plugin,
            ConfigManager configManager,
            MessagesManager messagesManager,
            StorageProvider storageProvider,
            LimboWorldManager limboWorldManager,
            SessionManager sessionManager
    ) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.messagesManager = messagesManager;
        this.storageProvider = storageProvider;
        this.limboWorldManager = limboWorldManager;
        this.sessionManager = sessionManager;
    }

    public void handleJoin(Player player) {
        UUID uuid = player.getUniqueId();
        UserRecord record = storageProvider.getUser(uuid);
        String currentIp = extractIp(player);

        Location returnLocation = resolveReturnLocation(player, record);

        if (canResumeSession(record, currentIp)) {
            sessionManager.markAuthenticated(uuid);
            record.setUsername(player.getName());
            record.setLastIp(currentIp);
            record.setLastLogout(0L);
            storageProvider.saveUser(record);

            if (limboWorldManager.isInLimbo(player.getLocation())) {
                safeTeleport(player, returnLocation);
            }
            revealToAuthenticatedPlayers(player);
            player.sendMessage(messagesManager.getPrefixed("success.session-resumed"));
            playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.2f);
            broadcastJoin(player);
            return;
        }

        enterLimbo(player, returnLocation, record != null);
    }

    public void handleQuit(Player player) {
        UUID uuid = player.getUniqueId();
        boolean wasAuthenticated = sessionManager.isAuthenticated(uuid);

        if (wasAuthenticated) {
            UserRecord record = storageProvider.getUser(uuid);
            if (record != null) {
                record.setUsername(player.getName());
                record.setLastIp(extractIp(player));
                record.setLastLogout(System.currentTimeMillis());
                if (!limboWorldManager.isInLimbo(player.getLocation())) {
                    record.setLastLocation(player.getLocation());
                }
                storageProvider.saveUser(record);
            }
            sessionManager.clearPlayer(uuid);
        } else {
            AuthSession session = sessionManager.removePendingSession(uuid);
            if (session != null) {
                cleanupSessionVisuals(player, session);
                UserRecord record = storageProvider.getUser(uuid);
                if (record != null && session.getReturnLocation() != null
                        && !limboWorldManager.isInLimbo(session.getReturnLocation())) {
                    record.setLastLocation(session.getReturnLocation());
                    storageProvider.saveUser(record);
                }
            }
            sessionManager.clearPlayer(uuid);
        }
    }

    public void handleDisable() {
        for (AuthSession session : sessionManager.getAllPendingSessions()) {
            session.cancelTask();
            Player player = Bukkit.getPlayer(session.getPlayerId());
            if (player != null && player.isOnline()) {
                cleanupSessionVisuals(player, session);
                Location destination = sanitizeDestination(session.getReturnLocation());
                safeTeleport(player, destination);
                revealToAuthenticatedPlayers(player);
            }
        }
    }

    public void attemptRegister(Player player, String password, String confirmPassword) {
        UUID uuid = player.getUniqueId();
        if (sessionManager.isAuthenticated(uuid)) {
            player.sendMessage(messagesManager.getPrefixed("errors.already-authenticated"));
            return;
        }

        if (storageProvider.getUser(uuid) != null) {
            player.sendMessage(messagesManager.getPrefixed("errors.already-registered"));
            return;
        }

        if (!validatePasswordLength(player, password)) {
            playSound(player, Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        if (!password.equals(confirmPassword)) {
            player.sendMessage(messagesManager.getPrefixed("errors.passwords-mismatch"));
            playSound(player, Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        String hash = PasswordUtil.hash(password, configManager.getPbkdf2Iterations());
        UserRecord record = new UserRecord(uuid, player.getName(), hash, System.currentTimeMillis());
        record.setLastIp(extractIp(player));
        record.setLastLogout(0L);

        AuthSession session = sessionManager.getPendingSession(uuid);
        if (session != null && session.getReturnLocation() != null && !limboWorldManager.isInLimbo(session.getReturnLocation())) {
            record.setLastLocation(session.getReturnLocation());
        }
        storageProvider.saveUser(record);

        completeAuthentication(player, session, true);
    }

    public void attemptLogin(Player player, String password) {
        UUID uuid = player.getUniqueId();
        if (sessionManager.isAuthenticated(uuid)) {
            player.sendMessage(messagesManager.getPrefixed("errors.already-authenticated"));
            return;
        }

        UserRecord record = storageProvider.getUser(uuid);
        if (record == null) {
            player.sendMessage(messagesManager.getPrefixed("errors.not-registered"));
            return;
        }

        AuthSession session = sessionManager.getPendingSession(uuid);
        if (!PasswordUtil.verify(password, record.getPasswordHash())) {
            handleFailedLoginAttempt(player, session);
            return;
        }

        record.setUsername(player.getName());
        record.setLastIp(extractIp(player));
        record.setLastLogout(0L);
        storageProvider.saveUser(record);

        completeAuthentication(player, session, false);
    }

    public void attemptChangePassword(Player player, String oldPassword, String newPassword) {
        UUID uuid = player.getUniqueId();
        if (!sessionManager.isAuthenticated(uuid)) {
            player.sendMessage(messagesManager.getPrefixed("errors.not-authenticated"));
            return;
        }

        UserRecord record = storageProvider.getUser(uuid);
        if (record == null) {
            player.sendMessage(messagesManager.getPrefixed("errors.not-registered"));
            return;
        }

        if (!PasswordUtil.verify(oldPassword, record.getPasswordHash())) {
            player.sendMessage(messagesManager.getPrefixed("errors.wrong-old-password"));
            playSound(player, Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        if (oldPassword.equals(newPassword)) {
            player.sendMessage(messagesManager.getPrefixed("errors.password-same"));
            playSound(player, Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        if (!validatePasswordLength(player, newPassword)) {
            playSound(player, Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        String newHash = PasswordUtil.hash(newPassword, configManager.getPbkdf2Iterations());
        record.setPasswordHash(newHash);
        storageProvider.saveUser(record);

        player.sendMessage(messagesManager.getPrefixed("success.password-changed"));
        playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.2f);
    }

    public void logout(Player player) {
        UUID uuid = player.getUniqueId();
        if (!sessionManager.isAuthenticated(uuid)) {
            player.sendMessage(messagesManager.getPrefixed("errors.not-authenticated"));
            return;
        }

        Location currentLocation = player.getLocation().clone();
        UserRecord record = storageProvider.getUser(uuid);
        if (record != null) {
            record.setUsername(player.getName());
            record.setLastIp(null);
            record.setLastLogout(0L);
            if (!limboWorldManager.isInLimbo(currentLocation)) {
                record.setLastLocation(currentLocation);
            }
            storageProvider.saveUser(record);
        }

        Location returnLocation = resolveReturnLocation(player, record);
        player.sendMessage(messagesManager.getPrefixed("success.logged-out"));
        enterLimbo(player, returnLocation, record != null);
    }

    public void handleUnregisteredOnlinePlayer(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        player.kick(messagesManager.get("errors.kick-unregistered"));
    }

    public void enterLimbo(Player player, Location returnLocation, boolean isRegistered) {
        UUID uuid = player.getUniqueId();
        AuthSession previous = sessionManager.removePendingSession(uuid);
        if (previous != null) {
            cleanupSessionVisuals(player, previous);
        }

        AuthSession session = new AuthSession(uuid, sanitizeDestination(returnLocation), configManager.getAuthTimeoutSeconds());
        sessionManager.markUnauthenticated(uuid, session);

        hideFromAllPlayers(player);

        player.setFallDistance(0.0f);
        safeTeleport(player, limboWorldManager.getLimboSpawn());

        startBossBarCountdown(player, session);

        if (isRegistered) {
            player.sendMessage(messagesManager.getPrefixed("prompt.login-chat"));
            player.showTitle(Title.title(
                    messagesManager.get("prompt.login-title"),
                    messagesManager.get("prompt.login-subtitle"),
                    Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(4), Duration.ofMillis(500))
            ));
        } else {
            player.sendMessage(messagesManager.getPrefixed("prompt.register-chat"));
            player.showTitle(Title.title(
                    messagesManager.get("prompt.register-title"),
                    messagesManager.get("prompt.register-subtitle"),
                    Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(4), Duration.ofMillis(500))
            ));
        }
    }

    private void handleFailedLoginAttempt(Player player, AuthSession session) {
        int maxAttempts = configManager.getMaxFailedAttempts();
        int attempt = session != null ? session.incrementAndGetFailedAttempts() : 1;

        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("attempt", String.valueOf(attempt));
        placeholders.put("max", String.valueOf(maxAttempts));

        Component title = messagesManager.get("errors.wrong-password-title", placeholders);
        Component subtitle = messagesManager.get("errors.wrong-password-subtitle", placeholders);

        player.showTitle(Title.title(
                title,
                subtitle,
                Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(350))
        ));
        player.sendMessage(messagesManager.getPrefixed("errors.wrong-password-chat", placeholders));
        playSound(player, Sound.ENTITY_VILLAGER_NO, 0.9f, 0.95f);

        if (attempt >= maxAttempts) {
            player.kick(messagesManager.get("errors.kick-max-attempts", placeholders));
        }
    }

    private void completeAuthentication(Player player, AuthSession session, boolean isRegistration) {
        UUID uuid = player.getUniqueId();
        Location destination = session != null
                ? sanitizeDestination(session.getReturnLocation())
                : limboWorldManager.getFallbackSpawn();

        if (session != null) {
            cleanupSessionVisuals(player, session);
        }
        sessionManager.markAuthenticated(uuid);

        if (configManager.isBlindnessFade()) {
            player.addPotionEffect(new PotionEffect(
                    PotionEffectType.BLINDNESS,
                    configManager.getBlindnessTicks(),
                    0,
                    false,
                    false,
                    false
            ));
        }

        player.showTitle(Title.title(
                messagesManager.get("success.title"),
                messagesManager.get("success.subtitle"),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1200), Duration.ofMillis(400))
        ));
        playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);

        player.sendMessage(messagesManager.getPrefixed(isRegistration ? "success.registered" : "success.logged-in"));

        player.setFallDistance(0.0f);
        safeTeleport(player, destination);

        revealToAuthenticatedPlayers(player);
        broadcastJoin(player);
    }

    private void startBossBarCountdown(Player player, AuthSession session) {
        int total = session.getTotalSeconds();
        BossBar bar = BossBar.bossBar(
                buildBossBarText(total),
                1.0f,
                configManager.getBossBarColorHigh(),
                configManager.getBossBarOverlay()
        );
        session.setBossBar(bar);
        player.showBossBar(bar);

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || sessionManager.isAuthenticated(player.getUniqueId())) {
                cleanupSessionVisuals(player, session);
                return;
            }

            int remaining = session.decrementAndGetRemainingSeconds();
            if (remaining <= 0) {
                cleanupSessionVisuals(player, session);
                Map<String, String> placeholders = new HashMap<>();
                placeholders.put("seconds", String.valueOf(total));
                player.kick(messagesManager.get("errors.kick-timeout", placeholders));
                return;
            }

            float progress = Math.max(0.0f, Math.min(1.0f, (float) remaining / (float) total));
            bar.progress(progress);
            bar.name(buildBossBarText(remaining));
            bar.color(resolveBossBarColor(progress));
        }, 20L, 20L);

        session.setTimerTask(task);
    }

    private Component buildBossBarText(int seconds) {
        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("seconds", String.valueOf(seconds));
        return messagesManager.get("prompt.bossbar", placeholders);
    }

    private BossBar.Color resolveBossBarColor(float progress) {
        if (progress <= 0.25f) {
            return configManager.getBossBarColorLow();
        }
        if (progress <= 0.5f) {
            return configManager.getBossBarColorMedium();
        }
        return configManager.getBossBarColorHigh();
    }

    private void cleanupSessionVisuals(Player player, AuthSession session) {
        session.cancelTask();
        BossBar bar = session.getBossBar();
        if (bar != null) {
            player.hideBossBar(bar);
            session.setBossBar(null);
        }
    }

    private void hideFromAllPlayers(Player target) {
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.getUniqueId().equals(target.getUniqueId())) {
                continue;
            }
            other.hidePlayer(plugin, target);
            target.hidePlayer(plugin, other);
        }
    }

    private void revealToAuthenticatedPlayers(Player target) {
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.getUniqueId().equals(target.getUniqueId())) {
                continue;
            }
            if (sessionManager.isAuthenticated(other.getUniqueId())) {
                other.showPlayer(plugin, target);
                target.showPlayer(plugin, other);
            } else {
                other.hidePlayer(plugin, target);
                target.hidePlayer(plugin, other);
            }
        }
    }

    private void broadcastJoin(Player player) {
        if (!configManager.isBroadcastJoinMessage()) {
            return;
        }
        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("player", player.getName());
        Bukkit.broadcast(messagesManager.get("join-broadcast", placeholders));
    }

    private boolean validatePasswordLength(Player player, String password) {
        int min = configManager.getMinPasswordLength();
        int max = configManager.getMaxPasswordLength();
        if (password.length() < min) {
            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("min", String.valueOf(min));
            player.sendMessage(messagesManager.getPrefixed("errors.password-too-short", placeholders));
            return false;
        }
        if (password.length() > max) {
            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("max", String.valueOf(max));
            player.sendMessage(messagesManager.getPrefixed("errors.password-too-long", placeholders));
            return false;
        }
        return true;
    }

    private boolean canResumeSession(UserRecord record, String currentIp) {
        if (!configManager.isSessionResumeEnabled() || record == null || currentIp == null) {
            return false;
        }
        if (record.getLastIp() == null || !record.getLastIp().equals(currentIp)) {
            return false;
        }
        long lastLogout = record.getLastLogout();
        if (lastLogout <= 0L) {
            return false;
        }
        long elapsedMillis = System.currentTimeMillis() - lastLogout;
        long allowedMillis = configManager.getSessionResumeTimeoutSeconds() * 1000L;
        return elapsedMillis >= 0L && elapsedMillis <= allowedMillis;
    }

    private Location resolveReturnLocation(Player player, UserRecord record) {
        Location current = player.getLocation();
        if (!limboWorldManager.isInLimbo(current)) {
            return current.clone();
        }
        if (record != null) {
            Location stored = record.resolveLastLocation(limboWorldManager.getLimboWorldName());
            if (stored != null) {
                return stored;
            }
        }
        return limboWorldManager.getFallbackSpawn();
    }

    private Location sanitizeDestination(Location destination) {
        if (destination == null || destination.getWorld() == null || limboWorldManager.isInLimbo(destination)) {
            return limboWorldManager.getFallbackSpawn();
        }
        return destination;
    }

    private void safeTeleport(Player player, Location location) {
        if (location == null || location.getWorld() == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        sessionManager.setAllowInternalTeleport(uuid, true);
        try {
            player.teleport(location);
        } finally {
            sessionManager.setAllowInternalTeleport(uuid, false);
        }
    }

    private void playSound(Player player, Sound sound, float volume, float pitch) {
        if (!configManager.isSoundsEnabled()) {
            return;
        }
        player.playSound(player.getLocation(), sound, volume, pitch);
    }

    private String extractIp(Player player) {
        InetSocketAddress address = player.getAddress();
        if (address == null || address.getAddress() == null) {
            return null;
        }
        return address.getAddress().getHostAddress();
    }
}
