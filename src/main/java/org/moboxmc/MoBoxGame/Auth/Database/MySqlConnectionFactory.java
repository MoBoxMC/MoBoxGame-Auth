package org.moboxmc.MoBoxGame.Auth.Database;

import com.mysql.cj.jdbc.Driver;
import org.moboxmc.MoBoxGame.Auth.Config.MySqlSettings;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

/**
 * 每次读写独立获取 JDBC 连接。
 *
 * 第一版不引入连接池，避免把连接池实现和生命周期问题带进 Bungee 插件；所有调用点都必须
 * 使用 try-with-resources 关闭连接。MySQL 驱动在最终 jar 中被重定位，避免与代理端其他插件冲突。
 */
public final class MySqlConnectionFactory {
    private final Driver driver;
    private final String jdbcUrl;
    private final Properties properties;

    public MySqlConnectionFactory(MySqlSettings settings) throws SQLException {
        if (settings == null) {
            throw new IllegalArgumentException("MySQL 配置不能为空");
        }
        this.driver = new Driver();
        this.jdbcUrl = settings.getJdbcUrl();
        this.properties = new Properties();
        this.properties.setProperty("user",settings.getUsername());
        this.properties.setProperty("password",settings.getPassword());
        this.properties.setProperty("useUnicode","true");
        this.properties.setProperty("characterEncoding","UTF-8");
        this.properties.setProperty("useSSL",String.valueOf(settings.isUseSsl()));
        this.properties.setProperty("allowPublicKeyRetrieval",String.valueOf(settings.isAllowPublicKeyRetrieval()));
        this.properties.setProperty("serverTimezone",settings.getServerTimezone());
        this.properties.setProperty("connectTimeout",String.valueOf(settings.getConnectTimeoutMillis()));
        this.properties.setProperty("socketTimeout",String.valueOf(settings.getSocketTimeoutMillis()));
    }

    public Connection open() throws SQLException {
        Properties copy = new Properties();
        copy.putAll(properties);
        Connection connection = driver.connect(jdbcUrl,copy);
        if (connection == null) {
            throw new SQLException("MySQL 驱动拒绝连接配置");
        }
        return connection;
    }
}