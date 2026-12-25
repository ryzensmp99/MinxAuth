package com.minxforge.minxauth.managers;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SessionManager {

    private final Set<UUID> authenticatedPlayers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, AuthSession> pendingSessions = new ConcurrentHashMap<>();
    private final Set<UUID> internalTeleports = ConcurrentHashMap.newKeySet();

    public boolean isAuthenticated(UUID uuid) {
        return uuid != null && authenticatedPlayers.contains(uuid);
    }

    public void markAuthenticated(UUID uuid) {
        if (uuid != null) {
            authenticatedPlayers.add(uuid);
            pendingSessions.remove(uuid);
        }
    }

    public void markUnauthenticated(UUID uuid, AuthSession session) {
        if (uuid != null) {
            authenticatedPlayers.remove(uuid);
            if (session != null) {
                pendingSessions.put(uuid, session);
            }
        }
    }

    public AuthSession getPendingSession(UUID uuid) {
        return uuid == null ? null : pendingSessions.get(uuid);
    }

    public AuthSession removePendingSession(UUID uuid) {
        return uuid == null ? null : pendingSessions.remove(uuid);
    }

    public void clearPlayer(UUID uuid) {
        if (uuid == null) {
            return;
        }
        authenticatedPlayers.remove(uuid);
        pendingSessions.remove(uuid);
        internalTeleports.remove(uuid);
    }

    public void setAllowInternalTeleport(UUID uuid, boolean allow) {
        if (uuid == null) {
            return;
        }
        if (allow) {
            internalTeleports.add(uuid);
        } else {
            internalTeleports.remove(uuid);
        }
    }

    public boolean isInternalTeleportAllowed(UUID uuid) {
        return uuid != null && internalTeleports.contains(uuid);
    }

    public int getAuthenticatedCount() {
        return authenticatedPlayers.size();
    }

    public int getPendingCount() {
        return pendingSessions.size();
    }

    public Collection<AuthSession> getAllPendingSessions() {
        return Collections.unmodifiableList(new ArrayList<>(pendingSessions.values()));
    }
}
