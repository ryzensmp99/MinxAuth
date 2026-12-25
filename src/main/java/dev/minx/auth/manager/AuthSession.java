package dev.minx.auth.manager;

import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.scheduler.BukkitTask;

public final class AuthSession {

    private final UUID playerId;
    private final int totalSeconds;
    private int remainingSeconds;
    private int failedAttempts;
    private BossBar bossBar;
    private BukkitTask timerTask;
    private boolean completing;

    public AuthSession(UUID playerId, int totalSeconds, BossBar bossBar) {
        this.playerId = playerId;
        this.totalSeconds = totalSeconds;
        this.remainingSeconds = totalSeconds;
        this.failedAttempts = 0;
        this.bossBar = bossBar;
        this.completing = false;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public int getTotalSeconds() {
        return totalSeconds;
    }

    public int getRemainingSeconds() {
        return remainingSeconds;
    }

    public void decrementSecond() {
        if (remainingSeconds > 0) {
            remainingSeconds--;
        }
    }

    public int incrementFailedAttempts() {
        failedAttempts++;
        return failedAttempts;
    }

    public int getFailedAttempts() {
        return failedAttempts;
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

    public boolean isCompleting() {
        return completing;
    }

    public void setCompleting(boolean completing) {
        this.completing = completing;
    }

    public void cancelTask() {
        if (timerTask != null) {
            timerTask.cancel();
            timerTask = null;
        }
    }
}
