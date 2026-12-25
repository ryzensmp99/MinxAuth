package com.minxforge.minxauth.storage;

import com.minxforge.minxauth.MinxAuthPlugin;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SqliteStorage implements StorageProvider {

    private final MinxAuthPlugin plugin;
    private final String fileName;
    private final Map<UUID, UserRecord> usersById = new ConcurrentHashMap<>();
    private final Map<String, UUID> idByName = new ConcurrentHashMap<>();

    private Connection connection;

    public SqliteStorage(MinxAuthPlugin plugin, String fileName) {
        this.plugin = plugin;
        this.fileName = (fileName == null || fileName.isBlank()) ? "users.db" : fileName;
    }

    public boolean isDriverAvailable() {
        try {
            Class.forName("org.sqlite.JDBC");
            return true;
        } catch (ClassNotFoundException ex) {
            return false;
        }
    }

    @Override
    public String getStorageType() {
        return "SQLite (" + fileName + ")";
    }

    @Override
    public synchronized void initialize() {
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            plugin.getLogger().warning("Could not create plugin data directory: " + plugin.getDataFolder());
        }

        File dbFile = new File(plugin.getDataFolder(), fileName);
        String url = "jdbc:sqlite:" + dbFile.getAbsolutePath();

        try {
            this.connection = DriverManager.getConnection(url);
            try (Statement stmt = connection.createStatement()) {
                stmt.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS users (
                            uuid TEXT PRIMARY KEY,
                            username TEXT NOT NULL,
                            password_hash TEXT NOT NULL,
                            last_ip TEXT,
                            last_logout INTEGER NOT NULL DEFAULT 0,
                            registered_at INTEGER NOT NULL DEFAULT 0,
                            last_world TEXT,
                            last_x REAL NOT NULL DEFAULT 0,
                            last_y REAL NOT NULL DEFAULT 0,
                            last_z REAL NOT NULL DEFAULT 0,
                            last_yaw REAL NOT NULL DEFAULT 0,
                            last_pitch REAL NOT NULL DEFAULT 0,
                            has_last_location INTEGER NOT NULL DEFAULT 0
                        )
                        """);
            }
            reload();
        } catch (SQLException ex) {
            plugin.getLogger().severe("Failed to initialize SQLite storage: " + ex.getMessage());
        }
    }

    @Override
    public synchronized void reload() {
        usersById.clear();
        idByName.clear();

        if (connection == null) {
            return;
        }

        String sql = "SELECT uuid, username, password_hash, last_ip, last_logout, registered_at, " +
                "last_world, last_x, last_y, last_z, last_yaw, last_pitch, has_last_location FROM users";

        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                UUID uuid = UUID.fromString(rs.getString("uuid"));
                String username = rs.getString("username");
                String passwordHash = rs.getString("password_hash");
                long registeredAt = rs.getLong("registered_at");

                UserRecord record = new UserRecord(uuid, username, passwordHash, registeredAt);
                record.setLastIp(rs.getString("last_ip"));
                record.setLastLogout(rs.getLong("last_logout"));
                record.setRawLocation(
                        rs.getString("last_world"),
                        rs.getDouble("last_x"),
                        rs.getDouble("last_y"),
                        rs.getDouble("last_z"),
                        rs.getFloat("last_yaw"),
                        rs.getFloat("last_pitch"),
                        rs.getInt("has_last_location") == 1
                );

                usersById.put(uuid, record);
                if (username != null && !username.isEmpty()) {
                    idByName.put(username.toLowerCase(Locale.ROOT), uuid);
                }
            }
        } catch (SQLException | IllegalArgumentException ex) {
            plugin.getLogger().severe("Failed to load users from SQLite: " + ex.getMessage());
        }
    }

    @Override
    public synchronized void saveUser(UserRecord record) {
        if (record == null || connection == null) {
            return;
        }

        UserRecord previous = usersById.put(record.getUuid(), record);
        if (previous != null && previous.getUsername() != null && !previous.getUsername().isEmpty()) {
            idByName.remove(previous.getUsername().toLowerCase(Locale.ROOT), record.getUuid());
        }
        if (record.getUsername() != null && !record.getUsername().isEmpty()) {
            idByName.put(record.getUsername().toLowerCase(Locale.ROOT), record.getUuid());
        }

        String sql = """
                INSERT INTO users (
                    uuid, username, password_hash, last_ip, last_logout, registered_at,
                    last_world, last_x, last_y, last_z, last_yaw, last_pitch, has_last_location
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(uuid) DO UPDATE SET
                    username = excluded.username,
                    password_hash = excluded.password_hash,
                    last_ip = excluded.last_ip,
                    last_logout = excluded.last_logout,
                    registered_at = excluded.registered_at,
                    last_world = excluded.last_world,
                    last_x = excluded.last_x,
                    last_y = excluded.last_y,
                    last_z = excluded.last_z,
                    last_yaw = excluded.last_yaw,
                    last_pitch = excluded.last_pitch,
                    has_last_location = excluded.has_last_location
                """;

        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, record.getUuid().toString());
            ps.setString(2, record.getUsername());
            ps.setString(3, record.getPasswordHash());
            ps.setString(4, record.getLastIp());
            ps.setLong(5, record.getLastLogout());
            ps.setLong(6, record.getRegisteredAt());
            ps.setString(7, record.getLastWorld());
            ps.setDouble(8, record.getLastX());
            ps.setDouble(9, record.getLastY());
            ps.setDouble(10, record.getLastZ());
            ps.setFloat(11, record.getLastYaw());
            ps.setFloat(12, record.getLastPitch());
            ps.setInt(13, record.hasLastLocation() ? 1 : 0);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().severe("Failed to save user " + record.getUsername() + " to SQLite: " + ex.getMessage());
        }
    }

    @Override
    public synchronized void deleteUser(UUID uuid) {
        if (uuid == null || connection == null) {
            return;
        }

        UserRecord removed = usersById.remove(uuid);
        if (removed != null && removed.getUsername() != null && !removed.getUsername().isEmpty()) {
            idByName.remove(removed.getUsername().toLowerCase(Locale.ROOT), uuid);
        }

        try (PreparedStatement ps = connection.prepareStatement("DELETE FROM users WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().severe("Failed to delete user " + uuid + " from SQLite: " + ex.getMessage());
        }
    }

    @Override
    public UserRecord getUser(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        return usersById.get(uuid);
    }

    @Override
    public UserRecord getUserByName(String username) {
        if (username == null || username.isEmpty()) {
            return null;
        }
        UUID uuid = idByName.get(username.toLowerCase(Locale.ROOT));
        return uuid == null ? null : usersById.get(uuid);
    }

    @Override
    public Collection<UserRecord> getAllUsers() {
        return Collections.unmodifiableList(new ArrayList<>(usersById.values()));
    }

    @Override
    public int getUserCount() {
        return usersById.size();
    }

    @Override
    public synchronized void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ex) {
                plugin.getLogger().warning("Error closing SQLite connection: " + ex.getMessage());
            }
        }
    }
}
