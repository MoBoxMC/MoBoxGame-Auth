package org.moboxmc.MoBoxGame.Auth.Model;

/**
 * 认证账号只读视图。
 *
 * passwordHash 仅供认证服务校验，不得发送给玩家或写入日志。
 */
public final class Account {
    private final long id;
    private final String uuid;
    private final String username;
    private final String passwordHash;
    private final int failedAttempts;
    private final long lockedUntil;
    private final long lastLoginAt;

    public Account(long id, String uuid, String username, String passwordHash,
                   int failedAttempts, long lockedUntil, long lastLoginAt) {
        this.id = id;
        this.uuid = uuid;
        this.username = username;
        this.passwordHash = passwordHash;
        this.failedAttempts = failedAttempts;
        this.lockedUntil = lockedUntil;
        this.lastLoginAt = lastLoginAt;
    }

    public long getId() {
        return id;
    }

    public String getUuid() {
        return uuid;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }

    public long getLockedUntil() {
        return lockedUntil;
    }

    public long getLastLoginAt() {
        return lastLoginAt;
    }

    public boolean isLocked(long now) {
        return lockedUntil > now;
    }
}