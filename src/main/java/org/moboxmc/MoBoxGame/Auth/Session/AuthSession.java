package org.moboxmc.MoBoxGame.Auth.Session;

/**
 * 单个玩家的内存认证会话。
 */
public final class AuthSession {
    public enum RegistrationState {
        UNKNOWN,
        CHECKING,
        REGISTERED,
        UNREGISTERED,
        UNAVAILABLE
    }

    private volatile long joinedAt;
    private volatile long authenticatedAt;
    private volatile long lastReminderAt;
    private volatile long lastLobbyRetryAt;
    private volatile boolean expired;
    private volatile RegistrationState registrationState;

    public AuthSession(long joinedAt) {
        this.joinedAt = joinedAt;
        this.lastReminderAt = 0L;
        this.registrationState = RegistrationState.UNKNOWN;
    }

    public long getJoinedAt() {
        return joinedAt;
    }

    public long getAuthenticatedAt() {
        return authenticatedAt;
    }

    public boolean isAuthenticated() {
        return authenticatedAt > 0L;
    }

    public void markAuthenticated(long now) {
        this.authenticatedAt = now;
    }

    public long getLastReminderAt() {
        return lastReminderAt;
    }

    public void markReminder(long now) {
        this.lastReminderAt = now;
    }

    public long getLastLobbyRetryAt() {
        return lastLobbyRetryAt;
    }

    public void markLobbyRetry(long now) {
        this.lastLobbyRetryAt = now;
    }

    public boolean isExpired() {
        return expired;
    }

    public void markExpired() {
        this.expired = true;
    }

    public synchronized boolean beginRegistrationCheck() {
        if (registrationState != RegistrationState.UNKNOWN) {
            return false;
        }
        registrationState = RegistrationState.CHECKING;
        return true;
    }

    public synchronized boolean finishRegistrationCheck(RegistrationState state) {
        if (registrationState != RegistrationState.CHECKING || !isKnownState(state)) {
            return false;
        }
        registrationState = state;
        return true;
    }

    public synchronized void setRegistrationState(RegistrationState state) {
        if (isKnownState(state)) {
            registrationState = state;
        }
    }

    public RegistrationState getRegistrationState() {
        return registrationState;
    }

    public synchronized void resetAuthentication(long now) {
        this.joinedAt = now;
        this.authenticatedAt = 0L;
        this.lastReminderAt = 0L;
        this.lastLobbyRetryAt = 0L;
        this.expired = false;
    }

    private boolean isKnownState(RegistrationState state) {
        return state == RegistrationState.REGISTERED
                || state == RegistrationState.UNREGISTERED
                || state == RegistrationState.UNAVAILABLE;
    }
}