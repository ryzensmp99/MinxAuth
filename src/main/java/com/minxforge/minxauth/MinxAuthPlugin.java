package com.minxforge.minxauth;

import com.minxforge.minxauth.commands.AdminCommand;
import com.minxforge.minxauth.commands.ChangePasswordCommand;
import com.minxforge.minxauth.commands.LoginCommand;
import com.minxforge.minxauth.commands.LogoutCommand;
import com.minxforge.minxauth.commands.RegisterCommand;
import com.minxforge.minxauth.config.ConfigManager;
import com.minxforge.minxauth.config.MessagesManager;
import com.minxforge.minxauth.listeners.ConnectionListener;
import com.minxforge.minxauth.listeners.LimboRestrictionListener;
import com.minxforge.minxauth.managers.AuthManager;
import com.minxforge.minxauth.managers.SessionManager;
import com.minxforge.minxauth.storage.SqliteStorage;
import com.minxforge.minxauth.storage.StorageProvider;
import com.minxforge.minxauth.storage.YamlStorage;
import com.minxforge.minxauth.world.LimboWorldManager;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class MinxAuthPlugin extends JavaPlugin {

    private ConfigManager configManager;
    private MessagesManager messagesManager;
    private StorageProvider storageProvider;
    private LimboWorldManager limboWorldManager;
    private SessionManager sessionManager;
    private AuthManager authManager;

    @Override
    public void onEnable() {
        this.configManager = new ConfigManager(this);
        this.configManager.load();

        this.messagesManager = new MessagesManager(this);
        this.messagesManager.load();

        this.storageProvider = initStorage();
        this.storageProvider.initialize();

        this.limboWorldManager = new LimboWorldManager(this, configManager);
        this.limboWorldManager.initialize();

        this.sessionManager = new SessionManager();
        this.authManager = new AuthManager(
                this,
                configManager,
                messagesManager,
                storageProvider,
                limboWorldManager,
                sessionManager
        );

        registerListeners();
        registerCommands();

        getLogger().info("MinxAuth v" + getPluginMeta().getVersion() + " enabled using " + storageProvider.getStorageType() + " storage.");
    }

    @Override
    public void onDisable() {
        if (authManager != null) {
            authManager.handleDisable();
        }
        if (storageProvider != null) {
            storageProvider.close();
        }
        getLogger().info("MinxAuth has been disabled cleanly.");
    }

    private StorageProvider initStorage() {
        String requested = configManager.getStorageType();
        if ("sqlite".equalsIgnoreCase(requested)) {
            SqliteStorage sqlite = new SqliteStorage(this, configManager.getSqliteFileName());
            if (sqlite.isDriverAvailable()) {
                return sqlite;
            }
            getLogger().warning("SQLite JDBC driver was not found; falling back to YAML storage (users.yml).");
        }
        return new YamlStorage(this, configManager.getYamlFileName());
    }

    private void registerListeners() {
        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new ConnectionListener(configManager, messagesManager, authManager, sessionManager), this);
        pm.registerEvents(new LimboRestrictionListener(sessionManager, messagesManager), this);
    }

    private void registerCommands() {
        PluginCommand registerCmd = getCommand("register");
        if (registerCmd != null) {
            registerCmd.setExecutor(new RegisterCommand(authManager, messagesManager));
        }

        PluginCommand loginCmd = getCommand("login");
        if (loginCmd != null) {
            loginCmd.setExecutor(new LoginCommand(authManager, messagesManager));
        }

        PluginCommand changePasswordCmd = getCommand("changepassword");
        if (changePasswordCmd != null) {
            changePasswordCmd.setExecutor(new ChangePasswordCommand(authManager, messagesManager));
        }

        PluginCommand logoutCmd = getCommand("logout");
        if (logoutCmd != null) {
            logoutCmd.setExecutor(new LogoutCommand(authManager, messagesManager));
        }

        PluginCommand adminCmd = getCommand("minxauth");
        if (adminCmd != null) {
            AdminCommand executor = new AdminCommand(this, configManager, messagesManager, storageProvider, authManager, sessionManager, limboWorldManager);
            adminCmd.setExecutor(executor);
            adminCmd.setTabCompleter(executor);
        }
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public MessagesManager getMessagesManager() {
        return messagesManager;
    }

    public StorageProvider getStorageProvider() {
        return storageProvider;
    }

    public LimboWorldManager getLimboWorldManager() {
        return limboWorldManager;
    }

    public SessionManager getSessionManager() {
        return sessionManager;
    }

    public AuthManager getAuthManager() {
        return authManager;
    }
}
