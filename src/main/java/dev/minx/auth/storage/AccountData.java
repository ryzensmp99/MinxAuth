package dev.minx.auth.storage;

import java.util.UUID;

public final class AccountData {

    private final UUID uuid;
    private String username;
    private String salt;
    private String passwordHash;
    private final long registeredAt;
    private long lastLogin;
    private String lastIp;

    public AccountData(
            UUID uuid,
            String username,
            String salt,
            String passwordHash,
            long registeredAt,
            long lastLogin,
            String lastIp
    ) {
        this.uuid = uuid;
        this.username = username;
        this.salt = salt;
        this.passwordHash = passwordHash;
        this.registeredAt = registeredAt;
        this.lastLogin = lastLogin;
        this.lastIp = lastIp;
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getSalt() {
        return salt;
    }

    public void setSalt(String salt) {
        this.salt = salt;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public long getRegisteredAt() {
        return registeredAt;
    }

    public long getLastLogin() {
        return lastLogin;
    }

    public void setLastLogin(long lastLogin) {
        this.lastLogin = lastLogin;
    }

    public String getLastIp() {
        return lastIp;
    }

    public void setLastIp(String lastIp) {
        this.lastIp = lastIp;
    }
}
