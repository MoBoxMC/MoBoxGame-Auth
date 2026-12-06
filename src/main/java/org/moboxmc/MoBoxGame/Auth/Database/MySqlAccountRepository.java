package org.moboxmc.MoBoxGame.Auth.Database;

import org.moboxmc.MoBoxGame.Auth.Config.MySqlSettings;
import org.moboxmc.MoBoxGame.Auth.Model.Account;
import org.moboxmc.MoBoxGame.Auth.Model.FailureRecord;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.Locale;
import java.util.UUID;

/**
 * MySQL 账号仓库。
 *
 * 所有 SQL 都使用 PreparedStatement；唯一拼接的标识符是经过严格校验的表名。
 */
public final class MySqlAccountRepository implements AccountRepository {
    private final MySqlConnectionFactory connections;
    private final String tableName;

    public MySqlAccountRepository(MySqlSettings settings) throws SQLException {
        if (settings == null) {
            throw new IllegalArgumentException("MySQL 配置不能为空");
        }
        this.connections = new MySqlConnectionFactory(settings);
        this.tableName = settings.getAccountTableName();
    }

    @Override
    public void initSchema() throws SQLException {
        String sql = "CREATE TABLE IF NOT EXISTS `" + tableName + "` ("
                + "`id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,"
                + "`uuid` CHAR(36) NULL,"
                + "`username` VARCHAR(16) NOT NULL,"
                + "`username_lower` VARCHAR(16) NOT NULL,"
                + "`password_hash` VARCHAR(255) NOT NULL,"
                + "`failed_attempts` INT NOT NULL DEFAULT 0,"
                + "`locked_until` BIGINT NULL,"
                + "`created_at` BIGINT NOT NULL,"
                + "`last_login_at` BIGINT NULL,"
                + "`last_ip` VARCHAR(45) NULL,"
                + "`updated_at` BIGINT NOT NULL,"
                + "PRIMARY KEY (`id`),"
                + "UNIQUE KEY `uk_auth_username` (`username_lower`),"
                + "UNIQUE KEY `uk_auth_uuid` (`uuid`),"
                + "KEY `idx_auth_locked_until` (`locked_until`)"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci";
        Connection connection = connections.open();
        try {
            Statement statement = connection.createStatement();
            try {
                statement.execute(sql);
            } finally {
                statement.close();
            }
        } finally {
            connection.close();
        }
    }

    @Override
    public String getTableName() {
        return tableName;
    }

    @Override
    public Account findByUsername(String username) throws SQLException {
        String sql = "SELECT `id`,`uuid`,`username`,`password_hash`,`failed_attempts`,`locked_until`,`last_login_at`"
                + " FROM `" + tableName + "` WHERE `username_lower` = ? LIMIT 1";
        Connection connection = connections.open();
        try {
            PreparedStatement statement = connection.prepareStatement(sql);
            try {
                statement.setString(1,normalize(username));
                ResultSet result = statement.executeQuery();
                try {
                    if (!result.next()) {
                        return null;
                    }
                    long lockedUntil = result.getLong("locked_until");
                    if (result.wasNull()) {
                        lockedUntil = 0L;
                    }
                    long lastLoginAt = result.getLong("last_login_at");
                    if (result.wasNull()) {
                        lastLoginAt = 0L;
                    }
                    return new Account(
                            result.getLong("id"),
                            result.getString("uuid"),
                            result.getString("username"),
                            result.getString("password_hash"),
                            result.getInt("failed_attempts"),
                            lockedUntil,
                            lastLoginAt);
                } finally {
                    result.close();
                }
            } finally {
                statement.close();
            }
        } finally {
            connection.close();
        }
    }

    @Override
    public boolean create(String username, UUID playerUuid, String passwordHash, long now) throws SQLException {
        String sql = "INSERT INTO `" + tableName + "`"
                + " (`uuid`,`username`,`username_lower`,`password_hash`,`failed_attempts`,`locked_until`,`created_at`,`updated_at`)"
                + " VALUES (?,?,?,?,0,NULL,?,?)";
        Connection connection = connections.open();
        try {
            PreparedStatement statement = connection.prepareStatement(sql);
            try {
                if (playerUuid == null) {
                    statement.setNull(1,Types.CHAR);
                } else {
                    statement.setString(1,playerUuid.toString());
                }
                statement.setString(2,username);
                statement.setString(3,normalize(username));
                statement.setString(4,passwordHash);
                statement.setLong(5,now);
                statement.setLong(6,now);
                return statement.executeUpdate() == 1;
            } finally {
                statement.close();
            }
        } catch (SQLException e) {
            if (isConstraintViolation(e)) {
                return false;
            }
            throw e;
        } finally {
            connection.close();
        }
    }

    @Override
    public FailureRecord recordFailure(long accountId, int maxFailedAttempts, long lockMillis, long now) throws SQLException {
        Connection connection = connections.open();
        try {
            connection.setAutoCommit(false);
            int currentAttempts = 0;
            long currentLockedUntil = 0L;
            PreparedStatement select = connection.prepareStatement(
                    "SELECT `failed_attempts`,`locked_until` FROM `" + tableName + "` WHERE `id` = ? FOR UPDATE");
            try {
                select.setLong(1,accountId);
                ResultSet result = select.executeQuery();
                try {
                    if (!result.next()) {
                        throw new SQLException("账号记录不存在");
                    }
                    currentAttempts = result.getInt("failed_attempts");
                    currentLockedUntil = result.getLong("locked_until");
                    if (result.wasNull()) {
                        currentLockedUntil = 0L;
                    }
                } finally {
                    result.close();
                }
            } finally {
                select.close();
            }
            if (currentLockedUntil > 0L && currentLockedUntil <= now && currentAttempts >= maxFailedAttempts) {
                currentAttempts = 0;
            }
            int nextAttempts = currentAttempts + 1;
            long nextLockedUntil = 0L;
            if (nextAttempts >= maxFailedAttempts) {
                nextLockedUntil = now + lockMillis;
            }
            PreparedStatement update = connection.prepareStatement(
                    "UPDATE `" + tableName + "` SET `failed_attempts` = ?, `locked_until` = ?, `updated_at` = ? WHERE `id` = ?");
            try {
                update.setInt(1,nextAttempts);
                if (nextLockedUntil <= 0L) {
                    update.setNull(2,Types.BIGINT);
                } else {
                    update.setLong(2,nextLockedUntil);
                }
                update.setLong(3,now);
                update.setLong(4,accountId);
                update.executeUpdate();
            } finally {
                update.close();
            }
            connection.commit();
            return new FailureRecord(nextAttempts,nextLockedUntil);
        } catch (SQLException e) {
            try {
                connection.rollback();
            } catch (SQLException ignored) {
                //保留原始数据库异常
            }
            throw e;
        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException ignored) {
                //连接即将关闭
            }
            connection.close();
        }
    }

    @Override
    public void resetFailures(long accountId, long now) throws SQLException {
        executeUpdate("UPDATE `" + tableName + "` SET `failed_attempts` = 0, `locked_until` = NULL, `updated_at` = ? WHERE `id` = ?",
                new ParameterSetter() {
                    @Override
                    public void set(PreparedStatement statement) throws SQLException {
                        statement.setLong(1,now);
                        statement.setLong(2,accountId);
                    }
                });
    }

    @Override
    public void markLogin(long accountId, UUID playerUuid, String ip, long now) throws SQLException {
        String sql = "UPDATE `" + tableName + "` SET `uuid` = COALESCE(`uuid`, ?),"
                + " `last_login_at` = ?, `last_ip` = ?, `failed_attempts` = 0, `locked_until` = NULL, `updated_at` = ?"
                + " WHERE `id` = ?";
        executeUpdate(sql, new ParameterSetter() {
            @Override
            public void set(PreparedStatement statement) throws SQLException {
                if (playerUuid == null) {
                    statement.setNull(1,Types.CHAR);
                } else {
                    statement.setString(1,playerUuid.toString());
                }
                statement.setLong(2,now);
                if (ip == null) {
                    statement.setNull(3,Types.VARCHAR);
                } else {
                    statement.setString(3,ip);
                }
                statement.setLong(4,now);
                statement.setLong(5,accountId);
            }
        });
    }

    @Override
    public void updatePassword(final long accountId, final String passwordHash, final long now) throws SQLException {
        String sql = "UPDATE `" + tableName + "` SET `password_hash` = ?, `failed_attempts` = 0,"
                + " `locked_until` = NULL, `updated_at` = ? WHERE `id` = ?";
        executeUpdate(sql, new ParameterSetter() {
            @Override
            public void set(PreparedStatement statement) throws SQLException {
                statement.setString(1,passwordHash);
                statement.setLong(2,now);
                statement.setLong(3,accountId);
            }
        });
    }

    @Override
    public void unbind(final long accountId, final long now) throws SQLException {
        String sql = "UPDATE `" + tableName + "` SET `uuid` = NULL, `failed_attempts` = 0,"
                + " `locked_until` = NULL, `updated_at` = ? WHERE `id` = ?";
        executeUpdate(sql, new ParameterSetter() {
            @Override
            public void set(PreparedStatement statement) throws SQLException {
                statement.setLong(1,now);
                statement.setLong(2,accountId);
            }
        });
    }

    private void executeUpdate(String sql, ParameterSetter setter) throws SQLException {
        Connection connection = connections.open();
        try {
            PreparedStatement statement = connection.prepareStatement(sql);
            try {
                setter.set(statement);
                statement.executeUpdate();
            } finally {
                statement.close();
            }
        } finally {
            connection.close();
        }
    }

    private boolean isConstraintViolation(SQLException exception) {
        String state = exception.getSQLState();
        return state != null && state.startsWith("23");
    }

    private String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    private interface ParameterSetter {
        void set(PreparedStatement statement) throws SQLException;
    }
}