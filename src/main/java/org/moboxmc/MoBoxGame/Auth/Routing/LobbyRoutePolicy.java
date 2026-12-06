package org.moboxmc.MoBoxGame.Auth.Routing;

import org.moboxmc.MoBoxGame.Auth.Config.AuthSettings;

/**
 * 登录成功后的大厅路由权威选择。
 *
 * Proxy 存在时只能由 Proxy 路由，Auth 不再同时发起 Bungee Connect。
 * LOCAL_FALLBACK 只在 Proxy 不存在时生效，避免同一认证结果被两个组件重复传送。
 */
public final class LobbyRoutePolicy {
    public enum Owner {
        PROXY,
        AUTH_FALLBACK,
        PROXY_MISSING
    }

    private LobbyRoutePolicy() {
    }

    public static Owner resolve(AuthSettings.LobbyRouteMode mode, boolean proxyInstalled) {
        AuthSettings.LobbyRouteMode requested = mode == null ? AuthSettings.LobbyRouteMode.AUTO : mode;
        if (requested == AuthSettings.LobbyRouteMode.PROXY) {
            return proxyInstalled ? Owner.PROXY : Owner.PROXY_MISSING;
        }
        if (requested == AuthSettings.LobbyRouteMode.LOCAL_FALLBACK) {
            return proxyInstalled ? Owner.PROXY : Owner.AUTH_FALLBACK;
        }
        return proxyInstalled ? Owner.PROXY : Owner.AUTH_FALLBACK;
    }

    public static String code(Owner owner) {
        if (owner == Owner.PROXY) {
            return "proxy";
        }
        if (owner == Owner.AUTH_FALLBACK) {
            return "auth-fallback";
        }
        return "proxy-missing";
    }

    public static String displayName(Owner owner) {
        if (owner == Owner.PROXY) {
            return "MoBoxGame-Proxy";
        }
        if (owner == Owner.AUTH_FALLBACK) {
            return "Auth 本地兼容";
        }
        return "Proxy 未安装";
    }
}