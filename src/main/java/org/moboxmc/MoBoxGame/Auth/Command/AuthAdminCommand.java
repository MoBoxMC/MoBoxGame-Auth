package org.moboxmc.MoBoxGame.Auth.Command;

import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.plugin.Command;
import org.moboxmc.MoBoxGame.Auth.Config.AuthSettings;
import org.moboxmc.MoBoxGame.Auth.Config.PasswordPolicy;
import org.moboxmc.MoBoxGame.Auth.MoBoxGameAuth;
import org.moboxmc.MoBoxGame.Auth.Model.Account;
import org.moboxmc.MoBoxGame.Auth.Service.AuthService;
import org.moboxmc.MoBoxGame.Auth.Util.Placeholders;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * /auth 管理员命令。
 */
public final class AuthAdminCommand extends Command {
    private static final String PERMISSION_RELOAD = "moboxgame.auth.admin.reload";
    private static final String PERMISSION_RESET = "moboxgame.auth.admin.reset";
    private static final String PERMISSION_UNBIND = "moboxgame.auth.admin.unbind";
    private static final String PERMISSION_INFO = "moboxgame.auth.admin.info";
    private static final String PERMISSION_PROTECTION = "moboxgame.auth.admin.protection";

    private final MoBoxGameAuth plugin;

    public AuthAdminCommand(MoBoxGameAuth plugin) {
        super("auth",null,"mbauth");
        this.plugin = plugin;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission("moboxgame.auth.admin")) {
            plugin.sendMessage(sender,"general.no-permission");
            return;
        }
        if (args.length == 0) {
            plugin.sendMessage(sender,"admin.usage");
            return;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if ("reload".equals(sub)) {
            reload(sender);
        } else if ("reset".equals(sub)) {
            reset(sender,args);
        } else if ("unbind".equals(sub)) {
            unbind(sender,args);
        } else if ("info".equals(sub)) {
            info(sender,args);
        } else if ("protection".equals(sub)) {
            protection(sender,args);
        } else {
            plugin.sendMessage(sender,"admin.usage");
        }
    }

    private void reload(CommandSender sender) {
        if (!sender.hasPermission(PERMISSION_RELOAD)) {
            plugin.sendMessage(sender,"general.no-permission");
            return;
        }
        if (plugin.reloadPlugin()) {
            plugin.sendMessage(sender,"admin.reload-success");
        } else {
            plugin.sendMessage(sender,"admin.reload-failed");
        }
    }

    private void reset(CommandSender sender, String[] args) {
        if (!sender.hasPermission(PERMISSION_RESET)) {
            plugin.sendMessage(sender,"general.no-permission");
            return;
        }
        if (args.length != 3) {
            plugin.sendMessage(sender,"admin.reset-usage");
            return;
        }
        if (!plugin.isDatabaseReady()) {
            plugin.sendMessage(sender,"general.database-unavailable");
            return;
        }
        final String targetName = args[1];
        final String newPassword = args[2];
        AuthSettings settings = plugin.getSettings();
        PasswordPolicy.ValidationResult validation = settings.getPasswordPolicy().validate(
                newPassword,targetName,null,false);
        if (!sendValidation(sender,settings,validation)) {
            return;
        }
        final AuthService service = plugin.getAuthService();
        plugin.getPlatform().getScheduler().runAsync(new Runnable() {
            @Override
            public void run() {
                try {
                    final boolean success = service.resetPassword(targetName,newPassword,System.currentTimeMillis());
                    plugin.getPlatform().getScheduler().runSync(new Runnable() {
                        @Override
                        public void run() {
                            if (success) {
                                plugin.sendMessage(sender,"admin.reset-success",Placeholders.of("player",targetName));
                            } else {
                                plugin.sendMessage(sender,"admin.reset-not-found",Placeholders.of("player",targetName));
                            }
                        }
                    });
                } catch (final Exception e) {
                    plugin.getPlatform().getScheduler().runSync(new Runnable() {
                        @Override
                        public void run() {
                            plugin.getPlatform().getLogger().error("管理员重置账号密码失败：" + targetName,e);
                            plugin.sendMessage(sender,"general.internal-error");
                        }
                    });
                }
            }
        });
    }

    private void unbind(CommandSender sender, String[] args) {
        if (!sender.hasPermission(PERMISSION_UNBIND)) {
            plugin.sendMessage(sender,"general.no-permission");
            return;
        }
        if (args.length != 2) {
            plugin.sendMessage(sender,"admin.unbind-usage");
            return;
        }
        if (!plugin.isDatabaseReady()) {
            plugin.sendMessage(sender,"general.database-unavailable");
            return;
        }
        final String targetName = args[1];
        final AuthService service = plugin.getAuthService();
        plugin.getPlatform().getScheduler().runAsync(new Runnable() {
            @Override
            public void run() {
                try {
                    final boolean success = service.unbind(targetName,System.currentTimeMillis());
                    plugin.getPlatform().getScheduler().runSync(new Runnable() {
                        @Override
                        public void run() {
                            if (success) {
                                plugin.sendMessage(sender,"admin.unbind-success",Placeholders.of("player",targetName));
                            } else {
                                plugin.sendMessage(sender,"admin.unbind-not-found",Placeholders.of("player",targetName));
                            }
                        }
                    });
                } catch (final Exception e) {
                    plugin.getPlatform().getScheduler().runSync(new Runnable() {
                        @Override
                        public void run() {
                            plugin.getPlatform().getLogger().error("管理员解绑账号失败：" + targetName,e);
                            plugin.sendMessage(sender,"general.internal-error");
                        }
                    });
                }
            }
        });
    }

    private void info(CommandSender sender, String[] args) {
        if (!sender.hasPermission(PERMISSION_INFO)) {
            plugin.sendMessage(sender,"general.no-permission");
            return;
        }
        if (args.length != 2) {
            plugin.sendMessage(sender,"admin.info-usage");
            return;
        }
        if (!plugin.isDatabaseReady()) {
            plugin.sendMessage(sender,"general.database-unavailable");
            return;
        }
        final String targetName = args[1];
        final AuthService service = plugin.getAuthService();
        plugin.getPlatform().getScheduler().runAsync(new Runnable() {
            @Override
            public void run() {
                try {
                    final Account account = service.findAccount(targetName);
                    plugin.getPlatform().getScheduler().runSync(new Runnable() {
                        @Override
                        public void run() {
                            if (account == null) {
                                plugin.sendMessage(sender,"admin.info-not-found",Placeholders.of("player",targetName));
                            } else {
                                sendInfo(sender,account);
                            }
                        }
                    });
                } catch (final Exception e) {
                    plugin.getPlatform().getScheduler().runSync(new Runnable() {
                        @Override
                        public void run() {
                            plugin.getPlatform().getLogger().error("读取账号信息失败：" + targetName,e);
                            plugin.sendMessage(sender,"general.internal-error");
                        }
                    });
                }
            }
        });
    }

    private void protection(CommandSender sender, String[] args) {
        if (!sender.hasPermission(PERMISSION_PROTECTION)) {
            plugin.sendMessage(sender,"general.no-permission");
            return;
        }
        if (args.length != 2) {
            plugin.sendMessage(sender,"admin.protection-usage");
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        if ("on".equals(action)) {
            plugin.enableManualMassProtection();
            plugin.sendMessage(sender,"admin.protection-on");
            return;
        }
        if ("off".equals(action)) {
            plugin.disableManualMassProtection();
            plugin.sendMessage(sender,"admin.protection-off");
            return;
        }
        if (!"status".equals(action)) {
            plugin.sendMessage(sender,"admin.protection-usage");
            return;
        }
        org.moboxmc.MoBoxGame.Auth.Security.MassUnregisteredProtection.Status status =
                plugin.massProtectionStatus();
        if (status == null) {
            plugin.sendMessage(sender,"general.internal-error");
            return;
        }
        String state;
        if (!status.isActive()) {
            state = plugin.getMessages().get("admin.protection-state-off");
        } else if (status.isManual()) {
            state = plugin.getMessages().get("admin.protection-state-manual");
        } else {
            state = plugin.getMessages().get("admin.protection-state-auto");
        }
        String duration;
        if (!status.isActive()) {
            duration = plugin.getMessages().get("admin.protection-duration-none");
        } else if (status.isManual()) {
            duration = plugin.getMessages().get("admin.protection-duration-manual");
        } else if (status.getRemainingMillis() <= 0L) {
            duration = plugin.getMessages().get("admin.protection-duration-waiting");
        } else {
            duration = plugin.formatCooldown(status.getRemainingMillis());
        }
        plugin.sendMessage(sender,"admin.protection-status",Placeholders.of(
                "state",state,
                "count",status.getUnregisteredCount(),
                "duration",duration));
    }

    private void sendInfo(CommandSender sender, Account account) {
        plugin.sendMessage(sender,"admin.info-header",Placeholders.of("player",account.getUsername()));
        if (account.getUuid() == null || account.getUuid().trim().isEmpty()) {
            plugin.sendMessage(sender,"admin.info-unbound");
        } else {
            plugin.sendMessage(sender,"admin.info-uuid",Placeholders.of("uuid",account.getUuid()));
        }
        plugin.sendMessage(sender,"admin.info-failed",Placeholders.of("attempts",account.getFailedAttempts()));
        if (account.getLockedUntil() > System.currentTimeMillis()) {
            plugin.sendMessage(sender,"admin.info-locked",Placeholders.of(
                    "duration",plugin.formatCooldown(account.getLockedUntil() - System.currentTimeMillis())));
        } else {
            plugin.sendMessage(sender,"admin.info-not-locked");
        }
        if (account.getLastLoginAt() <= 0L) {
            plugin.sendMessage(sender,"admin.info-never-login");
        } else {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.ROOT);
            plugin.sendMessage(sender,"admin.info-last-login",Placeholders.of(
                    "time",format.format(new Date(account.getLastLoginAt()))));
        }
    }

    private boolean sendValidation(CommandSender sender, AuthSettings settings, PasswordPolicy.ValidationResult result) {
        switch (result) {
            case OK:
                return true;
            case TOO_SHORT:
                plugin.sendMessage(sender,"register.password-too-short",Placeholders.of("min",settings.getPasswordPolicy().getMinLength()));
                return false;
            case TOO_LONG:
                plugin.sendMessage(sender,"register.password-too-long",Placeholders.of("max",settings.getPasswordPolicy().getMaxLength()));
                return false;
            case HAS_SPACE:
                plugin.sendMessage(sender,"register.password-has-space");
                return false;
            case WEAK:
                plugin.sendMessage(sender,"register.password-weak");
                return false;
            case SAME_AS_USERNAME:
                plugin.sendMessage(sender,"register.password-same-as-username");
                return false;
            case CONFIRM_MISMATCH:
                plugin.sendMessage(sender,"register.password-confirm-mismatch");
                return false;
            default:
                plugin.sendMessage(sender,"general.internal-error");
                return false;
        }
    }
}