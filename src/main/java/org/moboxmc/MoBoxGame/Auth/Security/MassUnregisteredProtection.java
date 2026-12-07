package org.moboxmc.MoBoxGame.Auth.Security;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 短时间大量未注册玩家涌入保护。
 *
 * 统计窗口内唯一玩家 UUID；保护期间暂停自动大厅路由，但不影响认证和注册。
 */
public final class MassUnregisteredProtection {
    public static final class Status {
        private final boolean active;
        private final boolean manual;
        private final int unregisteredCount;
        private final long remainingMillis;

        private Status(boolean active, boolean manual, int unregisteredCount, long remainingMillis) {
            this.active = active;
            this.manual = manual;
            this.unregisteredCount = unregisteredCount;
            this.remainingMillis = remainingMillis;
        }

        public boolean isActive() {
            return active;
        }

        public boolean isManual() {
            return manual;
        }

        public int getUnregisteredCount() {
            return unregisteredCount;
        }

        public long getRemainingMillis() {
            return remainingMillis;
        }
    }

    private final boolean enabled;
    private final int triggerCount;
    private final long windowMillis;
    private final long cooldownMillis;
    private final Map<UUID,Long> unregisteredAt;

    private boolean active;
    private boolean manualActive;
    private long activeUntil;

    public MassUnregisteredProtection(boolean enabled, int triggerCount,
                                      long windowSeconds, long cooldownSeconds) {
        if (triggerCount < 2 || windowSeconds < 1L || cooldownSeconds < 1L) {
            throw new IllegalArgumentException("未注册涌入保护参数不合法");
        }
        this.enabled = enabled;
        this.triggerCount = triggerCount;
        this.windowMillis = windowSeconds * 1000L;
        this.cooldownMillis = cooldownSeconds * 1000L;
        this.unregisteredAt = new HashMap<UUID,Long>();
    }

    /**
     * 记录一个确认未注册的玩家。
     *
     * @return 本次记录是否刚刚触发保护
     */
    public synchronized boolean recordUnregistered(UUID playerId, long now) {
        if (!enabled || playerId == null) {
            return false;
        }
        prune(now);
        if (!unregisteredAt.containsKey(playerId)) {
            unregisteredAt.put(playerId,now);
        }
        if (!active && !manualActive && unregisteredAt.size() >= triggerCount) {
            active = true;
            activeUntil = now + cooldownMillis;
            return true;
        }
        return false;
    }

    public synchronized void clear(UUID playerId) {
        if (playerId != null) {
            unregisteredAt.remove(playerId);
        }
    }

    public synchronized boolean isActive(long now) {
        if (manualActive) {
            return true;
        }
        if (!enabled || !active) {
            return false;
        }
        prune(now);
        if (now >= activeUntil && unregisteredAt.size() < triggerCount) {
            active = false;
            activeUntil = 0L;
            return false;
        }
        return true;
    }

    public synchronized void manualOn(long now) {
        manualActive = true;
        active = true;
        activeUntil = now + cooldownMillis;
    }

    public synchronized void manualOff() {
        manualActive = false;
        active = false;
        activeUntil = 0L;
        unregisteredAt.clear();
    }

    public synchronized void clearAll() {
        manualOff();
    }

    public synchronized Status status(long now) {
        prune(now);
        boolean current = isActive(now);
        long remaining = activeUntil <= now ? 0L : activeUntil - now;
        return new Status(current,manualActive,unregisteredAt.size(),remaining);
    }

    public int getTriggerCount() {
        return triggerCount;
    }

    public long getWindowSeconds() {
        return windowMillis / 1000L;
    }

    public long getCooldownSeconds() {
        return cooldownMillis / 1000L;
    }

    private void prune(long now) {
        long cutoff = now - windowMillis;
        Iterator<Map.Entry<UUID,Long>> iterator = unregisteredAt.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getValue().longValue() < cutoff) {
                iterator.remove();
            }
        }
    }
}