package org.moboxmc.MoBoxGame.Auth.Command;

import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Command;
import org.moboxmc.MoBoxGame.Auth.Config.AuthSettings;
import org.moboxmc.MoBoxGame.Auth.Config.PasswordPolicy;
import org.moboxmc.MoBoxGame.Auth.MoBoxGameAuth;
import org.moboxmc.MoBoxGame.Auth.Service.AuthService;
import org.moboxmc.MoBoxGame.Auth.Session.AttemptLimiter;
import org.moboxmc.MoBoxGame.Auth.Session.AuthSession;
import org.moboxmc.MoBoxGame.Auth.Util.Placeholders;

import java.util.UUID;

/**
 * /register 与 /reg。
 */
public final class RegisterCommand extends Command {
    private final MoBoxGameAuth plugin;

    public RegisterCommand(MoBoxGameAuth plugin) {
        super("register",null,"reg");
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
        if (args.length != 2) {
            plugin.sendMessage(player,"register.usage");
            return;
        }
        final AuthSettings settings = plugin.getSettings();
        if (!settings.getUsernamePolicy().isValid(player.getName())) {
            plugin.sendMessage(player,"register.username-invalid");
            return;
        }
        PasswordPolicy.ValidationResult validation = settings.getPasswordPolicy().validate(
                args[0],
                player.getName(),
                args[1],
                true);
        if (!sendValidation(player,settings,validation)) {
            return;
        }
        final UUID playerId = player.getUniqueId();
        AttemptLimiter.Result start = plugin.getAttemptLimiter().tryStart(
                playerId,
                settings.getRegisterCooldownMillis(),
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
        plugin.getPlatform().getScheduler().runAsync(new Runnable() {
            @Override
            public void run() {
                try {
                    final AuthService.RegistrationResult result = authService.register(
                            username,
                            playerId,
                            password,
                            System.currentTimeMillis());
                    plugin.getPlatform().getScheduler().runSync(new Runnable() {
                        @Override
                        public void run() {
                            plugin.getAttemptLimiter().finish(playerId);
                            if (!player.isConnected()) {
                                return;
                            }
                            switch (result.getStatus()) {
                                case REGISTERED:
                                    plugin.markRegistrationState(player,AuthSession.RegistrationState.REGISTERED);
                                    plugin.completeAuthentication(player,"register.success");
                                    break;
                                case DUPLICATE:
                                    plugin.markRegistrationState(player,AuthSession.RegistrationState.REGISTERED);
                                    plugin.sendMessage(player,"register.already-registered");
                                    plugin.notifyProxyFailure(player,"ALREADY_REGISTERED",0L);
                                    break;
                                case INVALID_USERNAME:
                                    plugin.sendMessage(player,"register.username-invalid");
                                    break;
                                default:
                                    plugin.sendMessage(player,"general.internal-error");
                            }
                        }
                    });
                } catch (final Exception e) {
                    plugin.getPlatform().getScheduler().runSync(new Runnable() {
                        @Override
                        public void run() {
                            plugin.getAttemptLimiter().finish(playerId);
                            plugin.getPlatform().getLogger().error("玩家 " + username + " 注册时数据库操作失败",e);
                            if (player.isConnected()) {
                                plugin.sendMessage(player,"general.internal-error");
                            }
                        }
                    });
                }
            }
        });
    }

    private boolean sendValidation(ProxiedPlayer player, AuthSettings settings, PasswordPolicy.ValidationResult result) {
        switch (result) {
            case OK:
                return true;
            case TOO_SHORT:
                plugin.sendMessage(player,"register.password-too-short",Placeholders.of("min",settings.getPasswordPolicy().getMinLength()));
                return false;
            case TOO_LONG:
                plugin.sendMessage(player,"register.password-too-long",Placeholders.of("max",settings.getPasswordPolicy().getMaxLength()));
                return false;
            case HAS_SPACE:
                plugin.sendMessage(player,"register.password-has-space");
                return false;
            case WEAK:
                plugin.sendMessage(player,"register.password-weak");
                return false;
            case SAME_AS_USERNAME:
                plugin.sendMessage(player,"register.password-same-as-username");
                return false;
            case CONFIRM_MISMATCH:
                plugin.sendMessage(player,"register.password-confirm-mismatch");
                return false;
            default:
                plugin.sendMessage(player,"general.internal-error");
                return false;
        }
    }
}