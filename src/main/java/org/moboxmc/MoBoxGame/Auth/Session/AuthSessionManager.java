package org.moboxmc.MoBoxGame.Auth.Session;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bungee 内存登录会话管理器。
 *
 * 设计上不持久化，代理重启后所有玩家都需要重新认证。
 */
public final class AuthSessionManager {
    private final Map<UUID,AuthSession> sessions = new ConcurrentHashMap<UUID,AuthSession>();

    public AuthSession start(UUID playerId, long now) {
        if (playerId == null) {
            return null;
        }
        AuthSession session = new AuthSession(now);
        sessions.put(playerId,session);
        return session;
    }

    public AuthSession getOrStart(UUID playerId, long now) {
        if (playerId == null) {
            return null;
        }
        AuthSession existing = sessions.get(playerId);
        if (existing != null) {
            return existing;
        }
        AuthSession created = new AuthSession(now);
        AuthSession previous = sessions.putIfAbsent(playerId,created);
        return previous == null ? created : previous;
    }

    public AuthSession get(UUID playerId) {
        return playerId == null ? null : sessions.get(playerId);
    }

    public boolean isAuthenticated(UUID playerId) {
        AuthSession session = get(playerId);
        return session != null && session.isAuthenticated();
    }

    public boolean markAuthenticated(UUID playerId, long now) {
        AuthSession session = getOrStart(playerId,now);
        if (session == null) {
            return false;
        }
        session.markAuthenticated(now);
        return true;
    }

    public boolean beginRegistrationCheck(UUID playerId) {
        AuthSession session = get(playerId);
        return session != null && session.beginRegistrationCheck();
    }

    public boolean finishRegistrationCheck(UUID playerId, AuthSession.RegistrationState state) {
        AuthSession session = get(playerId);
        return session != null && session.finishRegistrationCheck(state);
    }

    public void setRegistrationState(UUID playerId, AuthSession.RegistrationState state) {
        AuthSession session = get(playerId);
        if (session != null) {
            session.setRegistrationState(state);
        }
    }

    public void markLobbyRetry(UUID playerId, long now) {
        AuthSession session = get(playerId);
        if (session != null) {
            session.markLobbyRetry(now);
        }
    }

    public void resetAuthentication(UUID playerId, long now) {
        AuthSession session = getOrStart(playerId,now);
        if (session != null) {
            session.resetAuthentication(now);
        }
    }

    public void remove(UUID playerId) {
        if (playerId != null) {
            sessions.remove(playerId);
        }
    }

    public void clear() {
        sessions.clear();
    }
}