package com.minxforge.minxauth.managers;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Location;
import org.bukkit.scheduler.BukkitTask;

import java.util.UUID;

public final class AuthSession {

    private final UUID playerId;
    private final Location returnLocation;
    private final int totalSeconds;

    private int remainingSeconds;
    private int failedAttempts;
    private BossBar bossBar;
    private BukkitTask timerTask;

    public AuthSession(UUID playerId, Location returnLocation, int totalSeconds) {
        this.playerId = playerId;
        this.returnLocation = returnLocation;
        this.totalSeconds = totalSeconds;
        this.remainingSeconds = totalSeconds;
        this.failedAttempts = 0;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public Location getReturnLocation() {
        return returnLocation;
    }

    public int getTotalSeconds() {
        return totalSeconds;
    }

    public int getRemainingSeconds() {
        return remainingSeconds;
    }

    public int decrementAndGetRemainingSeconds() {
        this.remainingSeconds = Math.max(0, this.remainingSeconds - 1);
        return this.remainingSeconds;
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }

    public int incrementAndGetFailedAttempts() {
        this.failedAttempts++;
        return this.failedAttempts;
    }

    public BossBar getBossBar() {
        return bossBar;
    }

    public void setBossBar(BossBar bossBar) {
        this.bossBar = bossBar;
    }

    public BukkitTask getTimerTask() {
        return timerTask;
    }

    public void setTimerTask(BukkitTask timerTask) {
        this.timerTask = timerTask;
    }

    public void cancelTask() {
        if (timerTask != null) {
            timerTask.cancel();
            timerTask = null;
        }
    }
}
