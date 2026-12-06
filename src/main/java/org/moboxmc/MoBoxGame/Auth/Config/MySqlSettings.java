package org.moboxmc.MoBoxGame.Auth.Config;

import org.moboxmc.MoBoxGame.Lib.Config.Config;
import org.moboxmc.MoBoxGame.Lib.Config.ConfigException;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.regex.Pattern;

/**
 * MySQL 配置快照。
 */
public final class MySqlSettings {
    private static final Pattern TABLE_PREFIX_PATTERN = Pattern.compile("^[A-Za-z0-9_]{0,32}$");
    private static final Pattern DATABASE_PATTERN = Pattern.compile("^[A-Za-z0-9_]+$");

    private final String host;
    private final int port;
    private final String database;
    private final String username;
    private final String password;
    private final String tablePrefix;
    private final int connectTimeoutMillis;
    private final int socketTimeoutMillis;
    private final boolean useSsl;
    private final String serverTimezone;
    private final boolean allowPublicKeyRetrieval;

    private MySqlSettings(Builder builder) {
        this.host = builder.host;
        this.port = builder.port;
        this.database = builder.database;
        this.username = builder.username;
        this.password = builder.password;
        this.tablePrefix = builder.tablePrefix;
        this.connectTimeoutMillis = builder.connectTimeoutMillis;
        this.socketTimeoutMillis = builder.socketTimeoutMillis;
        this.useSsl = builder.useSsl;
        this.serverTimezone = builder.serverTimezone;
        this.allowPublicKeyRetrieval = builder.allowPublicKeyRetrieval;
    }

    public static MySqlSettings load(Config config) {
        if (config == null) {
            throw new ConfigException("MySQL 配置不能为空");
        }
        String host = requireText(config.getString("database.host", "127.0.0.1"), "database.host");
        int port = config.getInt("database.port", 3306);
        if (port < 1 || port > 65535) {
            throw new ConfigException("database.port 必须在 1 到 65535 之间");
        }
        String database = requireText(config.getString("database.name", "moboxgame"), "database.name");
        if (!DATABASE_PATTERN.matcher(database).matches()) {
            throw new ConfigException("database.name 只允许字母、数字和下划线");
        }
        String username = requireText(config.getString("database.username", "moboxgame"), "database.username");
        String password = config.getString("database.password", "");
        String tablePrefix = config.getString("database.table-prefix", "mg_");
        if (!TABLE_PREFIX_PATTERN.matcher(tablePrefix).matches()) {
            throw new ConfigException("database.table-prefix 只允许字母、数字和下划线，且最多 32 位");
        }
        int connectTimeout = config.getInt("database.connect-timeout-millis", 5000);
        int socketTimeout = config.getInt("database.socket-timeout-millis", 10000);
        if (connectTimeout < 1000 || connectTimeout > 120000) {
            throw new ConfigException("database.connect-timeout-millis 必须在 1000 到 120000 之间");
        }
        if (socketTimeout < 1000 || socketTimeout > 300000) {
            throw new ConfigException("database.socket-timeout-millis 必须在 1000 到 300000 之间");
        }
        Builder builder = new Builder();
        builder.host = host;
        builder.port = port;
        builder.database = database;
        builder.username = username;
        builder.password = password;
        builder.tablePrefix = tablePrefix;
        builder.connectTimeoutMillis = connectTimeout;
        builder.socketTimeoutMillis = socketTimeout;
        builder.useSsl = config.getBoolean("database.use-ssl", false);
        builder.serverTimezone = requireText(config.getString("database.server-timezone", "Asia/Shanghai"), "database.server-timezone");
        builder.allowPublicKeyRetrieval = config.getBoolean("database.allow-public-key-retrieval", true);
        return new MySqlSettings(builder);
    }

    private static String requireText(String value, String name) {
        if (value == null || value.trim().isEmpty()) {
            throw new ConfigException(name + " 不能为空");
        }
        return value.trim();
    }

    public String getJdbcUrl() {
        return "jdbc:mysql://" + host + ":" + port + "/" + database
                + "?useUnicode=true"
                + "&characterEncoding=UTF-8"
                + "&useSSL=" + useSsl
                + "&serverTimezone=" + encode(serverTimezone)
                + "&allowPublicKeyRetrieval=" + allowPublicKeyRetrieval
                + "&connectTimeout=" + connectTimeoutMillis
                + "&socketTimeout=" + socketTimeoutMillis
                + "&tcpKeepAlive=true";
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return value;
        }
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getDatabase() {
        return database;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public String getTablePrefix() {
        return tablePrefix;
    }

    public String getAccountTableName() {
        return tablePrefix + "auth_account";
    }

    public int getConnectTimeoutMillis() {
        return connectTimeoutMillis;
    }

    public int getSocketTimeoutMillis() {
        return socketTimeoutMillis;
    }

    public boolean isUseSsl() {
        return useSsl;
    }

    public String getServerTimezone() {
        return serverTimezone;
    }

    public boolean isAllowPublicKeyRetrieval() {
        return allowPublicKeyRetrieval;
    }

    private static class Builder {
        private String host;
        private int port;
        private String database;
        private String username;
        private String password;
        private String tablePrefix;
        private int connectTimeoutMillis;
        private int socketTimeoutMillis;
        private boolean useSsl;
        private String serverTimezone;
        private boolean allowPublicKeyRetrieval;
    }
}