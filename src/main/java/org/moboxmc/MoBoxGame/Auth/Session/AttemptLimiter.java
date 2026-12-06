package org.moboxmc.MoBoxGame.Auth.Session;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 登录和注册命令的轻量冷却与并发保护。
 *
 * 这里的限制只防快速连点；数据库失败次数负责防暴力破解。
 */
public final class AttemptLimiter {
    public enum Status {
        STARTED,
        BUSY,
        COOLDOWN
    }

    public static class Result {
        private final Status status;
        private final long remainingMillis;

        private Result(Status status, long remainingMillis) {
            this.status = status;
            this.remainingMillis = remainingMillis;
        }

        public Status getStatus() {
            return status;
        }

        public long getRemainingMillis() {
            return remainingMillis;
        }
    }

    private final Set<UUID> inFlight = new HashSet<UUID>();
    private final Map<UUID,Long> nextAllowedAt = new HashMap<UUID,Long>();

    public synchronized Result tryStart(UUID playerId, long cooldownMillis, long now) {
        if (playerId == null) {
            return new Result(Status.BUSY,0L);
        }
        if (inFlight.contains(playerId)) {
            return new Result(Status.BUSY,0L);
        }
        Long next = nextAllowedAt.get(playerId);
        if (next != null && next.longValue() > now) {
            return new Result(Status.COOLDOWN,next.longValue() - now);
        }
        inFlight.add(playerId);
        nextAllowedAt.put(playerId,now + Math.max(0L,cooldownMillis));
        return new Result(Status.STARTED,0L);
    }

    public synchronized void finish(UUID playerId) {
        if (playerId != null) {
            inFlight.remove(playerId);
        }
    }

    public synchronized void remove(UUID playerId) {
        if (playerId != null) {
            inFlight.remove(playerId);
            nextAllowedAt.remove(playerId);
        }
    }

    public synchronized void resetCooldown(UUID playerId) {
        if (playerId != null) {
            nextAllowedAt.remove(playerId);
        }
    }

    public synchronized void clear() {
        inFlight.clear();
        nextAllowedAt.clear();
    }
}