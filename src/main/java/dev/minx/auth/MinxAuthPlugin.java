package dev.minx.auth;

import dev.minx.auth.command.ChangePasswordCommand;
import dev.minx.auth.command.LoginCommand;
import dev.minx.auth.command.LogoutCommand;
import dev.minx.auth.command.MinxAuthAdminCommand;
import dev.minx.auth.command.RegisterCommand;
import dev.minx.auth.config.ConfigManager;
import dev.minx.auth.listener.AuthConnectionListener;
import dev.minx.auth.listener.AuthRestrictionListener;
import dev.minx.auth.manager.AuthManager;
import dev.minx.auth.network.PacketChatFilter;
import dev.minx.auth.storage.AccountStorage;
import dev.minx.auth.storage.PlayerStateBackup;
import dev.minx.auth.world.LimboWorldManager;
import java.util.Collections;
import java.util.Objects;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class MinxAuthPlugin extends JavaPlugin {

    private ConfigManager configManager;
    private AccountStorage accountStorage;
    private PlayerStateBackup playerStateBackup;
    private LimboWorldManager limboWorldManager;
    private PacketChatFilter packetChatFilter;
    private AuthManager authManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.configManager = new ConfigManager(this);
        this.accountStorage = new AccountStorage(this);
        this.playerStateBackup = new PlayerStateBackup(this);
        this.limboWorldManager = new LimboWorldManager(this, configManager);
        this.packetChatFilter = new PacketChatFilter(this);
        this.authManager = new AuthManager(
                this,
                configManager,
                accountStorage,
                playerStateBackup,
                limboWorldManager,
                packetChatFilter
        );

        this.accountStorage.load();
        this.limboWorldManager.initializeLimboWorld();

        registerListeners();
        registerCommands();

        // Handle reloads while players are already online.
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (playerStateBackup.hasBackup(player.getUniqueId())) {
                authManager.handleJoin(player);
            } else {
                authManager.markAuthenticated(player.getUniqueId());
            }
        }

        getLogger().info("MinxAuth v" + getPluginMeta().getVersion() + " enabled successfully.");
    }

    @Override
    public void onDisable() {
        if (authManager != null) {
            authManager.shutdown();
        }
        if (packetChatFilter != null) {
            packetChatFilter.detachAll();
        }
        if (accountStorage != null) {
            accountStorage.save();
        }
        getLogger().info("MinxAuth disabled cleanly.");
    }

    private void registerListeners() {
        PluginManager pluginManager = getServer().getPluginManager();
        pluginManager.registerEvents(new AuthConnectionListener(authManager, configManager), this);
        pluginManager.registerEvents(new AuthRestrictionListener(authManager, configManager, limboWorldManager), this);
    }

    private void registerCommands() {
        PluginCommand loginCmd = Objects.requireNonNull(getCommand("login"), "Command 'login' missing from plugin.yml");
        LoginCommand loginExecutor = new LoginCommand(authManager);
        loginCmd.setExecutor(loginExecutor);
        loginCmd.setTabCompleter((sender, command, alias, args) -> Collections.emptyList());

        PluginCommand registerCmd = Objects.requireNonNull(getCommand("register"), "Command 'register' missing from plugin.yml");
        RegisterCommand registerExecutor = new RegisterCommand(authManager);
        registerCmd.setExecutor(registerExecutor);
        registerCmd.setTabCompleter((sender, command, alias, args) -> Collections.emptyList());

        PluginCommand changePassCmd = Objects.requireNonNull(getCommand("changepassword"), "Command 'changepassword' missing from plugin.yml");
        ChangePasswordCommand changePassExecutor = new ChangePasswordCommand(authManager, configManager);
        changePassCmd.setExecutor(changePassExecutor);
        changePassCmd.setTabCompleter((sender, command, alias, args) -> Collections.emptyList());

        PluginCommand logoutCmd = Objects.requireNonNull(getCommand("logout"), "Command 'logout' missing from plugin.yml");
        LogoutCommand logoutExecutor = new LogoutCommand(authManager);
        logoutCmd.setExecutor(logoutExecutor);
        logoutCmd.setTabCompleter((sender, command, alias, args) -> Collections.emptyList());

        PluginCommand adminCmd = Objects.requireNonNull(getCommand("minxauth"), "Command 'minxauth' missing from plugin.yml");
        MinxAuthAdminCommand adminExecutor = new MinxAuthAdminCommand(this, configManager, accountStorage, authManager, limboWorldManager);
        adminCmd.setExecutor(adminExecutor);
        adminCmd.setTabCompleter(adminExecutor);
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public AccountStorage getAccountStorage() {
        return accountStorage;
    }

    public AuthManager getAuthManager() {
        return authManager;
    }
}
