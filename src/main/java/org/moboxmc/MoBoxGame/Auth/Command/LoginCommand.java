package org.moboxmc.MoBoxGame.Auth.Command;

import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Command;
import org.moboxmc.MoBoxGame.Auth.Config.AuthSettings;
import org.moboxmc.MoBoxGame.Auth.MoBoxGameAuth;
import org.moboxmc.MoBoxGame.Auth.Service.AuthService;
import org.moboxmc.MoBoxGame.Auth.Session.AttemptLimiter;
import org.moboxmc.MoBoxGame.Auth.Session.AuthSession;
import org.moboxmc.MoBoxGame.Auth.Util.Placeholders;

import java.util.UUID;

/**
 * /login 与 /l。
 */
public final class LoginCommand extends Command {
    private final MoBoxGameAuth plugin;

    public LoginCommand(MoBoxGameAuth plugin) {
        super("login",null,"l");
        this.plugin = plugin;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (!(sender instanceof ProxiedPlayer)) {
            plugin.sendMessage(sender,"general.player-only");
            return;
        }
        final ProxiedPlayer player = (ProxiedPlayer) sender;
        if (!plugin.isDatabaseReady()) {
            plugin.sendMessage(player,"general.database-unavailable");
            return;
        }
        if (plugin.getSessions().isAuthenticated(player.getUniqueId())) {
            plugin.sendMessage(player,"login.already-authenticated");
            return;
        }
        if (args.length != 1) {
            plugin.sendMessage(player,"login.usage");
            return;
        }
        final AuthSettings settings = plugin.getSettings();
        if (args[0].length() > settings.getPasswordPolicy().getMaxLength()) {
            plugin.sendMessage(player,"register.password-too-long",Placeholders.of("max",settings.getPasswordPolicy().getMaxLength()));
            return;
        }
        final UUID playerId = player.getUniqueId();
        AttemptLimiter.Result start = plugin.getAttemptLimiter().tryStart(
                playerId,
                settings.getLoginCooldownMillis(),
                System.currentTimeMillis());
        if (start.getStatus() == AttemptLimiter.Status.BUSY) {
            plugin.sendMessage(player,"login.busy");
            return;
        }
        if (start.getStatus() == AttemptLimiter.Status.COOLDOWN) {
            plugin.sendMessage(player,"login.cooldown",Placeholders.of("duration",plugin.formatCooldown(start.getRemainingMillis())));
            return;
        }
        final AuthService authService = plugin.getAuthService();
        final String username = player.getName();
        final String password = args[0];
        final String ip = plugin.playerIp(player);
        plugin.getPlatform().getScheduler().runAsync(new Runnable() {
            @Override
            public void run() {
                try {
                    final AuthService.LoginResult result = authService.login(
                            username,
                            playerId,
                            password,
                            ip,
                            System.currentTimeMillis());
                    plugin.getPlatform().getScheduler().runSync(new Runnable() {
                        @Override
                        public void run() {
                            plugin.getAttemptLimiter().finish(playerId);
                            if (!player.isConnected()) {
                                return;
                            }
                            handleResult(player,result);
                        }
                    });
                } catch (final Exception e) {
                    plugin.getPlatform().getScheduler().runSync(new Runnable() {
                        @Override
                        public void run() {
                            plugin.getAttemptLimiter().finish(playerId);
                            plugin.getPlatform().getLogger().error("玩家 " + username + " 登录时数据库操作失败",e);
                            if (player.isConnected()) {
                                plugin.sendMessage(player,"general.internal-error");
                            }
                        }
                    });
                }
            }
        });
    }

    private void handleResult(ProxiedPlayer player, AuthService.LoginResult result) {
        switch (result.getStatus()) {
            case SUCCESS:
                plugin.completeAuthentication(player,"login.success");
                return;
            case NOT_REGISTERED:
                plugin.markRegistrationState(player,AuthSession.RegistrationState.UNREGISTERED);
                plugin.sendMessage(player,"login.not-registered");
                plugin.notifyProxyFailure(player,"NOT_REGISTERED",0L);
                return;
            case WRONG_PASSWORD:
                plugin.markRegistrationState(player,AuthSession.RegistrationState.REGISTERED);
                plugin.sendMessage(player,"login.wrong-password",Placeholders.of("remaining",result.getRemainingAttempts()));
                plugin.notifyProxyFailure(player,"WRONG_PASSWORD",0L);
                return;
            case LOCKED:
                plugin.markRegistrationState(player,AuthSession.RegistrationState.REGISTERED);
                plugin.sendMessage(player,"login.locked",Placeholders.of("duration",plugin.formatCooldown(result.getRetryAfterMillis())));
                plugin.notifyProxyFailure(player,"LOCKED",result.getRetryAfterMillis());
                return;
            case BINDING_MISMATCH:
                plugin.markRegistrationState(player,AuthSession.RegistrationState.REGISTERED);
                plugin.sendMessage(player,"login.binding-mismatch");
                plugin.notifyProxyFailure(player,"BINDING_MISMATCH",0L);
                return;
            default:
                plugin.sendMessage(player,"general.internal-error");
        }
    }
}
