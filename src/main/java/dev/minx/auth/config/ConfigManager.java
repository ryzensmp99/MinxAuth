package dev.minx.auth.config;

import dev.minx.auth.MinxAuthPlugin;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.file.FileConfiguration;

public final class ConfigManager {

    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private final MinxAuthPlugin plugin;

    private int loginTimeoutSeconds;
    private int maxAttempts;
    private int minPasswordLength;
    private int maxPasswordLength;
    private boolean packetChatIsolation;

    private String limboWorldName;
    private long limboTime;

    private String prefix;
    private String returningTitle;
    private String returningSubtitle;
    private String newPlayerTitle;
    private String newPlayerSubtitle;
    private String wrongPasswordTitle;
    private String wrongPasswordSubtitle;
    private String successTitle;
    private String successSubtitle;
    private String bossBarTimer;
    private List<String> returningChatCard;
    private List<String> newPlayerChatCard;
    private String joinBroadcast;
    private String loginSuccess;
    private String registerSuccess;
    private String commandBlocked;
    private String kickTimeout;
    private String kickMaxAttempts;
    private String kickUnregistered;

    public ConfigManager(MinxAuthPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.reloadConfig();
        FileConfiguration cfg = plugin.getConfig();

        this.loginTimeoutSeconds = Math.max(10, cfg.getInt("settings.login-timeout-seconds", 90));
        this.maxAttempts = Math.max(1, cfg.getInt("settings.max-attempts", 5));
        this.minPasswordLength = Math.max(3, cfg.getInt("settings.min-password-length", 6));
        this.maxPasswordLength = Math.max(this.minPasswordLength, cfg.getInt("settings.max-password-length", 64));
        this.packetChatIsolation = cfg.getBoolean("settings.packet-chat-isolation", true);

        this.limboWorldName = cfg.getString("limbo.world-name", "minxauth_limbo");
        this.limboTime = cfg.getLong("limbo.time", 6000L);

        this.prefix = cfg.getString("messages.prefix",
                "<gradient:#d946ef:#a855f7><bold>MinxSMP</bold></gradient> <dark_gray>»</dark_gray> ");

        this.returningTitle = cfg.getString("messages.titles.returning.title",
                "<gradient:#d946ef:#e879f9><bold>WELCOME BACK</bold></gradient>");
        this.returningSubtitle = cfg.getString("messages.titles.returning.subtitle",
                "<gray>Sign in with <white>/login <password></white></gray>");

        this.newPlayerTitle = cfg.getString("messages.titles.new-player.title",
                "<gradient:#38bdf8:#818cf8><bold>WELCOME</bold></gradient>");
        this.newPlayerSubtitle = cfg.getString("messages.titles.new-player.subtitle",
                "<gray>Register with <white>/register <password> <confirm></white></gray>");

        this.wrongPasswordTitle = cfg.getString("messages.titles.wrong-password.title",
                "<red><bold>INCORRECT PASSWORD</bold></red>");
        this.wrongPasswordSubtitle = cfg.getString("messages.titles.wrong-password.subtitle",
                "<gray>Attempt <red><attempt></red>/<white><max></white> — Try again</gray>");

        this.successTitle = cfg.getString("messages.titles.success.title",
                "<green><bold>SUCCESS!</bold></green>");
        this.successSubtitle = cfg.getString("messages.titles.success.subtitle",
                "<gray>Joining <gradient:#d946ef:#a855f7><bold>MinxSMP</bold></gradient>...</gray>");

        this.bossBarTimer = cfg.getString("messages.bossbar.timer",
                "<gradient:#d946ef:#a855f7><bold>MinxSMP</bold></gradient> <dark_gray>»</dark_gray> <gray>You have <red><bold><seconds></bold></red> seconds left to log in</gray>");

        List<String> loadedReturning = cfg.getStringList("messages.chat-card.returning");
        if (loadedReturning.isEmpty()) {
            loadedReturning = new ArrayList<>();
            loadedReturning.add("");
            loadedReturning.add("<dark_purple>▍</dark_purple> <gradient:#d946ef:#e879f9><bold>WELCOME BACK</bold></gradient>");
            loadedReturning.add("<dark_purple>▍</dark_purple> <gray>Sign in to continue your adventure:</gray>");
            loadedReturning.add("<dark_purple>▍</dark_purple> <white>/login <password></white>");
            loadedReturning.add("");
        }
        this.returningChatCard = Collections.unmodifiableList(new ArrayList<>(loadedReturning));

        List<String> loadedNew = cfg.getStringList("messages.chat-card.new-player");
        if (loadedNew.isEmpty()) {
            loadedNew = new ArrayList<>();
            loadedNew.add("");
            loadedNew.add("<aqua>▍</aqua> <gradient:#38bdf8:#818cf8><bold>WELCOME</bold></gradient>");
            loadedNew.add("<aqua>▍</aqua> <gray>Create an account to begin your adventure:</gray>");
            loadedNew.add("<aqua>▍</aqua> <white>/register <password> <confirm></white>");
            loadedNew.add("");
        }
        this.newPlayerChatCard = Collections.unmodifiableList(new ArrayList<>(loadedNew));

        this.joinBroadcast = cfg.getString("messages.join-broadcast",
                "<dark_gray>[<green>+</green>]</dark_gray> <white><player></white> <gray>joined the server</gray>");
        this.loginSuccess = cfg.getString("messages.login-success",
                "<green>Welcome back! You have been authenticated.</green>");
        this.registerSuccess = cfg.getString("messages.register-success",
                "<green>Account created! Welcome to <gradient:#d946ef:#a855f7><bold>MinxSMP</bold></gradient>.</green>");
        this.commandBlocked = cfg.getString("messages.command-blocked",
                "<red>Please authenticate first using <white>/login <password></white> or <white>/register <password> <confirm></white>.</red>");

        this.kickTimeout = cfg.getString("messages.kick.timeout",
                "<gradient:#d946ef:#a855f7><bold>MinxSMP</bold></gradient>\n\n<red><bold>AUTHENTICATION TIMED OUT</bold></red>\n<gray>You did not log in within <white><seconds></white> seconds.</gray>\n<gray>Please reconnect and try again.</gray>");
        this.kickMaxAttempts = cfg.getString("messages.kick.max-attempts",
                "<gradient:#d946ef:#a855f7><bold>MinxSMP</bold></gradient>\n\n<red><bold>TOO MANY FAILED ATTEMPTS</bold></red>\n<gray>You entered an incorrect password <white><max></white> times.</gray>\n<gray>Please reconnect and try again.</gray>");
        this.kickUnregistered = cfg.getString("messages.kick.unregistered",
                "<gradient:#d946ef:#a855f7><bold>MinxSMP</bold></gradient>\n\n<yellow><bold>ACCOUNT RESET</bold></yellow>\n<gray>Your account was unregistered by an administrator.</gray>\n<gray>Please reconnect to register a new password.</gray>");
    }

    public Component parse(String raw, TagResolver... resolvers) {
        if (raw == null || raw.isEmpty()) {
            return Component.empty();
        }
        TagResolver combined = TagResolver.resolver(
                TagResolver.resolver(resolvers),
                Placeholder.unparsed("password", "<password>"),
                Placeholder.unparsed("confirm", "<confirm>")
        );
        return MINI.deserialize(raw, combined);
    }

    public Component prefixed(String raw, TagResolver... resolvers) {
        return MINI.deserialize(prefix).append(parse(raw, resolvers));
    }

    public int getLoginTimeoutSeconds() {
        return loginTimeoutSeconds;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public int getMinPasswordLength() {
        return minPasswordLength;
    }

    public int getMaxPasswordLength() {
        return maxPasswordLength;
    }

    public boolean isPacketChatIsolation() {
        return packetChatIsolation;
    }

    public String getLimboWorldName() {
        return limboWorldName;
    }

    public long getLimboTime() {
        return limboTime;
    }

    public String getPrefix() {
        return prefix;
    }

    public String getReturningTitle() {
        return returningTitle;
    }

    public String getReturningSubtitle() {
        return returningSubtitle;
    }

    public String getNewPlayerTitle() {
        return newPlayerTitle;
    }

    public String getNewPlayerSubtitle() {
        return newPlayerSubtitle;
    }

    public String getWrongPasswordTitle() {
        return wrongPasswordTitle;
    }

    public String getWrongPasswordSubtitle() {
        return wrongPasswordSubtitle;
    }

    public String getSuccessTitle() {
        return successTitle;
    }

    public String getSuccessSubtitle() {
        return successSubtitle;
    }

    public String getBossBarTimer() {
        return bossBarTimer;
    }

    public List<String> getReturningChatCard() {
        return returningChatCard;
    }

    public List<String> getNewPlayerChatCard() {
        return newPlayerChatCard;
    }

    public String getJoinBroadcast() {
        return joinBroadcast;
    }

    public String getLoginSuccess() {
        return loginSuccess;
    }

    public String getRegisterSuccess() {
        return registerSuccess;
    }

    public String getCommandBlocked() {
        return commandBlocked;
    }

    public String getKickTimeout() {
        return kickTimeout;
    }

    public String getKickMaxAttempts() {
        return kickMaxAttempts;
    }

    public String getKickUnregistered() {
        return kickUnregistered;
    }
}
