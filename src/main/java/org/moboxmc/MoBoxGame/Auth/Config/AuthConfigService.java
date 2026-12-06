package org.moboxmc.MoBoxGame.Auth.Config;

import org.moboxmc.MoBoxGame.Lib.Config.Config;
import org.moboxmc.MoBoxGame.Lib.Config.ConfigException;
import org.moboxmc.MoBoxGame.Lib.Config.ConfigService;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Auth 自己的配置服务。
 *
 * Auth 配置模板位于 Auth JAR，不能交给共享 Lib 插件的类加载器释放。
 */
public final class AuthConfigService implements ConfigService {
    public static final String CONFIG_RESOURCE = "moboxgame/auth/config.yml";
    public static final String MESSAGES_RESOURCE = "moboxgame/auth/messages.yml";
    public static final String MYSQL_RESOURCE = "moboxgame/auth/mysql.yml";

    private final Path dataDirectory;
    private final Yaml yaml;
    private YamlConfig config;
    private YamlConfig messages;
    private Path messagesPath;

    @SuppressWarnings("deprecation")
    public AuthConfigService(Path dataDirectory) {
        if (dataDirectory == null) {
            throw new ConfigException("Auth 数据目录不能为空");
        }
        this.dataDirectory = dataDirectory.toAbsolutePath().normalize();
        this.yaml = new Yaml(new SafeConstructor());
        Path configPath = this.dataDirectory.resolve("config.yml");
        copyResourceIfMissing(configPath,CONFIG_RESOURCE);
        this.config = new YamlConfig(configPath,this.yaml);
        this.messagesPath = resolveMessagesPath(this.config.getString("messages.file","messages.yml"));
        copyResourceIfMissing(this.messagesPath,MESSAGES_RESOURCE);
        this.messages = new YamlConfig(this.messagesPath,this.yaml);
    }

    public static boolean copyResourceIfMissing(Path target, String resourcePath) {
        if (target == null || resourcePath == null || resourcePath.trim().isEmpty()) {
            throw new ConfigException("Auth 配置模板参数不能为空");
        }
        if (Files.exists(target)) {
            return false;
        }
        Path parent = target.toAbsolutePath().normalize().getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (IOException e) {
                throw new ConfigException("创建 Auth 配置目录失败：" + parent,e);
            }
        }
        InputStream input = AuthConfigService.class.getClassLoader().getResourceAsStream(resourcePath);
        if (input == null) {
            throw new ConfigException("找不到 Auth 内置配置模板：" + resourcePath);
        }
        try {
            Files.copy(input,target,StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            throw new ConfigException("释放 Auth 配置模板失败：" + target,e);
        } finally {
            try {
                input.close();
            } catch (IOException ignored) {
                //关闭失败不覆盖原始异常
            }
        }
    }

    private Path resolveMessagesPath(String fileName) {
        String resolvedName = fileName == null || fileName.trim().isEmpty() ? "messages.yml" : fileName;
        Path resolved = dataDirectory.resolve(resolvedName).normalize();
        if (!resolved.startsWith(dataDirectory)) {
            throw new ConfigException("Auth 消息文件必须位于数据目录内：" + resolvedName);
        }
        return resolved;
    }

    @Override
    public Path getDataDirectory() {
        return dataDirectory;
    }

    @Override
    public Config getConfig() {
        return config;
    }

    @Override
    public Config getMessages() {
        return messages;
    }

    @Override
    public void reload() {
        this.config.reload();
        Path newMessagesPath = resolveMessagesPath(this.config.getString("messages.file","messages.yml"));
        if (!newMessagesPath.equals(this.messagesPath)) {
            copyResourceIfMissing(newMessagesPath,MESSAGES_RESOURCE);
            this.messagesPath = newMessagesPath;
            this.messages = new YamlConfig(newMessagesPath,this.yaml);
        } else {
            this.messages.reload();
        }
    }
}