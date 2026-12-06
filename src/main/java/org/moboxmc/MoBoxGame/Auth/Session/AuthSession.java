package org.moboxmc.MoBoxGame.Auth.Session;

/**
 * 单个玩家的内存认证会话。
 */
public final class AuthSession {
    private final long joinedAt;
    private volatile long authenticatedAt;
    private volatile long lastReminderAt;
    private volatile boolean expired;

    public AuthSession(long joinedAt) {
        this.joinedAt = joinedAt;
        this.lastReminderAt = 0L;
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

    public boolean isExpired() {
        return expired;
    }

    public void markExpired() {
        this.expired = true;
    }
}