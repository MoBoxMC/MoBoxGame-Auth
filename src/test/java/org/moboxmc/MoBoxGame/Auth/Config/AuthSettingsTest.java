package org.moboxmc.MoBoxGame.Auth.Config;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Lib.Config.Config;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AuthSettingsTest {
    @Test
    public void loadsBundledConfig() throws Exception {
        Config config = load("auth/config.yml");
        AuthSettings settings = AuthSettings.load(config);
        assertEquals("auth-proxy",settings.getServerId());
        assertEquals(310000,settings.getPbkdf2Iterations());
        assertEquals(5,settings.getMaxFailedAttempts());
        assertEquals(300L,settings.getLockSeconds());
        assertTrue(settings.getLoginServers().contains("Login-01"));
        assertTrue(settings.getLobbyServers().contains("Lobby-01"));
        assertEquals(AuthSettings.LobbySelection.LEAST_PLAYERS,settings.getLobbySelection());
    }

    @Test
    public void loadsBundledMysqlConfig() throws Exception {
        MySqlSettings settings = MySqlSettings.load(load("auth/mysql.yml"));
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
            return new YamlConfig(path,new Yaml(new SafeConstructor(new LoaderOptions())));
        } finally {
            Files.deleteIfExists(path);
        }
    }
}