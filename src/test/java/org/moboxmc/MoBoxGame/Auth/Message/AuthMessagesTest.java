package org.moboxmc.MoBoxGame.Auth.Message;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Auth.Util.Placeholders;
import org.moboxmc.MoBoxGame.Lib.Config.Config;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;
import org.moboxmc.MoBoxGame.Lib.Message.YamlMessageService;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AuthMessagesTest {
    @Test
    public void rendersNamedPlaceholdersAndKeepsConsoleKeysOutOfPlayerPrefixFlow() throws Exception {
        Config config = load("moboxgame/auth/messages.yml");
        YamlMessageService messages = new YamlMessageService(config);
        String playerMessage = messages.get("login.wrong-password",Placeholders.of("remaining",4));
        String consoleMessage = messages.get("console.route-failed",Placeholders.of(
                "player","Player_01",
                "current","Login-01",
                "target","Lobby-01",
                "reason","connect-failed"));
        assertTrue(playerMessage.contains("4"));
        assertFalse(playerMessage.contains("{remaining}"));
        assertTrue(consoleMessage.contains("Player_01"));
        assertFalse(consoleMessage.contains("{player}"));
        assertTrue(messages.contains("login.prompt-registered"));
        assertTrue(messages.contains("login.prompt-unregistered"));
        assertTrue(messages.contains("login.prompt-unavailable"));
        assertTrue(messages.contains("login.remind-registered"));
        assertTrue(messages.contains("login.remind-unregistered"));
        assertTrue(messages.contains("login.remind-unavailable"));
        assertTrue(messages.contains("login.protection-lobby-required"));
        assertTrue(messages.contains("admin.protection-usage"));
        assertTrue(messages.contains("admin.protection-status"));
        assertTrue(messages.contains("admin.protection-on"));
        assertTrue(messages.contains("admin.protection-off"));
        assertTrue(messages.get("admin.usage").contains("protection"));
        assertFalse(messages.contains("login.prompt-line-1"));
        assertFalse(messages.contains("login.prompt-line-2"));
        assertFalse(messages.contains("login.prompt-line-3"));
        String registered = messages.get("login.prompt-registered");
        String unregistered = messages.get("login.prompt-unregistered");
        assertTrue(registered.contains("/l <密码>"));
        assertFalse(registered.contains("/reg"));
        assertTrue(unregistered.contains("/reg <密码> <重复密码>"));
        assertFalse(unregistered.contains("/l <密码>"));
    }

    @Test
    public void bundledMessagesContainNoPositionalPlaceholders() throws Exception {
        String text = read("moboxgame/auth/messages.yml");
        assertFalse(text.contains("{0}"));
        assertFalse(text.contains("{1}"));
    }

    private Config load(String resource) throws Exception {
        Path path = Files.createTempFile("moboxgame-auth-message-", ".yml");
        try {
            copy(resource,path);
            return new YamlConfig(path);
        } finally {
            Files.deleteIfExists(path);
        }
    }

    private String read(String resource) throws Exception {
        InputStream input = getClass().getClassLoader().getResourceAsStream(resource);
        if (input == null) {
            throw new IllegalStateException("缺少测试资源：" + resource);
        }
        try {
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer,0,read);
            }
            return new String(output.toByteArray(),"UTF-8");
        } finally {
            input.close();
        }
    }

    private void copy(String resource, Path target) throws Exception {
        InputStream input = getClass().getClassLoader().getResourceAsStream(resource);
        if (input == null) {
            throw new IllegalStateException("缺少测试资源：" + resource);
        }
        try {
            Files.copy(input,target,StandardCopyOption.REPLACE_EXISTING);
        } finally {
            input.close();
        }
    }
}
