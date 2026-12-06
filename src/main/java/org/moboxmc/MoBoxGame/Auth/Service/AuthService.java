package org.moboxmc.MoBoxGame.Auth.Service;

import org.moboxmc.MoBoxGame.Auth.Config.AuthSettings;
import org.moboxmc.MoBoxGame.Auth.Database.AccountRepository;
import org.moboxmc.MoBoxGame.Auth.Model.Account;
import org.moboxmc.MoBoxGame.Auth.Model.FailureRecord;
import org.moboxmc.MoBoxGame.Auth.Security.PasswordHasher;

import java.sql.SQLException;
import java.util.UUID;

/**
 * 账号业务服务。
 *
 * 该对象只持有一次配置与仓库快照；重载时由主插件整体替换。
 */
public final class AuthService {
    public static class RegistrationResult {
        public enum Status {
            REGISTERED,
            DUPLICATE,
            INVALID_USERNAME
        }

        private final Status status;

        private RegistrationResult(Status status) {
            this.status = status;
        }

        public Status getStatus() {
            return status;
        }
    }

    public static class LoginResult {
        public enum Status {
            SUCCESS,
            NOT_REGISTERED,
            WRONG_PASSWORD,
            LOCKED,
            BINDING_MISMATCH
        }

        private final Status status;
        private final Account account;
        private final int remainingAttempts;
        private final long retryAfterMillis;

        private LoginResult(Status status, Account account, int remainingAttempts, long retryAfterMillis) {
            this.status = status;
            this.account = account;
            this.remainingAttempts = remainingAttempts;
            this.retryAfterMillis = retryAfterMillis;
        }

        public Status getStatus() {
            return status;
        }

        public Account getAccount() {
            return account;
        }

        public int getRemainingAttempts() {
            return remainingAttempts;
        }

        public long getRetryAfterMillis() {
            return retryAfterMillis;
        }
    }

    private final AuthSettings settings;
    private final AccountRepository repository;
    private final PasswordHasher passwordHasher;

    public AuthService(AuthSettings settings, AccountRepository repository) {
        if (settings == null || repository == null) {
            throw new IllegalArgumentException("认证服务依赖不能为空");
        }
        this.settings = settings;
        this.repository = repository;
        this.passwordHasher = new PasswordHasher(
                settings.getPbkdf2Iterations(),
                settings.getPbkdf2SaltBytes(),
                settings.getPbkdf2KeyLengthBits());
    }

    public RegistrationResult register(String username, UUID playerUuid, String password, long now) throws SQLException {
        if (!settings.getUsernamePolicy().isValid(username)) {
            return new RegistrationResult(RegistrationResult.Status.INVALID_USERNAME);
        }
        Account existing = repository.findByUsername(username);
        if (existing != null) {
            return new RegistrationResult(RegistrationResult.Status.DUPLICATE);
        }
        String passwordHash = passwordHasher.hash(password);
        if (!repository.create(username,playerUuid,passwordHash,now)) {
            Account raced = repository.findByUsername(username);
            if (raced != null) {
                return new RegistrationResult(RegistrationResult.Status.DUPLICATE);
            }
            throw new SQLException("创建账号失败：唯一约束冲突");
        }
        return new RegistrationResult(RegistrationResult.Status.REGISTERED);
    }

    public LoginResult login(String username, UUID playerUuid, String password, String ip, long now) throws SQLException {
        Account account = repository.findByUsername(username);
        if (account == null) {
            return loginResult(LoginResult.Status.NOT_REGISTERED,null,0,0L);
        }
        if (account.isLocked(now)) {
            return loginResult(LoginResult.Status.LOCKED,account,0,account.getLockedUntil() - now);
        }
        if (account.getLockedUntil() > 0L && account.getLockedUntil() <= now) {
            repository.resetFailures(account.getId(),now);
        }
        if (!isSameUuid(account.getUuid(),playerUuid)) {
            return loginResult(LoginResult.Status.BINDING_MISMATCH,account,0,0L);
        }
        if (!passwordHasher.verify(password,account.getPasswordHash())) {
            FailureRecord failure = repository.recordFailure(
                    account.getId(),
                    settings.getMaxFailedAttempts(),
                    settings.getLockSeconds() * 1000L,
                    now);
            if (failure.getLockedUntil() > now) {
                return loginResult(LoginResult.Status.LOCKED,account,0,failure.getLockedUntil() - now);
            }
            int remaining = Math.max(0,settings.getMaxFailedAttempts() - failure.getFailedAttempts());
            return loginResult(LoginResult.Status.WRONG_PASSWORD,account,remaining,0L);
        }
        if (passwordHasher.needsUpgrade(account.getPasswordHash())) {
            repository.updatePassword(account.getId(),passwordHasher.hash(password),now);
        }
        repository.markLogin(account.getId(),playerUuid,ip,now);
        Account refreshed = new Account(
                account.getId(),
                account.getUuid() == null ? playerUuid.toString() : account.getUuid(),
                account.getUsername(),
                account.getPasswordHash(),
                0,
                0L,
                now);
        return loginResult(LoginResult.Status.SUCCESS,refreshed,0,0L);
    }

    public Account findAccount(String username) throws SQLException {
        return repository.findByUsername(username);
    }

    public boolean resetPassword(String username, String newPassword, long now) throws SQLException {
        Account account = repository.findByUsername(username);
        if (account == null) {
            return false;
        }
        repository.updatePassword(account.getId(),passwordHasher.hash(newPassword),now);
        return true;
    }

    public boolean unbind(String username, long now) throws SQLException {
        Account account = repository.findByUsername(username);
        if (account == null) {
            return false;
        }
        repository.unbind(account.getId(),now);
        return true;
    }

    public String getTableName() {
        return repository.getTableName();
    }

    private boolean isSameUuid(String storedUuid, UUID playerUuid) {
        if (storedUuid == null || storedUuid.trim().isEmpty()) {
            return playerUuid != null;
        }
        return playerUuid != null && storedUuid.equalsIgnoreCase(playerUuid.toString());
    }

    private LoginResult loginResult(LoginResult.Status status, Account account, int remainingAttempts, long retryAfterMillis) {
        return new LoginResult(status,account,remainingAttempts,retryAfterMillis);
    }
}