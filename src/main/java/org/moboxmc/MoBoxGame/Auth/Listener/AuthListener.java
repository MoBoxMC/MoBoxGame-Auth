package org.moboxmc.MoBoxGame.Auth.Listener;

import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.event.ChatEvent;
import net.md_5.bungee.api.event.PlayerDisconnectEvent;
import net.md_5.bungee.api.event.PostLoginEvent;
import net.md_5.bungee.api.event.ServerConnectEvent;
import net.md_5.bungee.api.event.ServerSwitchEvent;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.event.EventHandler;
import net.md_5.bungee.event.EventPriority;
import org.moboxmc.MoBoxGame.Auth.MoBoxGameAuth;
import org.moboxmc.MoBoxGame.Auth.Session.AuthSession;

import java.util.Locale;

/**
 * 未登录玩家限制与登录会话生命周期。
 */
public final class AuthListener implements Listener {
    private final MoBoxGameAuth plugin;

    public AuthListener(MoBoxGameAuth plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPostLogin(PostLoginEvent event) {
        plugin.onPlayerJoin(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onServerConnect(ServerConnectEvent event) {
        ProxiedPlayer player = event.getPlayer();
        if (plugin.getSessions().isAuthenticated(player.getUniqueId())) {
            //已认证玩家的服务器切换，包括 Proxy 的 RETURN_TO_LOBBY 路由，统一由 Proxy 决定。
            return;
        }
        ServerInfo target = event.getTarget();
        if (target != null && plugin.getRouter().isLoginServer(target)) {
            return;
        }
        ServerInfo loginServer = plugin.getRouter().chooseLoginServer(player);
        if (loginServer == null) {
            event.setCancelled(true);
            plugin.sendMessage(player,"login.no-login-server");
            return;
        }
        event.setTarget(loginServer);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onServerSwitch(ServerSwitchEvent event) {
        ProxiedPlayer player = event.getPlayer();
        ServerInfo current = player.getServer() == null ? null : player.getServer().getInfo();
        if (plugin.getSessions().isAuthenticated(player.getUniqueId())) {
            if (current != null && plugin.getRouter().isLoginServer(current)) {
                plugin.onAuthenticatedLoginFallback(player);
            }
            return;
        }
        if (current == null || !plugin.getRouter().isLoginServer(current)) {
            plugin.ensureLoginServer(player);
        }
    }

    @EventHandler
    public void onChat(ChatEvent event) {
        if (!(event.getSender() instanceof ProxiedPlayer)) {
            return;
        }
        ProxiedPlayer player = (ProxiedPlayer) event.getSender();
        AuthSession session = plugin.getSessions().getOrStart(player.getUniqueId(),System.currentTimeMillis());
        if (session != null && session.isAuthenticated()) {
            return;
        }
        if (event.isCommand()) {
            if (isAllowedAuthCommand(event.getMessage())) {
                return;
            }
            event.setCancelled(true);
            plugin.sendRestrictionNotice(player);
            return;
        }
        event.setCancelled(true);
        if (!plugin.sendAuthenticationReminder(player)
                && !plugin.getSessions().isAuthenticated(player.getUniqueId())) {
            plugin.sendMessage(player,"login.remind-unavailable");
        }
    }

    @EventHandler
    public void onDisconnect(PlayerDisconnectEvent event) {
        ProxiedPlayer player = event.getPlayer();
        plugin.getSessions().remove(player.getUniqueId());
        plugin.getAttemptLimiter().remove(player.getUniqueId());
        plugin.clearMassUnregistered(player.getUniqueId());
    }

    private boolean isAllowedAuthCommand(String message) {
        if (message == null) {
            return false;
        }
        String value = message.trim();
        while (value.startsWith("/")) {
            value = value.substring(1);
        }
        int space = value.indexOf(' ');
        if (space >= 0) {
            value = value.substring(0,space);
        }
        int colon = value.lastIndexOf(':');
        if (colon >= 0) {
            value = value.substring(colon + 1);
        }
        value = value.toLowerCase(Locale.ROOT);
        return "login".equals(value)
                || "l".equals(value)
                || "register".equals(value)
                || "reg".equals(value);
    }
}