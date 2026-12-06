package org.moboxmc.MoBoxGame.Auth.Routing;

import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import org.moboxmc.MoBoxGame.Auth.Config.AuthSettings;

import java.util.List;

/**
 * 登录服和大厅服的基础路由。
 *
 * 服务器组成员由 config.yml 的 login-servers / lobby-servers 显式列出。真正成熟的
 * 健康检查、排队和预约由 MoBoxGame-Proxy 负责；Auth 只保证没有 Proxy 时也能完成闭环。
 */
public final class ServerRouter {
    private final ProxyServer proxy;
    private final AuthSettings settings;

    public ServerRouter(ProxyServer proxy, AuthSettings settings) {
        if (proxy == null || settings == null) {
            throw new IllegalArgumentException("路由依赖不能为空");
        }
        this.proxy = proxy;
        this.settings = settings;
    }

    public ServerInfo chooseLoginServer(ProxiedPlayer player) {
        return choose(settings.getLoginServers(),player,AuthSettings.LobbySelection.FIRST_AVAILABLE);
    }

    public ServerInfo chooseLobbyServer(ProxiedPlayer player) {
        return choose(settings.getLobbyServers(),player,settings.getLobbySelection());
    }

    public boolean isLoginServer(ServerInfo server) {
        if (server == null) {
            return false;
        }
        List<String> names = settings.getLoginServers();
        for (int i = 0; i < names.size(); i++) {
            if (names.get(i).equalsIgnoreCase(server.getName())) {
                return true;
            }
        }
        return false;
    }

    private ServerInfo choose(List<String> names, ProxiedPlayer player, AuthSettings.LobbySelection selection) {
        ServerInfo firstAvailable = null;
        ServerInfo leastPlayers = null;
        int leastCount = Integer.MAX_VALUE;
        for (int i = 0; i < names.size(); i++) {
            ServerInfo server = proxy.getServerInfo(names.get(i));
            if (server == null || !server.canAccess(player)) {
                continue;
            }
            if (firstAvailable == null) {
                firstAvailable = server;
            }
            int count = server.getPlayers().size();
            if (count < leastCount) {
                leastCount = count;
                leastPlayers = server;
            }
        }
        if (selection == AuthSettings.LobbySelection.FIRST_AVAILABLE) {
            return firstAvailable;
        }
        return leastPlayers;
    }
}