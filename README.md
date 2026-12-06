# MoBoxGame-Auth

MoBoxGame BungeeCord 离线账号认证插件。

## 第一版能力

- `/login`、`/l`、`/register`、`/reg` 四个玩家命令。
- PBKDF2WithHmacSHA256 密码哈希，数据库不保存明文密码。
- MySQL 账号表、UUID 绑定、失败次数与锁定时间持久化。
- 未登录玩家限制在配置的登录服务器组；Proxy 存在时由 Proxy 独占登录后的大厅路由，Auth 本地兼容路由仅用于无 Proxy 环境。
- 登录成功与失败通过 `moboxgame:network` 协议通知同代理上的 MoBoxGame-Proxy。
- `/auth reset`、`/auth unbind`、`/auth info`、`/auth reload` 管理员命令。
- 全中文配置、消息和完整注释。
- 不使用 Redis。

## 技术基线

- 业务代码保持 Java 8 风格。
- 当前基于 `bungeecord-api:1.16-R0.4` 构建，使用 JDK 8，产物字节码目标为 Java 8。
- `MoBoxGame-Lib-Bungee:0.1.0-SNAPSHOT` 为 `provided`，由共享 `MoBoxGame-Lib` 插件在运行时提供。
- Auth JAR 不包含 `org/moboxmc/MoBoxGame/Lib/**`，不再 shade Lib。
- Auth 通过 `BungeeLibProvider` 获取共享 `LibApi`，不自行创建或停止 Lib。
- MySQL Connector/J 和 protobuf 被打包并重定位；Gson 与 BungeeCord API 由代理运行时提供。

## 构建

工作区约定的本地 Maven 仓库为：

```text
D:\CodeX\Projects\MoBoxGames\.m2repo
```

构建：

```powershell
.\build.ps1
```

仅使用已安装的 Lib 构建：

```powershell
.\build.ps1 -SkipLibBuild
```

或直接执行：

```powershell
.\mvnw.cmd -B -Dmaven.repo.local=D:\CodeX\Projects\MoBoxGames\.m2repo clean verify
```

产物：

```text
target/MoBoxGame-Auth-0.1.0-SNAPSHOT.jar
```

CI 会检查 JAR 中不存在 `org/moboxmc/MoBoxGame/Lib/**` 与原始 `org/yaml/snakeyaml/**`，并确认 `plugin.yml`、`moboxgame/auth/*` 资源与共享 Lib 依赖声明完整。

## 运行前准备

1. 在 MySQL 中创建数据库，账号只需要目标库的建表与读写权限。
2. 将 `MoBoxGame-Lib-Bungee-0.1.0-SNAPSHOT.jar` 放入 BungeeCord `plugins/`。
3. 将 `MoBoxGame-Auth-0.1.0-SNAPSHOT.jar` 放入同一 `plugins/`，Auth 依赖共享 `MoBoxGame-Lib`。
4. 启动一次后编辑 `plugins/MoBoxGame-Auth/config.yml`、`mysql.yml`、`messages.yml`。
5. 将 `routing.login-servers` 和 `routing.lobby-servers` 改成 Bungee `config.yml` 中真实服务器名，并按部署方式设置 `routing.lobby-route-mode`。
6. 在 `plugins/MoBoxGame-Lib/config.yml` 中配置共享协议通道、协议版本和 debug；重启代理并完成注册登录测试。

## 管理员命令

| 命令 | 说明 |
|---|---|
| `/auth reset <玩家名> <新密码>` | 重置密码并清除失败次数/锁定 |
| `/auth unbind <玩家名>` | 解除 UUID 绑定 |
| `/auth info <玩家名>` | 查看绑定、失败次数、锁定与最后登录时间 |
| `/auth reload` | 重载 Auth 配置、消息和 MySQL 配置 |

权限：

```text
moboxgame.auth.admin
moboxgame.auth.admin.reload
moboxgame.auth.admin.reset
moboxgame.auth.admin.unbind
moboxgame.auth.admin.info
```

## 文档

- 总体规划：`../Plan/总体开发规划.md`
- 本插件开发文档：`../Plan/MoBoxGame-Auth-开发文档.md`

## 安全约定

- 密码、密码哈希、数据库密码和消息令牌不得写入日志。
- 生产环境不要提交真实 `mysql.yml`。
- 首次部署后务必修改默认数据库密码占位符。

## GitHub Actions 自动构建

- push / pull request：自动执行 Maven 构建和测试。
- 推送 * 标签：自动构建并创建 GitHub Release，附加 JAR 和 SHA256SUMS.txt。

