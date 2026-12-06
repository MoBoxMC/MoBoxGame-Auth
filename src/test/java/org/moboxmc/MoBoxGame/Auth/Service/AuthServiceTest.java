package org.moboxmc.MoBoxGame.Auth.Service;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Auth.Config.AuthSettings;
import org.moboxmc.MoBoxGame.Auth.Database.AccountRepository;
import org.moboxmc.MoBoxGame.Auth.Model.Account;
import org.moboxmc.MoBoxGame.Auth.Model.FailureRecord;
import org.moboxmc.MoBoxGame.Auth.Security.PasswordHasher;
import org.moboxmc.MoBoxGame.Lib.Config.MapConfig;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.assertEquals;

public class AuthServiceTest {
    private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    public void locksAfterConfiguredFailuresAndAllowsAfterExpiry() throws Exception {
        AuthSettings settings = settings();
        PasswordHasher hasher = new PasswordHasher(
                settings.getPbkdf2Iterations(),
                settings.getPbkdf2SaltBytes(),
                settings.getPbkdf2KeyLengthBits());
        FakeRepository repository = new FakeRepository(new Account(
                1L,
                PLAYER_ID.toString(),
                "Player_01",
                hasher.hash("Example123"),
                0,
                0L,
                0L));
        AuthService service = new AuthService(settings,repository);

        AuthService.LoginResult first = service.login("Player_01",PLAYER_ID,"Wrong123","127.0.0.1",1000L);
        assertEquals(AuthService.LoginResult.Status.WRONG_PASSWORD,first.getStatus());
        assertEquals(1,first.getRemainingAttempts());

        AuthService.LoginResult second = service.login("Player_01",PLAYER_ID,"Wrong123","127.0.0.1",2000L);
        assertEquals(AuthService.LoginResult.Status.LOCKED,second.getStatus());

        AuthService.LoginResult locked = service.login("Player_01",PLAYER_ID,"Example123","127.0.0.1",3000L);
        assertEquals(AuthService.LoginResult.Status.LOCKED,locked.getStatus());

        AuthService.LoginResult success = service.login("Player_01",PLAYER_ID,"Example123","127.0.0.1",70000L);
        assertEquals(AuthService.LoginResult.Status.SUCCESS,success.getStatus());
    }

    @Test
    public void rejectsDifferentUuid() throws Exception {
        AuthSettings settings = settings();
        PasswordHasher hasher = new PasswordHasher(
                settings.getPbkdf2Iterations(),
                settings.getPbkdf2SaltBytes(),
                settings.getPbkdf2KeyLengthBits());
        FakeRepository repository = new FakeRepository(new Account(
                1L,
                "00000000-0000-0000-0000-000000000002",
                "Player_01",
                hasher.hash("Example123"),
                0,
                0L,
                0L));
        AuthService service = new AuthService(settings,repository);
        AuthService.LoginResult result = service.login("Player_01",PLAYER_ID,"Example123","127.0.0.1",1000L);
        assertEquals(AuthService.LoginResult.Status.BINDING_MISMATCH,result.getStatus());
    }

    private AuthSettings settings() {
        Map<String,Object> root = new LinkedHashMap<String,Object>();
        root.put("identity",map("server-id","auth-test"));
        root.put("security",map(
                "username",map("min-length",3,"max-length",16),
                "password",map("min-length",6,"max-length",64,"require-letter-and-digit",true,"deny-same-as-username",true),
                "pbkdf2",map("iterations",100000,"salt-bytes",16,"key-length-bits",256),
                "login",map("max-failed-attempts",2,"lock-seconds",60,"cooldown-millis",0),
                "register",map("cooldown-millis",0)));
        root.put("sessions",map("timeout-seconds",300,"reminder-seconds",15,"kick-on-timeout",true));
        root.put("routing",map(
                "login-group","Login",
                "login-servers",Arrays.asList("Login-01"),
                "lobby-group","Lobby",
                "lobby-servers",Arrays.asList("Lobby-01"),
                "lobby-selection","LEAST_PLAYERS"));
        return AuthSettings.load(new MapConfig(root));
    }

    private Map<String,Object> map(Object... values) {
        Map<String,Object> result = new LinkedHashMap<String,Object>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            result.put(String.valueOf(values[i]),values[i + 1]);
        }
        return result;
    }

    private static class FakeRepository implements AccountRepository {
        private Account account;

        private FakeRepository(Account account) {
            this.account = account;
        }

        @Override
        public void initSchema() {
        }

        @Override
        public String getTableName() {
            return "mg_auth_account";
        }

        @Override
        public Account findByUsername(String username) {
            return account != null && account.getUsername().equalsIgnoreCase(username) ? account : null;
        }

        @Override
        public boolean create(String username, UUID playerUuid, String passwordHash, long now) {
            if (account != null) {
                return false;
            }
            account = new Account(1L,playerUuid.toString(),username,passwordHash,0,0L,0L);
            return true;
        }

        @Override
        public FailureRecord recordFailure(long accountId, int maxFailedAttempts, long lockMillis, long now) {
            int attempts = account.getFailedAttempts();
            long lockedUntil = account.getLockedUntil();
            if (lockedUntil > 0L && lockedUntil <= now && attempts >= maxFailedAttempts) {
                attempts = 0;
            }
            attempts++;
            lockedUntil = attempts >= maxFailedAttempts ? now + lockMillis : 0L;
            account = copy(account,attempts,lockedUntil,account.getLastLoginAt(),account.getUuid());
            return new FailureRecord(attempts,lockedUntil);
        }

        @Override
        public void resetFailures(long accountId, long now) {
            account = copy(account,0,0L,account.getLastLoginAt(),account.getUuid());
        }

        @Override
        public void markLogin(long accountId, UUID playerUuid, String ip, long now) {
            account = copy(account,0,0L,now,account.getUuid() == null ? playerUuid.toString() : account.getUuid());
        }

        @Override
        public void updatePassword(long accountId, String passwordHash, long now) {
            account = new Account(account.getId(),account.getUuid(),account.getUsername(),passwordHash,0,0L,account.getLastLoginAt());
        }

        @Override
        public void unbind(long accountId, long now) {
            account = copy(account,0,0L,account.getLastLoginAt(),null);
        }

        private Account copy(Account source, int failures, long lockedUntil, long lastLoginAt, String uuid) {
            return new Account(source.getId(),uuid,source.getUsername(),source.getPasswordHash(),failures,lockedUntil,lastLoginAt);
        }
    }
}
