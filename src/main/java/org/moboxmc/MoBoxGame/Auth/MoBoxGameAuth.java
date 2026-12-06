package org.moboxmc.MoBoxGame.Auth;

import net.md_5.bungee.api.Callback;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.event.PluginMessageEvent;
import net.md_5.bungee.api.plugin.Plugin;
import org.moboxmc.MoBoxGame.Auth.Command.AuthAdminCommand;
import org.moboxmc.MoBoxGame.Auth.Command.LoginCommand;
import org.moboxmc.MoBoxGame.Auth.Command.RegisterCommand;
import org.moboxmc.MoBoxGame.Auth.Config.AuthSettings;
import org.moboxmc.MoBoxGame.Auth.Config.MySqlSettings;
import org.moboxmc.MoBoxGame.Auth.Database.MySqlAccountRepository;
import org.moboxmc.MoBoxGame.Auth.Listener.AuthListener;
import org.moboxmc.MoBoxGame.Auth.Routing.ServerRouter;
import org.moboxmc.MoBoxGame.Auth.Service.AuthService;
import org.moboxmc.MoBoxGame.Auth.Session.AttemptLimiter;
import org.moboxmc.MoBoxGame.Auth.Session.AuthSession;
import org.moboxmc.MoBoxGame.Auth.Session.AuthSessionManager;
import org.moboxmc.MoBoxGame.Lib.Bungee.BungeePlatformAdapter;
import org.moboxmc.MoBoxGame.Lib.Config.Config;
import org.moboxmc.MoBoxGame.Lib.Config.ConfigTemplate;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfigService;
import org.moboxmc.MoBoxGame.Lib.MoBoxGameLib;
import org.moboxmc.MoBoxGame.Lib.Platform.LibTask;
import org.moboxmc.MoBoxGame.Lib.Protocol.MessageCodec;
import org.moboxmc.MoBoxGame.Lib.Protocol.MessageType;
import org.moboxmc.MoBoxGame.Lib.Protocol.NetworkMessage;
import org.moboxmc.MoBoxGame.Lib.Protocol.Payload.AuthFailurePayload;
import org.moboxmc.MoBoxGame.Lib.Protocol.Payload.AuthSuccessPayload;
import org.moboxmc.MoBoxGame.Lib.Protocol.ProtocolException;
import org.moboxmc.MoBoxGame.Lib.Util.TimeUtil;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.File;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.Path;

/**
 * MoBoxGame-Auth 主插件。
 *
 * 认证状态只保存在 Bungee 内存；账号密码哈希与登录失败计数保存在 MySQL。
 */
public class MoBoxGameAuth extends Plugin {
    private static final long TICK_MILLIS = 1000L;

    private BungeePlatformAdapter platform;
    private YamlConfigService configService;
    private MoBoxGameLib lib;
    private volatile AuthSettings settings;
    private volatile AuthService authService;
    private volatile ServerRouter router;
    private volatile boolean databaseReady;
    private volatile boolean active;
    private LibTask tickTask;

    private final AuthSessionManager sessions = new AuthSessionManager();
    private final AttemptLimiter attemptLimiter = new AttemptLimiter();

    @Override
    public void onEnable() {
        active = true;
        File dataFolder = getDataFolder();
        if (!dataFolder.exists() && !dataFolder.mkdirs()) {
            throw new IllegalStateException("无法创建插件数据目录：" + dataFolder);
        }
        try {
            configService = new YamlConfigService(
                    dataFolder.toPath(),
                    "auth/config.yml",
                    "auth/messages.yml");
            settings = AuthSettings.load(configService.getConfig());
            platform = new BungeePlatformAdapter(this,settings.getServerId());
            lib = new MoBoxGameLib(platform,configService);
            lib.start();
            router = new ServerRouter(getProxy(),settings);
            initializeDatabase();
            registerCommandsAndListeners();
            startSessionTicker();
            log("console.starting",null);
            if (databaseReady) {
                log("console.ready",new Object[]{settings.getLoginGroup(),settings.getLobbyGroup()});
            }
        } catch (RuntimeException e) {
            platformLoggerError("MoBoxGame-Auth 启动失败",e);
            throw e;
        }
    }

    @Override
    public void onDisable() {
        active = false;
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        if (lib != null) {
            lib.stop();
            log("console.stopped",null);
        }
        sessions.clear();
        attemptLimiter.clear();
    }

    public boolean reloadPlugin() {
        try {
            lib.reload();
            AuthSettings newSettings = AuthSettings.load(configService.getConfig());
            MySqlSettings mysqlSettings = MySqlSettings.load(loadMySqlConfig());
            MySqlAccountRepository repository = new MySqlAccountRepository(mysqlSettings);
            repository.initSchema();
            AuthService newAuthService = new AuthService(newSettings,repository);
            this.settings = newSettings;
            this.authService = newAuthService;
            this.router = new ServerRouter(getProxy(),newSettings);
            this.databaseReady = true;
            log("console.database-ready",new Object[]{repository.getTableName()});
            log("console.reloaded",null);
            return true;
        } catch (Exception e) {
            databaseReady = authService != null;
            platformLoggerError("MoBoxGame-Auth 配置重载失败",e);
            return false;
        }
    }

    private void initializeDatabase() {
        try {
            MySqlSettings mysqlSettings = MySqlSettings.load(loadMySqlConfig());
            MySqlAccountRepository repository = new MySqlAccountRepository(mysqlSettings);
            repository.initSchema();
            this.authService = new AuthService(settings,repository);
            this.databaseReady = true;
            log("console.database-ready",new Object[]{repository.getTableName()});
        } catch (Exception e) {
            this.databaseReady = false;
            log("console.database-failed",null);
            platformLoggerError("账号数据库初始化失败",e);
        }
    }

    private Config loadMySqlConfig() {
        Path path = getDataFolder().toPath().resolve("mysql.yml");
        ConfigTemplate.copyIfMissing(path,"auth/mysql.yml");
        return new YamlConfig(path,new Yaml(new SafeConstructor(new LoaderOptions())));
    }

    private void registerCommandsAndListeners() {
        getProxy().getPluginManager().registerCommand(this,new RegisterCommand(this));
        getProxy().getPluginManager().registerCommand(this,new LoginCommand(this));
        getProxy().getPluginManager().registerCommand(this,new AuthAdminCommand(this));
        getProxy().getPluginManager().registerListener(this,new AuthListener(this));
    }

    private void startSessionTicker() {
        tickTask = platform.getScheduler().runSyncTimer(new Runnable() {
            @Override
            public void run() {
                tickSessions();
            }
        },TICK_MILLIS,TICK_MILLIS);
    }

    private void tickSessions() {
        if (!active || settings == null) {
            return;
        }
        long now = System.currentTimeMillis();
        AuthSettings current = settings;
        for (ProxiedPlayer player : getProxy().getPlayers()) {
            AuthSession session = sessions.getOrStart(player.getUniqueId(),now);
            if (session == null || session.isAuthenticated()) {
                continue;
            }
            long joinedAt = session.getJoinedAt();
            if (current.isKickOnTimeout()
                    && now - joinedAt >= current.getSessionTimeoutSeconds() * 1000L) {
                player.disconnect(TextComponent.fromLegacyText(getMessages().get("login.timeout-kick")));
                continue;
            }
            long reminderMillis = current.getReminderSeconds() * 1000L;
            if (session.getLastReminderAt() <= 0L
                    || now - session.getLastReminderAt() >= reminderMillis) {
                sendRaw(player,getMessages().getWithPrefix("login.remind"));
                session.markReminder(now);
            }
        }
    }

    public void onPlayerJoin(ProxiedPlayer player) {
        sessions.start(player.getUniqueId(),System.currentTimeMillis());
        sendLoginPrompt(player);
        ensureLoginServer(player);
    }

    public void ensureLoginServer(final ProxiedPlayer player) {
        if (sessions.isAuthenticated(player.getUniqueId())) {
            return;
        }
        ServerInfo current = player.getServer() == null ? null : player.getServer().getInfo();
        if (current != null && router.isLoginServer(current)) {
            return;
        }
        final ServerInfo loginServer = router.chooseLoginServer(player);
        if (loginServer == null) {
            sendRaw(player,getMessages().getWithPrefix("login.no-login-server"));
            return;
        }
        platform.getScheduler().runSyncLater(new Runnable() {
            @Override
            public void run() {
                if (!active || !player.isConnected() || sessions.isAuthenticated(player.getUniqueId())) {
                    return;
                }
                ServerInfo now = player.getServer() == null ? null : player.getServer().getInfo();
                if (now == null || !router.isLoginServer(now)) {
                    player.connect(loginServer);
                }
            }
        },250L);
    }

    public boolean completeAuthentication(final ProxiedPlayer player, String successMessageKey) {
        if (player == null || !player.isConnected()) {
            return false;
        }
        sessions.markAuthenticated(player.getUniqueId(),System.currentTimeMillis());
        attemptLimiter.resetCooldown(player.getUniqueId());
        sendRaw(player,getMessages().getWithPrefix(successMessageKey));
        ServerInfo lobby = router.chooseLobbyServer(player);
        notifyProxySuccess(player,lobby);
        log("console.auth-success",new Object[]{player.getName()});
        if (lobby == null) {
            sendRaw(player,getMessages().getWithPrefix("login.route-failed"));
            platformLoggerWarn("没有可用的大厅服务器：" + player.getName());
            return false;
        }
        player.connect(lobby,new Callback<Boolean>() {
            @Override
            public void done(Boolean result, Throwable error) {
                if (result != null && result.booleanValue()) {
                    return;
                }
                platformLoggerWarn("玩家 " + player.getName() + " 转向大厅失败");
                platform.getScheduler().runSync(new Runnable() {
                    @Override
                    public void run() {
                        if (player.isConnected()) {
                            sendRaw(player,getMessages().getWithPrefix("login.route-failed"));
                        }
                    }
                });
            }
        });
        return true;
    }

    public void notifyProxyFailure(ProxiedPlayer player, String reason, long retryAfterMillis) {
        if (player == null) {
            return;
        }
        try {
            AuthFailurePayload payload = new AuthFailurePayload();
            payload.setPlayerUuid(player.getUniqueId());
            payload.setUsername(player.getName());
            payload.setReason(reason);
            payload.setRetryAfterMillis(retryAfterMillis);
            NetworkMessage message = NetworkMessage.create(
                    MessageType.AUTH_FAILURE,
                    platform.getServerId(),
                    "proxy");
            message.getPayload().putAll(lib.getPayloadCodec().encode(payload));
            message.put("authServer",platform.getServerId());
            publishProxyMessage(player,message);
        } catch (ProtocolException e) {
            platformLoggerWarn("生成 AUTH_FAILURE 消息失败");
        }
    }

    private void notifyProxySuccess(ProxiedPlayer player, ServerInfo lobbyServer) {
        try {
            AuthSuccessPayload payload = new AuthSuccessPayload();
            payload.setPlayerUuid(player.getUniqueId());
            payload.setUsername(player.getName());
            payload.setServerId(player.getServer() == null ? "" : player.getServer().getInfo().getName());
            NetworkMessage message = NetworkMessage.create(
                    MessageType.AUTH_SUCCESS,
                    platform.getServerId(),
                    "proxy");
            message.getPayload().putAll(lib.getPayloadCodec().encode(payload));
            message.put("lobbyGroup",settings.getLobbyGroup());
            message.put("destinationServer",lobbyServer == null ? "" : lobbyServer.getName());
            message.put("authenticatedAt",System.currentTimeMillis());
            publishProxyMessage(player,message);
        } catch (ProtocolException e) {
            platformLoggerWarn("生成 AUTH_SUCCESS 消息失败");
        }
    }

    /**
     * 同一 Bungee 进程内通过本地插件消息 Event 发布协议消息。
     *
     * 这样 MoBoxGame-Proxy 可以继续使用 Lib 的 MessageBus 监听 moboxgame:network，
     * 同时消息仍保留标准协议信封。
     */
    private void publishProxyMessage(ProxiedPlayer player, NetworkMessage message) {
        try {
            MessageCodec codec = lib.getMessageCodec();
            byte[] data = codec.encode(message);
            if (player.getServer() != null) {
                PluginMessageEvent event = new PluginMessageEvent(
                        player.getServer(),
                        player,
                        lib.getChannel(),
                        data);
                getProxy().getPluginManager().callEvent(event);
            } else {
                lib.getMessageBus().sendToProxy(player.getUniqueId(),message);
            }
        } catch (ProtocolException e) {
            platformLoggerWarn("发布跨服认证消息失败");
        }
    }

    public void sendLoginPrompt(ProxiedPlayer player) {
        if (player == null || !player.isConnected()) {
            return;
        }
        sendRaw(player,getMessages().getWithPrefix("login.prompt-line-1"));
        sendRaw(player,getMessages().getWithPrefix("login.prompt-line-2"));
        sendRaw(player,getMessages().getWithPrefix("login.prompt-line-3"));
    }

    public void sendRestrictionNotice(ProxiedPlayer player) {
        if (player != null && player.isConnected()) {
            sendRaw(player,getMessages().getWithPrefix("login.server-restricted"));
        }
    }

    public void sendMessage(CommandSender sender, String key, Object... args) {
        if (sender != null) {
            sendRaw(sender,getMessages().getWithPrefix(key,args));
        }
    }

    public String formatCooldown(long millis) {
        long safe = Math.max(1000L,millis);
        return TimeUtil.formatDuration(safe);
    }

    public void sendRaw(CommandSender sender, String message) {
        if (sender != null && message != null) {
            sender.sendMessage(TextComponent.fromLegacyText(message));
        }
    }

    public String playerIp(ProxiedPlayer player) {
        if (player == null) {
            return null;
        }
        SocketAddress address = player.getSocketAddress();
        if (!(address instanceof InetSocketAddress)) {
            return null;
        }
        InetSocketAddress inetAddress = (InetSocketAddress) address;
        if (inetAddress.getAddress() == null) {
            return null;
        }
        return inetAddress.getAddress().getHostAddress();
    }

    public void log(String key, Object[] args) {
        if (lib != null) {
            String message = getMessages().get(key,args);
            platform.getLogger().info(message);
        }
    }

    private void platformLoggerError(String context, Throwable throwable) {
        if (platform != null) {
            platform.getLogger().error(context,throwable);
        } else {
            getLogger().severe(context);
        }
    }

    private void platformLoggerWarn(String message) {
        if (platform != null) {
            platform.getLogger().warn(message);
        }
    }

    public boolean isActive() {
        return active;
    }

    public boolean isDatabaseReady() {
        return databaseReady && authService != null;
    }

    public AuthSettings getSettings() {
        return settings;
    }

    public AuthService getAuthService() {
        return authService;
    }

    public ServerRouter getRouter() {
        return router;
    }

    public AuthSessionManager getSessions() {
        return sessions;
    }

    public AttemptLimiter getAttemptLimiter() {
        return attemptLimiter;
    }

    public MoBoxGameLib getLib() {
        return lib;
    }

    public BungeePlatformAdapter getPlatform() {
        return platform;
    }

    public org.moboxmc.MoBoxGame.Lib.Message.MessageService getMessages() {
        return lib.getMessages();
    }
}
