package org.moboxmc.MoBoxGame.Auth.Database;

import org.moboxmc.MoBoxGame.Auth.Model.Account;
import org.moboxmc.MoBoxGame.Auth.Model.FailureRecord;

import java.sql.SQLException;
import java.util.UUID;

/**
 * 账号持久化接口。
 */
public interface AccountRepository {
    void initSchema() throws SQLException;

    String getTableName();

    Account findByUsername(String username) throws SQLException;

    boolean create(String username, UUID playerUuid, String passwordHash, long now) throws SQLException;

    FailureRecord recordFailure(long accountId, int maxFailedAttempts, long lockMillis, long now) throws SQLException;

    void resetFailures(long accountId, long now) throws SQLException;

    void markLogin(long accountId, UUID playerUuid, String ip, long now) throws SQLException;

    void updatePassword(long accountId, String passwordHash, long now) throws SQLException;

    void unbind(long accountId, long now) throws SQLException;
}