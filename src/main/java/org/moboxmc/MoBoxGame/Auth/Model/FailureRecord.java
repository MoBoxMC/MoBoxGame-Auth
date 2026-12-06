package org.moboxmc.MoBoxGame.Auth.Model;

/**
 * 一次登录失败后的数据库状态。
 */
public final class FailureRecord {
    private final int failedAttempts;
    private final long lockedUntil;

    public FailureRecord(int failedAttempts, long lockedUntil) {
        this.failedAttempts = failedAttempts;
        this.lockedUntil = lockedUntil;
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }

    public long getLockedUntil() {
        return lockedUntil;
    }
}