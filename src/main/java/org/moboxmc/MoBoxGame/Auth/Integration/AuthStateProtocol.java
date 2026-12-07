package org.moboxmc.MoBoxGame.Auth.Integration;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * 登录服伴随插件认证状态协议。
 *
 * 固定 UTF-8 文本格式：v1|AUTH_SUCCESS|uuid
 */
public final class AuthStateProtocol {
    public static final String VERSION = "v1";
    public static final String AUTH_SUCCESS = "AUTH_SUCCESS";

    private AuthStateProtocol() {
    }

    public static String encodeAuthSuccess(UUID playerUuid) {
        if (playerUuid == null) {
            throw new IllegalArgumentException("玩家 UUID 不能为空");
        }
        return VERSION + "|" + AUTH_SUCCESS + "|" + playerUuid;
    }

    public static byte[] encodeAuthSuccessBytes(UUID playerUuid) {
        return encodeAuthSuccess(playerUuid).getBytes(StandardCharsets.UTF_8);
    }
}