package org.moboxmc.MoBoxGame.Auth.Config;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Lib.Config.Config;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AuthSettingsTest {
    @Test
    public void loadsBundledConfig() throws Exception {
        Config config = load("moboxgame/auth/config.yml");
        assertTrue(config.contains("config-version"));
        assertFalse(config.contains("configVersion"));
        AuthSettings settings = AuthSettings.load(config);
        assertEquals(1,settings.getConfigVersion());
        assertEquals("auth-proxy",settings.getServerId());
        assertEquals(310000,settings.getPbkdf2Iterations());
        assertEquals(5,settings.getMaxFailedAttempts());
        assertEquals(300L,settings.getLockSeconds());
        assertEquals(3L,settings.getReminderSeconds());
        assertEquals(10L,settings.getLobbyRetrySeconds());
        assertTrue(settings.isMassUnregisteredProtectionEnabled());
        assertEquals(20,settings.getMassUnregisteredTriggerCount());
        assertEquals(60L,settings.getMassUnregisteredWindowSeconds());
        assertEquals(300L,settings.getMassUnregisteredCooldownSeconds());
        assertEquals("moboxgame:authstate",settings.getAuthStateChannel());
        assertTrue(settings.getLoginServers().contains("Login-01"));
        assertTrue(settings.getLobbyServers().contains("Lobby-01"));
        assertEquals(AuthSettings.LobbySelection.LEAST_PLAYERS,settings.getLobbySelection());
        assertEquals(AuthSettings.LobbyRouteMode.AUTO,settings.getLobbyRouteMode());
    }

    @Test
    public void loadsBundledMysqlConfig() throws Exception {
        MySqlSettings settings = MySqlSettings.load(load("moboxgame/auth/mysql.yml"));
        assertEquals("mg_auth_account",settings.getAccountTableName());
        assertTrue(settings.getJdbcUrl().startsWith("jdbc:mysql://127.0.0.1:3306/moboxgame?"));
    }

    private Config load(String resource) throws Exception {
        Path path = Files.createTempFile("moboxgame-auth-", ".yml");
        try {
            InputStream input = getClass().getClassLoader().getResourceAsStream(resource);
            if (input == null) {
                throw new IllegalStateException("缺少测试资源：" + resource);
            }
            try {
                Files.copy(input,path,StandardCopyOption.REPLACE_EXISTING);
            } finally {
                input.close();
            }
            return new YamlConfig(path);
        } finally {
            Files.deleteIfExists(path);
        }
    }
}
