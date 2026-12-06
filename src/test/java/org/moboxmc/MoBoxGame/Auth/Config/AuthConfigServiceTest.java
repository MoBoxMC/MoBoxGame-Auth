package org.moboxmc.MoBoxGame.Auth.Config;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertTrue;

public class AuthConfigServiceTest {
    @Rule
    public final TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void releasesAuthOwnedResourcesThroughAuthClassLoader() throws Exception {
        Path dataFolder = temporaryFolder.getRoot().toPath();
        AuthConfigService service = new AuthConfigService(dataFolder);
        assertTrue(Files.exists(dataFolder.resolve("config.yml")));
        assertTrue(Files.exists(dataFolder.resolve("messages.yml")));
        assertTrue(service.getConfig().contains("config-version"));
        assertTrue(service.getMessages().contains("prefix"));
        Path mysql = dataFolder.resolve("mysql.yml");
        assertTrue(AuthConfigService.copyResourceIfMissing(mysql,AuthConfigService.MYSQL_RESOURCE));
        assertTrue(Files.exists(mysql));
        service.reload();
    }
}