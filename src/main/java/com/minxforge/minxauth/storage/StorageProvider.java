package com.minxforge.minxauth.storage;

import java.util.Collection;
import java.util.UUID;

public interface StorageProvider {

    String getStorageType();

    void initialize();

    void reload();

    void saveUser(UserRecord record);

    void deleteUser(UUID uuid);

    UserRecord getUser(UUID uuid);

    UserRecord getUserByName(String username);

    Collection<UserRecord> getAllUsers();

    int getUserCount();

    void close();
}
