package org.moboxmc.MoBoxGame.Auth.Config;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Minecraft 离线用户名规则。
 *
 * 服务端只接受字母、数字和下划线，避免不同系统对 Unicode 大小写处理不一致。
 */
public final class UsernamePolicy {
    private static final Pattern VALID_PATTERN = Pattern.compile("^[A-Za-z0-9_]+$");

    private final int minLength;
    private final int maxLength;

    public UsernamePolicy(int minLength, int maxLength) {
        this.minLength = minLength;
        this.maxLength = maxLength;
    }

    public boolean isValid(String username) {
        if (username == null) {
            return false;
        }
        int length = username.length();
        return length >= minLength
                && length <= maxLength
                && VALID_PATTERN.matcher(username).matches();
    }

    public String normalize(String username) {
        return username == null ? null : username.trim().toLowerCase(Locale.ROOT);
    }

    public int getMinLength() {
        return minLength;
    }

    public int getMaxLength() {
        return maxLength;
    }
}