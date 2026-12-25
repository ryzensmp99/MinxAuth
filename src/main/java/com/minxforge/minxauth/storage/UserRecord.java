package com.minxforge.minxauth.storage;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.UUID;

public final class UserRecord {

    private final UUID uuid;
    private String username;
    private String passwordHash;
    private String lastIp;
    private long lastLogout;
    private long registeredAt;

    private String lastWorld;
    private double lastX;
    private double lastY;
    private double lastZ;
    private float lastYaw;
    private float lastPitch;
    private boolean hasLastLocation;

    public UserRecord(UUID uuid, String username, String passwordHash, long registeredAt) {
        this.uuid = uuid;
        this.username = username;
        this.passwordHash = passwordHash;
        this.registeredAt = registeredAt;
        this.lastLogout = 0L;
        this.hasLastLocation = false;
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

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getLastIp() {
        return lastIp;
    }

    public void setLastIp(String lastIp) {
        this.lastIp = lastIp;
    }

    public long getLastLogout() {
        return lastLogout;
    }

    public void setLastLogout(long lastLogout) {
        this.lastLogout = lastLogout;
    }

    public long getRegisteredAt() {
        return registeredAt;
    }

    public void setRegisteredAt(long registeredAt) {
        this.registeredAt = registeredAt;
    }

    public String getLastWorld() {
        return lastWorld;
    }

    public double getLastX() {
        return lastX;
    }

    public double getLastY() {
        return lastY;
    }

    public double getLastZ() {
        return lastZ;
    }

    public float getLastYaw() {
        return lastYaw;
    }

    public float getLastPitch() {
        return lastPitch;
    }

    public boolean hasLastLocation() {
        return hasLastLocation;
    }

    public void setLastLocation(Location location) {
        if (location == null || location.getWorld() == null) {
            this.hasLastLocation = false;
            this.lastWorld = null;
            return;
        }
        this.lastWorld = location.getWorld().getName();
        this.lastX = location.getX();
        this.lastY = location.getY();
        this.lastZ = location.getZ();
        this.lastYaw = location.getYaw();
        this.lastPitch = location.getPitch();
        this.hasLastLocation = true;
    }

    public void setRawLocation(String world, double x, double y, double z, float yaw, float pitch, boolean hasLocation) {
        this.lastWorld = world;
        this.lastX = x;
        this.lastY = y;
        this.lastZ = z;
        this.lastYaw = yaw;
        this.lastPitch = pitch;
        this.hasLastLocation = hasLocation && world != null && !world.isEmpty();
    }

    public Location resolveLastLocation(String excludedWorldName) {
        if (!hasLastLocation || lastWorld == null || lastWorld.equalsIgnoreCase(excludedWorldName)) {
            return null;
        }
        World world = Bukkit.getWorld(lastWorld);
        if (world == null) {
            return null;
        }
        return new Location(world, lastX, lastY, lastZ, lastYaw, lastPitch);
    }
}
