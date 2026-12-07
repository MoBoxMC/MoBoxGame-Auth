package org.moboxmc.MoBoxGame.Auth;

import net.md_5.bungee.api.Callback;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.connection.Server;
import net.md_5.bungee.api.event.PluginMessageEvent;
import net.md_5.bungee.api.plugin.Plugin;
import org.moboxmc.MoBoxGame.Auth.Command.AuthAdminCommand;
import org.moboxmc.MoBoxGame.Auth.Command.LoginCommand;
import org.moboxmc.MoBoxGame.Auth.Command.RegisterCommand;
import org.moboxmc.MoBoxGame.Auth.Config.AuthConfigService;
import org.moboxmc.MoBoxGame.Auth.Config.AuthSettings;
import org.moboxmc.MoBoxGame.Auth.Config.MySqlSettings;
import org.moboxmc.MoBoxGame.Auth.Database.MySqlAccountRepository;
import org.moboxmc.MoBoxGame.Auth.Integration.AuthStateProtocol;
import org.moboxmc.MoBoxGame.Auth.Listener.AuthListener;
import org.moboxmc.MoBoxGame.Auth.Routing.LobbyRoutePolicy;
import org.moboxmc.MoBoxGame.Auth.Routing.ServerRouter;
import org.moboxmc.MoBoxGame.Auth.Security.MassUnregisteredProtection;
import org.moboxmc.MoBoxGame.Auth.Service.AuthService;
import org.moboxmc.MoBoxGame.Auth.Session.AttemptLimiter;
import org.moboxmc.MoBoxGame.Auth.Session.AuthSession;
import org.moboxmc.MoBoxGame.Auth.Session.AuthSessionManager;
import org.moboxmc.MoBoxGame.Auth.Util.Placeholders;
import org.moboxmc.MoBoxGame.Lib.API.LibApi;
import org.moboxmc.MoBoxGame.Lib.Bungee.BungeeLibProvider;
import org.moboxmc.MoBoxGame.Lib.Config.Config;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;
import org.moboxmc.MoBoxGame.Lib.Message.MessageService;
import org.moboxmc.MoBoxGame.Lib.Message.YamlMessageService;
import org.moboxmc.MoBoxGame.Lib.Platform.LibTask;
import org.moboxmc.MoBoxGame.Lib.Platform.PlatformAdapter;
import org.moboxmc.MoBoxGame.Lib.Protocol.MessageCodec;
import org.moboxmc.MoBoxGame.Lib.Protocol.MessageType;
import org.moboxmc.MoBoxGame.Lib.Protocol.NetworkMessage;
import org.moboxmc.MoBoxGame.Lib.Protocol.Payload.AuthFailurePayload;
import org.moboxmc.MoBoxGame.Lib.Protocol.Payload.AuthSuccessPayload;
import org.moboxmc.MoBoxGame.Lib.Protocol.ProtocolException;
import org.moboxmc.MoBoxGame.Lib.Util.TimeUtil;

import java.io.File;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

/**
 * MoBoxGame-Auth 主插件。
 *
 * 认证状态只保存在 Bungee 内存；账号密码哈希与登录失败计数保存在 MySQL。
 */
public final class MoBoxGameAuth extends Plugin {
    private static final long TICK_MILLIS = 1000L;
    private static final String LIB_PLUGIN_NAME = "MoBoxGame-Lib";
    private static final String PROXY_PLUGIN_NAME = "MoBoxGame-Proxy";

    private PlatformAdapter platform;
    private AuthConfigService configService;
    private MessageService messages;
    private LibApi lib;
    private volatile AuthSettings settings;
    private volatile AuthService authService;
    private volatile ServerRouter router;
    private volatile MassUnregisteredProtection protection;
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
            configService = new AuthConfigService(dataFolder.toPath());
            messages = new YamlMessageService(configService.getMessages());
            settings = AuthSettings.load(configService.getConfig());
            protection = createProtection(settings);
            lib = requireSharedLib();
            platform = lib.getPlatform();
            router = new ServerRouter(getProxy(),settings);
            initializeDatabase();
            registerCommandsAndListeners();
            startSessionTicker();
            log("console.starting");
            if (databaseReady) {
                log("console.ready",Placeholders.of(
                        "login-group",settings.getLoginGroup(),
                        "lobby-group",settings.getLobbyGroup()));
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
        if (platform != null) {
            log("console.stopped");
        }
        if (protection != null) {
            protection.clearAll();
        }
        sessions.clear();
        attemptLimiter.clear();
    }

    public boolean reloadPlugin() {
        try {
            configService.reload();
            messages = new YamlMessageService(configService.getMessages());
            AuthSettings newSettings = AuthSettings.load(configService.getConfig());
            MySqlSettings mysqlSettings = MySqlSettings.load(loadMySqlConfig());
            MySqlAccountRepository repository = new MySqlAccountRepository(mysqlSettings);
            repository.initSchema();
            AuthService newAuthService = new AuthService(newSettings,repository);
            this.settings = newSettings;
            this.authService = newAuthService;
            this.router = new ServerRouter(getProxy(),newSettings);
            this.protection = createProtection(newSettings);
            this.databaseReady = true;
            log("console.database-ready",Placeholders.of("table",repository.getTableName()));
            log("console.reloaded");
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
            log("console.database-ready",Placeholders.of("table",repository.getTableName()));
        } catch (Exception e) {
            this.databaseReady = false;
            log("console.database-failed");
            platformLoggerError("账号数据库初始化失败",e);
        }
    }

    private Config loadMySqlConfig() {
        Path path = getDataFolder().toPath().resolve("mysql.yml");
        AuthConfigService.copyResourceIfMissing(path,AuthConfigService.MYSQL_RESOURCE);
        return new YamlConfig(path);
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
        boolean massProtectionActive = isMassProtectionActive(now);
        for (ProxiedPlayer player : getProxy().getPlayers()) {
            AuthSession session = sessions.getOrStart(player.getUniqueId(),now);
            if (session == null || session.isExpired()) {
                continue;
            }
            if (session.isAuthenticated()) {
                retryLobbyIfNeeded(player,session,current,now,massProtectionActive);
                continue;
            }
            long joinedAt = session.getJoinedAt();
            if (current.isKickOnTimeout()
                    && now - joinedAt >= current.getSessionTimeoutSeconds() * 1000L) {
                expireSession(player,session);
                continue;
            }
            //这里只读取会话中的注册状态缓存，不在 ticker 中访问数据库。
            long reminderMillis = current.getReminderSeconds() * 1000L;
            if (session.getLastReminderAt() <= 0L
                    || now - session.getLastReminderAt() >= reminderMillis) {
                if (sendAuthenticationReminder(player)) {
                    session.markReminder(now);
                }
            }
        }
    }

    private void retryLobbyIfNeeded(ProxiedPlayer player, AuthSession session,
                                    AuthSettings current, long now, boolean massProtectionActive) {
        if (massProtectionActive) {
            return;
        }
        ServerInfo server = player.getServer() == null ? null : player.getServer().getInfo();
        if (server == null || !router.isLoginServer(server)) {
            return;
        }
        long retryMillis = current.getLobbyRetrySeconds() * 1000L;
        if (session.getLastLobbyRetryAt() > 0L
                && now - session.getLastLobbyRetryAt() < retryMillis) {
            return;
        }
        session.markLobbyRetry(now);
        routeAuthenticatedToLobby(player);
    }

    public void onAuthenticatedLoginFallback(ProxiedPlayer player) {
        if (player == null) {
            return;
        }
        AuthSession session = sessions.get(player.getUniqueId());
        if (session != null && session.isAuthenticated()) {
            if (isMassProtectionActive()) {
                sendMessage(player,"login.protection-lobby-required");
            } else {
                session.markLobbyRetry(System.currentTimeMillis());
            }
        }
    }

    private void routeAuthenticatedToLobby(final ProxiedPlayer player) {
        LobbyRoutePolicy.Owner owner = LobbyRoutePolicy.resolve(
                settings.getLobbyRouteMode(),
                isProxyInstalled());
        if (owner == LobbyRoutePolicy.Owner.PROXY) {
            notifyProxySuccess(player,null,owner);
            return;
        }
        if (owner == LobbyRoutePolicy.Owner.AUTH_FALLBACK) {
            ServerInfo lobby = router.chooseLobbyServer(player);
            if (lobby != null) {
                routeToLobbyLocally(player,lobby,false);
            }
        }
    }

    public MassUnregisteredProtection.Status massProtectionStatus() {
        MassUnregisteredProtection current = protection;
        return current == null ? null : current.status(System.currentTimeMillis());
    }

    public boolean isMassProtectionActive() {
        return isMassProtectionActive(System.currentTimeMillis());
    }

    private boolean isMassProtectionActive(long now) {
        MassUnregisteredProtection current = protection;
        return current != null && current.isActive(now);
    }

    public void recordMassUnregistered(ProxiedPlayer player) {
        if (player == null || protection == null) {
            return;
        }
        boolean justTriggered = protection.recordUnregistered(player.getUniqueId(),System.currentTimeMillis());
        if (justTriggered) {
            log("console.protection-triggered",Placeholders.of(
                    "count",protection.status(System.currentTimeMillis()).getUnregisteredCount(),
                    "threshold",settings.getMassUnregisteredTriggerCount()));
            notifyProtectionActivated();
        }
    }

    public void clearMassUnregistered(UUID playerId) {
        MassUnregisteredProtection current = protection;
        if (current != null) {
            current.clear(playerId);
        }
    }

    public void enableManualMassProtection() {
        MassUnregisteredProtection current = protection;
        if (current != null) {
            current.manualOn(System.currentTimeMillis());
            notifyProtectionActivated();
        }
    }

    public void disableManualMassProtection() {
        MassUnregisteredProtection current = protection;
        if (current != null) {
            current.manualOff();
        }
    }

    private void notifyProtectionActivated() {
        for (ProxiedPlayer player : getProxy().getPlayers()) {
            AuthSession session = sessions.get(player.getUniqueId());
            if (session == null || !session.isAuthenticated()) {
                continue;
            }
            ServerInfo current = player.getServer() == null ? null : player.getServer().getInfo();
            if (current != null && router.isLoginServer(current)) {
                sendMessage(player,"login.protection-lobby-required");
            }
        }
    }

    private MassUnregisteredProtection createProtection(AuthSettings source) {
        return new MassUnregisteredProtection(
                source.isMassUnregisteredProtectionEnabled(),
                source.getMassUnregisteredTriggerCount(),
                source.getMassUnregisteredWindowSeconds(),
                source.getMassUnregisteredCooldownSeconds());
    }

    public void onPlayerJoin(ProxiedPlayer player) {
        long now = System.currentTimeMillis();
        AuthSession session = sessions.start(player.getUniqueId(),now);
        ensureLoginServer(player);
        requestRegistrationState(player,session);
    }

    private void requestRegistrationState(final ProxiedPlayer player, final AuthSession session) {
        if (session == null || !session.beginRegistrationCheck()) {
            return;
        }
        final AuthService service = isDatabaseReady() ? authService : null;
        if (service == null) {
            finishRegistrationState(player,session,AuthSession.RegistrationState.UNAVAILABLE);
            return;
        }
        final String username = player.getName();
        platform.getScheduler().runAsync(new Runnable() {
            @Override
            public void run() {
                final AuthSession.RegistrationState state;
                try {
                    state = service.findAccount(username) == null
                            ? AuthSession.RegistrationState.UNREGISTERED
                            : AuthSession.RegistrationState.REGISTERED;
                } catch (Exception e) {
                    platformLoggerWarn("玩家 " + username + " 注册状态预查询失败");
                    platform.getScheduler().runSync(new Runnable() {
                        @Override
                        public void run() {
                            finishRegistrationState(player,session,AuthSession.RegistrationState.UNAVAILABLE);
                        }
                    });
                    return;
                }
                platform.getScheduler().runSync(new Runnable() {
                    @Override
                    public void run() {
                        finishRegistrationState(player,session,state);
                    }
                });
            }
        });
    }

    private void finishRegistrationState(final ProxiedPlayer player, AuthSession session,
                                         AuthSession.RegistrationState state) {
        if (!active || player == null || !player.isConnected() || session.isExpired()) {
            return;
        }
        if (session.finishRegistrationCheck(state)) {
            if (state == AuthSession.RegistrationState.UNREGISTERED) {
                recordMassUnregistered(player);
            } else if (state == AuthSession.RegistrationState.REGISTERED) {
                clearMassUnregistered(player.getUniqueId());
            }
            sendRegistrationPrompt(player,state);
            session.markReminder(System.currentTimeMillis());
        }
    }

    private void expireSession(ProxiedPlayer player, AuthSession session) {
        if (session == null || session.isExpired()) {
            return;
        }
        session.markExpired();
        attemptLimiter.remove(player.getUniqueId());
        clearMassUnregistered(player.getUniqueId());
        notifyProxyFailure(player,"SESSION_TIMEOUT",0L);
        log("console.session-timeout",Placeholders.of("player",player.getName()));
        player.disconnect(TextComponent.fromLegacyText(getMessages().get("login.timeout-kick")));
    }

    public void ensureLoginServer(final ProxiedPlayer player) {
        if (sessions.isAuthenticated(player.getUniqueId()) || isSessionExpired(player)) {
            return;
        }
        ServerInfo current = player.getServer() == null ? null : player.getServer().getInfo();
        if (current != null && router.isLoginServer(current)) {
            return;
        }
        final ServerInfo loginServer = router.chooseLoginServer(player);
        if (loginServer == null) {
            sendMessage(player,"login.no-login-server");
            return;
        }
        platform.getScheduler().runSyncLater(new Runnable() {
            @Override
            public void run() {
                if (!active || !player.isConnected() || sessions.isAuthenticated(player.getUniqueId())
                        || isSessionExpired(player)) {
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
        if (player == null || !player.isConnected() || isSessionExpired(player)) {
            return false;
        }
        long now = System.currentTimeMillis();
        sessions.setRegistrationState(player.getUniqueId(),AuthSession.RegistrationState.REGISTERED);
        clearMassUnregistered(player.getUniqueId());
        sessions.markAuthenticated(player.getUniqueId(),now);
        attemptLimiter.resetCooldown(player.getUniqueId());
        sendAuthStateSuccess(player);
        if (isMassProtectionActive(now)) {
            sendMessage(player,"login.protection-lobby-required");
            log("console.auth-success",Placeholders.of(
                    "player",player.getName(),
                    "route","protection-wait"));
            return true;
        }
        LobbyRoutePolicy.Owner owner = LobbyRoutePolicy.resolve(
                settings.getLobbyRouteMode(),
                isProxyInstalled());
        sessions.markLobbyRetry(player.getUniqueId(),now);
        if (owner == LobbyRoutePolicy.Owner.PROXY_MISSING) {
            sendMessage(player,successMessageKey);
            return failLobbyRoute(player,null,"proxy-missing");
        }
        if (owner == LobbyRoutePolicy.Owner.PROXY) {
            sendMessage(player,successMessageKey);
            if (!notifyProxySuccess(player,null,owner)) {
                sendMessage(player,"login.route-failed");
                log("console.route-failed",Placeholders.of(
                        "player",player.getName(),
                        "current",player.getServer() == null ? "-" : player.getServer().getInfo().getName(),
                        "target","-",
                        "reason","proxy-message-failed"));
            }
            log("console.auth-success",Placeholders.of(
                    "player",player.getName(),
                    "route",LobbyRoutePolicy.displayName(owner)));
            return true;
        }
        ServerInfo fallbackLobby = router.chooseLobbyServer(player);
        sendMessage(player,successMessageKey);
        log("console.auth-success",Placeholders.of(
                "player",player.getName(),
                "route",LobbyRoutePolicy.displayName(owner)));
        if (fallbackLobby == null) {
            sendMessage(player,"login.lobby-waiting",Placeholders.of(
                    "seconds",settings.getLobbyRetrySeconds()));
            return true;
        }
        routeToLobbyLocally(player,fallbackLobby,true);
        return true;
    }

    private void routeToLobbyLocally(final ProxiedPlayer player, final ServerInfo lobby,
                                     final boolean notifyFailure) {
        final String currentServer = player.getServer() == null ? "-" : player.getServer().getInfo().getName();
        player.connect(lobby,new Callback<Boolean>() {
            @Override
            public void done(Boolean result, Throwable error) {
                if (result != null && result.booleanValue()) {
                    return;
                }
                String reason = error == null ? "connect-failed" : error.getClass().getSimpleName();
                if (notifyFailure) {
                    log("console.route-failed",Placeholders.of(
                            "player",player.getName(),
                            "current",currentServer,
                            "target",lobby.getName(),
                            "reason",reason));
                    platform.getScheduler().runSync(new Runnable() {
                        @Override
                        public void run() {
                            if (player.isConnected()) {
                                sendMessage(player,"login.route-failed");
                            }
                        }
                    });
                } else {
                    platform.getLogger().debug("大厅静默重试失败：" + player.getName()
                            + " / " + lobby.getName() + " / " + reason);
                }
            }
        });
    }

    private boolean failLobbyRoute(ProxiedPlayer player, ServerInfo target, String reason) {
        sendMessage(player,"login.route-failed");
        log("console.route-failed",Placeholders.of(
                "player",player.getName(),
                "current",player.getServer() == null ? "-" : player.getServer().getInfo().getName(),
                "target",target == null ? "-" : target.getName(),
                "reason",reason));
        return false;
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
                    settings.getServerId(),
                    "proxy");
            message.getPayload().putAll(lib.getPayloadCodec().encode(payload));
            message.put("authServer",settings.getServerId());
            publishProxyMessage(player,message);
        } catch (ProtocolException e) {
            platformLoggerWarn("生成 AUTH_FAILURE 消息失败");
        }
    }

    private boolean notifyProxySuccess(ProxiedPlayer player, ServerInfo lobbyServer, LobbyRoutePolicy.Owner owner) {
        try {
            AuthSuccessPayload payload = new AuthSuccessPayload();
            payload.setPlayerUuid(player.getUniqueId());
            payload.setUsername(player.getName());
            payload.setServerId(player.getServer() == null ? "" : player.getServer().getInfo().getName());
            NetworkMessage message = NetworkMessage.create(
                    MessageType.AUTH_SUCCESS,
                    settings.getServerId(),
                    "proxy");
            message.getPayload().putAll(lib.getPayloadCodec().encode(payload));
            message.put("lobbyGroup",settings.getLobbyGroup());
            message.put("destinationServer",lobbyServer == null ? "" : lobbyServer.getName());
            message.put("authenticatedAt",System.currentTimeMillis());
            message.put("routeOwner",LobbyRoutePolicy.code(owner));
            return publishProxyMessage(player,message);
        } catch (ProtocolException e) {
            platformLoggerWarn("生成 AUTH_SUCCESS 消息失败");
            return false;
        }
    }

    /**
     * 同一 Bungee 进程内通过本地插件消息 Event 发布协议消息。
     *
     * 这样 MoBoxGame-Proxy 可以继续使用 Lib 的 MessageBus 监听 moboxgame:network，
     * 同时消息仍保留标准协议信封。
     */
    private boolean publishProxyMessage(ProxiedPlayer player, NetworkMessage message) {
        try {
            MessageCodec codec = lib.getMessageCodec();
            byte[] data = codec.encode(message);
            if (player.getServer() == null) {
                return false;
            }
            PluginMessageEvent event = new PluginMessageEvent(
                    player.getServer(),
                    player,
                    lib.getChannel(),
                    data);
            getProxy().getPluginManager().callEvent(event);
            return true;
        } catch (ProtocolException e) {
            platformLoggerWarn("发布跨服认证消息失败");
            return false;
        } catch (RuntimeException e) {
            platform.getLogger().error("发布跨服认证消息异常",e);
            return false;
        }
    }

    private void sendRegistrationPrompt(ProxiedPlayer player, AuthSession.RegistrationState state) {
        if (state == AuthSession.RegistrationState.REGISTERED) {
            sendMessage(player,"login.prompt-registered");
        } else if (state == AuthSession.RegistrationState.UNREGISTERED) {
            sendMessage(player,"login.prompt-unregistered");
        } else {
            sendMessage(player,"login.prompt-unavailable");
        }
    }

    public boolean sendAuthenticationReminder(ProxiedPlayer player) {
        if (player == null || !player.isConnected() || isSessionExpired(player)) {
            return false;
        }
        AuthSession session = sessions.get(player.getUniqueId());
        if (session == null || session.isAuthenticated()) {
            return false;
        }
        AuthSession.RegistrationState state = session.getRegistrationState();
        if (state == AuthSession.RegistrationState.REGISTERED) {
            sendMessage(player,"login.remind-registered");
        } else if (state == AuthSession.RegistrationState.UNREGISTERED) {
            sendMessage(player,"login.remind-unregistered");
        } else if (state == AuthSession.RegistrationState.UNAVAILABLE) {
            sendMessage(player,"login.remind-unavailable");
        } else {
            return false;
        }
        return true;
    }

    public void markRegistrationState(ProxiedPlayer player, AuthSession.RegistrationState state) {
        if (player == null || state == null) {
            return;
        }
        sessions.setRegistrationState(player.getUniqueId(),state);
        if (state == AuthSession.RegistrationState.REGISTERED) {
            clearMassUnregistered(player.getUniqueId());
        } else if (state == AuthSession.RegistrationState.UNREGISTERED) {
            recordMassUnregistered(player);
        }
    }

    private void sendAuthStateSuccess(ProxiedPlayer player) {
        Server server = player == null ? null : player.getServer();
        if (server == null) {
            platform.getLogger().debug("认证成功时玩家尚无后端服务器：" + (player == null ? "-" : player.getName()));
            return;
        }
        try {
            server.sendData(settings.getAuthStateChannel(),AuthStateProtocol.encodeAuthSuccessBytes(player.getUniqueId()));
        } catch (RuntimeException e) {
            platform.getLogger().warn("认证状态通知发送失败：" + player.getName() + " / " + e.getMessage());
        }
    }

    public void sendRestrictionNotice(ProxiedPlayer player) {
        if (player != null && player.isConnected()) {
            sendMessage(player,"login.server-restricted");
        }
    }

    public void sendMessage(CommandSender sender, String key) {
        if (sender != null) {
            sendRaw(sender,getMessages().prefix() + getMessages().get(key));
        }
    }

    public void sendMessage(CommandSender sender, String key, Map<String,?> placeholders) {
        if (sender != null) {
            sendRaw(sender,getMessages().prefix() + getMessages().get(key,placeholders));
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

    public void log(String key) {
        if (platform != null && messages != null) {
            platform.getLogger().info(getMessages().get(key));
        }
    }

    public void log(String key, Map<String,?> placeholders) {
        if (platform != null && messages != null) {
            platform.getLogger().info(getMessages().get(key,placeholders));
        }
    }

    private LibApi requireSharedLib() {
        Plugin libPlugin = getProxy().getPluginManager().getPlugin(LIB_PLUGIN_NAME);
        if (!(libPlugin instanceof BungeeLibProvider)) {
            throw new IllegalStateException("MoBoxGame-Lib 共享插件未加载");
        }
        LibApi shared = ((BungeeLibProvider) libPlugin).getLibApi();
        if (shared == null || !shared.isStarted()) {
            throw new IllegalStateException("MoBoxGame-Lib 尚未完成启用");
        }
        return shared;
    }

    private boolean isSessionExpired(ProxiedPlayer player) {
        AuthSession session = sessions.get(player.getUniqueId());
        return session != null && session.isExpired();
    }

    private boolean isProxyInstalled() {
        return getProxy().getPluginManager().getPlugin(PROXY_PLUGIN_NAME) != null;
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

    public LibApi getLib() {
        return lib;
    }

    public PlatformAdapter getPlatform() {
        return platform;
    }

    public MessageService getMessages() {
        return messages;
    }
}
