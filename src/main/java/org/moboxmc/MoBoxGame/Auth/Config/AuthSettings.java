package org.moboxmc.MoBoxGame.Auth.Config;

import org.moboxmc.MoBoxGame.Lib.Config.Config;
import org.moboxmc.MoBoxGame.Lib.Config.ConfigException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Auth 主配置的不可变快照。
 *
 * 每次重载创建新实例，命令和异步任务使用自己捕获的快照，避免运行中配置被拆开读取。
 */
public final class AuthSettings {
    public static final int CURRENT_CONFIG_VERSION = 1;

    public enum LobbySelection {
        LEAST_PLAYERS,
        FIRST_AVAILABLE
    }

    public enum LobbyRouteMode {
        AUTO,
        PROXY,
        LOCAL_FALLBACK
    }

    private final int configVersion;
    private final String serverId;
    private final String authStateChannel;
    private final UsernamePolicy usernamePolicy;
    private final PasswordPolicy passwordPolicy;
    private final int pbkdf2Iterations;
    private final int pbkdf2SaltBytes;
    private final int pbkdf2KeyLengthBits;
    private final int maxFailedAttempts;
    private final long lockSeconds;
    private final long loginCooldownMillis;
    private final long registerCooldownMillis;
    private final long sessionTimeoutSeconds;
    private final long reminderSeconds;
    private final boolean kickOnTimeout;
    private final long lobbyRetrySeconds;
    private final boolean massUnregisteredProtectionEnabled;
    private final int massUnregisteredTriggerCount;
    private final long massUnregisteredWindowSeconds;
    private final long massUnregisteredCooldownSeconds;
    private final String loginGroup;
    private final List<String> loginServers;
    private final String lobbyGroup;
    private final List<String> lobbyServers;
    private final LobbySelection lobbySelection;
    private final LobbyRouteMode lobbyRouteMode;

    private AuthSettings(Builder builder) {
        this.configVersion = builder.configVersion;
        this.serverId = builder.serverId;
        this.authStateChannel = builder.authStateChannel;
        this.usernamePolicy = builder.usernamePolicy;
        this.passwordPolicy = builder.passwordPolicy;
        this.pbkdf2Iterations = builder.pbkdf2Iterations;
        this.pbkdf2SaltBytes = builder.pbkdf2SaltBytes;
        this.pbkdf2KeyLengthBits = builder.pbkdf2KeyLengthBits;
        this.maxFailedAttempts = builder.maxFailedAttempts;
        this.lockSeconds = builder.lockSeconds;
        this.loginCooldownMillis = builder.loginCooldownMillis;
        this.registerCooldownMillis = builder.registerCooldownMillis;
        this.sessionTimeoutSeconds = builder.sessionTimeoutSeconds;
        this.reminderSeconds = builder.reminderSeconds;
        this.kickOnTimeout = builder.kickOnTimeout;
        this.lobbyRetrySeconds = builder.lobbyRetrySeconds;
        this.massUnregisteredProtectionEnabled = builder.massUnregisteredProtectionEnabled;
        this.massUnregisteredTriggerCount = builder.massUnregisteredTriggerCount;
        this.massUnregisteredWindowSeconds = builder.massUnregisteredWindowSeconds;
        this.massUnregisteredCooldownSeconds = builder.massUnregisteredCooldownSeconds;
        this.loginGroup = builder.loginGroup;
        this.loginServers = Collections.unmodifiableList(builder.loginServers);
        this.lobbyGroup = builder.lobbyGroup;
        this.lobbyServers = Collections.unmodifiableList(builder.lobbyServers);
        this.lobbySelection = builder.lobbySelection;
        this.lobbyRouteMode = builder.lobbyRouteMode;
    }

    public static AuthSettings load(Config config) {
        if (config == null) {
            throw new ConfigException("Auth 主配置不能为空");
        }
        int configVersion = requireRange(config.getInt("config-version", CURRENT_CONFIG_VERSION), 1, 1000, "配置版本");
        int usernameMin = requireRange(config.getInt("security.username.min-length", 3), 1, 16, "用户名最小长度");
        int usernameMax = requireRange(config.getInt("security.username.max-length", 16), usernameMin, 16, "用户名最大长度");
        int passwordMin = requireRange(config.getInt("security.password.min-length", 6), 1, 128, "密码最小长度");
        int passwordMax = requireRange(config.getInt("security.password.max-length", 64), passwordMin, 128, "密码最大长度");
        int iterations = requireRange(config.getInt("security.pbkdf2.iterations", 310000), 100000, 2000000, "PBKDF2 迭代次数");
        int saltBytes = requireRange(config.getInt("security.pbkdf2.salt-bytes", 16), 8, 64, "PBKDF2 盐长度");
        int keyBits = requireRange(config.getInt("security.pbkdf2.key-length-bits", 256), 128, 512, "PBKDF2 密钥长度");
        if (keyBits % 8 != 0) {
            throw new ConfigException("PBKDF2 密钥长度必须是 8 的倍数");
        }
        int maxFailures = requireRange(config.getInt("security.login.max-failed-attempts", 5), 1, 100, "最大失败次数");
        long lockSeconds = requireRange(config.getLong("security.login.lock-seconds", 300L), 1L, 86400L, "账号锁定时长");
        long loginCooldown = requireRange(config.getLong("security.login.cooldown-millis", 1000L), 0L, 60000L, "登录冷却");
        long registerCooldown = requireRange(config.getLong("security.register.cooldown-millis", 3000L), 0L, 600000L, "注册冷却");
        long timeoutSeconds = requireRange(config.getLong("sessions.timeout-seconds", 300L), 30L, 86400L, "登录超时");
        long reminderSeconds = requireRange(config.getLong("sessions.reminder-seconds", 3L), 1L, 3600L, "提醒间隔");
        long lobbyRetrySeconds = requireRange(config.getLong("routing.lobby-retry-seconds", 10L), 1L, 3600L, "大厅重试间隔");
        boolean massProtectionEnabled = config.getBoolean(
                "security.mass-unregistered-protection.enabled",
                true);
        int massTriggerCount = requireRange(
                config.getInt("security.mass-unregistered-protection.trigger-count", 20),
                2,
                10000,
                "大量未注册用户触发人数");
        long massWindowSeconds = requireRange(
                config.getLong("security.mass-unregistered-protection.window-seconds", 60L),
                1L,
                86400L,
                "大量未注册用户统计窗口");
        long massCooldownSeconds = requireRange(
                config.getLong("security.mass-unregistered-protection.cooldown-seconds", 300L),
                1L,
                86400L,
                "大量未注册用户保护冷却");
        String serverId = requireText(config.getString("identity.server-id", "auth-proxy"), "identity.server-id");
        String authStateChannel = requireText(
                config.getString("integration.auth-state-channel", "moboxgame:authstate"),
                "integration.auth-state-channel");
        if (!authStateChannel.contains(":")) {
            throw new ConfigException("integration.auth-state-channel 必须使用 namespace:channel 格式");
        }
        String loginGroup = requireText(config.getString("routing.login-group", "Login"), "routing.login-group");
        String lobbyGroup = requireText(config.getString("routing.lobby-group", "Lobby"), "routing.lobby-group");
        LobbyRouteMode routeMode = parseRouteMode(config.getString("routing.lobby-route-mode", "AUTO"));
        List<String> loginServers = cleanList(config.getStringList("routing.login-servers"));
        List<String> lobbyServers = cleanList(config.getStringList("routing.lobby-servers"));
        if (loginServers.isEmpty()) {
            throw new ConfigException("routing.login-servers 至少需要配置一个登录服务器");
        }
        if (lobbyServers.isEmpty() && routeMode != LobbyRouteMode.PROXY) {
            throw new ConfigException("routing.lobby-servers 在 AUTO 或 LOCAL_FALLBACK 模式下至少需要配置一个大厅服务器");
        }
        LobbySelection selection = parseSelection(config.getString("routing.lobby-selection", "LEAST_PLAYERS"));
        Builder builder = new Builder();
        builder.configVersion = configVersion;
        builder.serverId = serverId;
        builder.authStateChannel = authStateChannel;
        builder.usernamePolicy = new UsernamePolicy(usernameMin, usernameMax);
        builder.passwordPolicy = new PasswordPolicy(
                passwordMin,
                passwordMax,
                config.getBoolean("security.password.require-letter-and-digit", true),
                config.getBoolean("security.password.deny-same-as-username", true));
        builder.pbkdf2Iterations = iterations;
        builder.pbkdf2SaltBytes = saltBytes;
        builder.pbkdf2KeyLengthBits = keyBits;
        builder.maxFailedAttempts = maxFailures;
        builder.lockSeconds = lockSeconds;
        builder.loginCooldownMillis = loginCooldown;
        builder.registerCooldownMillis = registerCooldown;
        builder.sessionTimeoutSeconds = timeoutSeconds;
        builder.reminderSeconds = reminderSeconds;
        builder.kickOnTimeout = config.getBoolean("sessions.kick-on-timeout", true);
        builder.lobbyRetrySeconds = lobbyRetrySeconds;
        builder.massUnregisteredProtectionEnabled = massProtectionEnabled;
        builder.massUnregisteredTriggerCount = massTriggerCount;
        builder.massUnregisteredWindowSeconds = massWindowSeconds;
        builder.massUnregisteredCooldownSeconds = massCooldownSeconds;
        builder.loginGroup = loginGroup;
        builder.loginServers = loginServers;
        builder.lobbyGroup = lobbyGroup;
        builder.lobbyServers = lobbyServers;
        builder.lobbySelection = selection;
        builder.lobbyRouteMode = routeMode;
        return new AuthSettings(builder);
    }

    private static List<String> cleanList(List<String> source) {
        List<String> result = new ArrayList<String>();
        if (source == null) {
            return result;
        }
        for (int i = 0; i < source.size(); i++) {
            String value = source.get(i);
            if (value != null && !value.trim().isEmpty() && !result.contains(value.trim())) {
                result.add(value.trim());
            }
        }
        return result;
    }

    private static LobbyRouteMode parseRouteMode(String value) {
        String normalized = value == null ? "AUTO" : value.trim().toUpperCase(Locale.ROOT);
        if ("AUTO".equals(normalized)) {
            return LobbyRouteMode.AUTO;
        }
        if ("PROXY".equals(normalized)) {
            return LobbyRouteMode.PROXY;
        }
        if ("LOCAL_FALLBACK".equals(normalized)) {
            return LobbyRouteMode.LOCAL_FALLBACK;
        }
        throw new ConfigException("routing.lobby-route-mode 只支持 AUTO、PROXY 或 LOCAL_FALLBACK");
    }

    private static LobbySelection parseSelection(String value) {
        String normalized = value == null ? "LEAST_PLAYERS" : value.trim().toUpperCase(Locale.ROOT);
        if ("FIRST_AVAILABLE".equals(normalized)) {
            return LobbySelection.FIRST_AVAILABLE;
        }
        if ("LEAST_PLAYERS".equals(normalized)) {
            return LobbySelection.LEAST_PLAYERS;
        }
        throw new ConfigException("routing.lobby-selection 只支持 LEAST_PLAYERS 或 FIRST_AVAILABLE");
    }

    private static int requireRange(int value, int min, int max, String name) {
        if (value < min || value > max) {
            throw new ConfigException(name + " 必须在 " + min + " 到 " + max + " 之间");
        }
        return value;
    }

    private static long requireRange(long value, long min, long max, String name) {
        if (value < min || value > max) {
            throw new ConfigException(name + " 必须在 " + min + " 到 " + max + " 之间");
        }
        return value;
    }

    private static String requireText(String value, String name) {
        if (value == null || value.trim().isEmpty()) {
            throw new ConfigException(name + " 不能为空");
        }
        return value.trim();
    }

    public int getConfigVersion() {
        return configVersion;
    }

    public String getServerId() {
        return serverId;
    }

    public String getAuthStateChannel() {
        return authStateChannel;
    }

    public UsernamePolicy getUsernamePolicy() {
        return usernamePolicy;
    }

    public PasswordPolicy getPasswordPolicy() {
        return passwordPolicy;
    }

    public int getPbkdf2Iterations() {
        return pbkdf2Iterations;
    }

    public int getPbkdf2SaltBytes() {
        return pbkdf2SaltBytes;
    }

    public int getPbkdf2KeyLengthBits() {
        return pbkdf2KeyLengthBits;
    }

    public int getMaxFailedAttempts() {
        return maxFailedAttempts;
    }

    public long getLockSeconds() {
        return lockSeconds;
    }

    public long getLoginCooldownMillis() {
        return loginCooldownMillis;
    }

    public long getRegisterCooldownMillis() {
        return registerCooldownMillis;
    }

    public long getSessionTimeoutSeconds() {
        return sessionTimeoutSeconds;
    }

    public long getReminderSeconds() {
        return reminderSeconds;
    }

    public boolean isKickOnTimeout() {
        return kickOnTimeout;
    }

    public long getLobbyRetrySeconds() {
        return lobbyRetrySeconds;
    }

    public boolean isMassUnregisteredProtectionEnabled() {
        return massUnregisteredProtectionEnabled;
    }

    public int getMassUnregisteredTriggerCount() {
        return massUnregisteredTriggerCount;
    }

    public long getMassUnregisteredWindowSeconds() {
        return massUnregisteredWindowSeconds;
    }

    public long getMassUnregisteredCooldownSeconds() {
        return massUnregisteredCooldownSeconds;
    }

    public String getLoginGroup() {
        return loginGroup;
    }

    public List<String> getLoginServers() {
        return loginServers;
    }

    public String getLobbyGroup() {
        return lobbyGroup;
    }

    public List<String> getLobbyServers() {
        return lobbyServers;
    }

    public LobbySelection getLobbySelection() {
        return lobbySelection;
    }

    public LobbyRouteMode getLobbyRouteMode() {
        return lobbyRouteMode;
    }

    private static final class Builder {
        private int configVersion;
        private String serverId;
        private String authStateChannel;
        private UsernamePolicy usernamePolicy;
        private PasswordPolicy passwordPolicy;
        private int pbkdf2Iterations;
        private int pbkdf2SaltBytes;
        private int pbkdf2KeyLengthBits;
        private int maxFailedAttempts;
        private long lockSeconds;
        private long loginCooldownMillis;
        private long registerCooldownMillis;
        private long sessionTimeoutSeconds;
        private long reminderSeconds;
        private boolean kickOnTimeout;
        private long lobbyRetrySeconds;
        private boolean massUnregisteredProtectionEnabled;
        private int massUnregisteredTriggerCount;
        private long massUnregisteredWindowSeconds;
        private long massUnregisteredCooldownSeconds;
        private String loginGroup;
        private List<String> loginServers = new ArrayList<String>();
        private String lobbyGroup;
        private List<String> lobbyServers = new ArrayList<String>();
        private LobbySelection lobbySelection;
        private LobbyRouteMode lobbyRouteMode;
    }
}