# MoBoxGame-Auth

MoBoxGame-Auth 是用于 BungeeCord 离线服务器的账号注册与登录插件。

玩家连接代理后必须先注册或登录。认证成功前只能停留在登录服务器组；认证成功后由 Proxy 或 Auth 本地兼容路由进入大厅。

## 运行前提

- BungeeCord 使用离线模式。
- 安装共享 `MoBoxGame-Lib` Bungee 插件。
- 可选安装 `MoBoxGame-Proxy`。安装后建议由 Proxy 统一负责大厅路由。
- 准备一个已创建的 MySQL 数据库，并授予插件账号建表和读写权限。
- `routing.login-servers` 必须与 BungeeCord 登录服务器名一致；使用 Auth 本地大厅兼容路由时，`routing.lobby-servers` 也必须与真实大厅服务器名一致。

## 注册与登录

### 注册

```text
/register <密码> <重复密码>
/reg <密码> <重复密码>
```

注册成功后账号会自动登录，并进入大厅路由流程。

默认密码要求：

- 长度 6-64 个字符。
- 不能包含空格。
- 必须同时包含字母和数字。
- 不能与用户名相同。
- 两次输入必须一致。

用户名使用 3-16 位字母、数字或下划线。

### 登录

```text
/login <密码>
/l <密码>
```

登录成功后进入大厅路由流程。

### 未登录限制

- 未登录玩家只能进入 `routing.login-servers` 中的服务器。
- 普通聊天和非认证命令会被拦截。
- 默认 300 秒未完成认证会被踢出。
- 连续输错密码会触发账号锁定；默认 5 次失败后锁定 300 秒。
- 登录和注册命令都有冷却时间。
- 未登录提醒默认每 3 秒一次，并根据玩家是否已注册分别提示 `/l` 或 `/reg`。
- 玩家重新连接或代理重启后需要重新登录。

### 大量未注册用户保护

以下情况会暂停自动进入大厅（配置位于 `security.mass-unregistered-protection`）：

- 短时间内未注册玩家数量达到 `security.mass-unregistered-protection.trigger-count`。
- 管理员执行 `/auth protection on`。

保护期间认证、注册和管理操作仍然可用，但认证成功后不会自动进入大厅，玩家需要主动输入：

```text
/lobby
```

默认参数：

```text
enabled: true
trigger-count: 20
window-seconds: 60
cooldown-seconds: 300
```

保护至少持续 `cooldown-seconds`。冷却结束且窗口内未注册人数低于阈值后，自动大厅路由恢复；已认证且仍在登录服的玩家会按 `routing.lobby-retry-seconds` 自动重试。执行 `/auth reload` 会清空保护统计并恢复自动大厅路由。

管理员可查看或手动切换保护：

```text
/auth protection status
/auth protection on
/auth protection off
```

手动开启的保护会一直保持，直到执行 `/auth protection off` 或 `/auth reload`。

## 管理员命令

管理员根命令：

```text
/auth <子命令>
/mbauth <子命令>
```

| 命令 | 说明 |
|---|---|
| `/auth reload` | 重新加载 Auth 配置、消息和 MySQL 配置 |
| `/auth reset <玩家名> <新密码>` | 重置密码，并清除失败次数与锁定 |
| `/auth unbind <玩家名>` | 解除账号 UUID 绑定，并清除失败次数与锁定 |
| `/auth info <玩家名>` | 查看账号绑定、失败次数、锁定和最后登录时间 |
| `/auth protection status` | 查看大量未注册用户保护状态 |
| `/auth protection on` | 手动开启保护，暂停自动大厅路由 |
| `/auth protection off` | 关闭保护、清空统计并恢复自动大厅路由 |

## 权限节点

```text
moboxgame.auth.admin
moboxgame.auth.admin.reload
moboxgame.auth.admin.reset
moboxgame.auth.admin.unbind
moboxgame.auth.admin.info
moboxgame.auth.admin.protection
```

- 使用任意 `/auth` 子命令都需要 `moboxgame.auth.admin`。
- 每个子命令还需要对应子权限。
- `/register`、`/reg`、`/login`、`/l` 不需要额外权限节点。

## MySQL 配置

配置文件：

```text
plugins/MoBoxGame-Auth/mysql.yml
```

主要配置项：

| 配置项 | 说明 |
|---|---|
| `database.host` | MySQL 地址 |
| `database.port` | MySQL 端口 |
| `database.name` | 已存在的数据库名，只允许字母、数字和下划线 |
| `database.username` | 数据库账号 |
| `database.password` | 数据库密码 |
| `database.table-prefix` | 账号表前缀，默认 `mg_` |
| `database.connect-timeout-millis` | 连接超时 |
| `database.socket-timeout-millis` | 读写超时 |
| `database.use-ssl` | 是否启用 MySQL SSL |
| `database.server-timezone` | MySQL 时区 |
| `database.allow-public-key-retrieval` | MySQL 8 公钥检索开关 |

默认账号表：

```text
mg_auth_account
```

插件会自动创建账号表，但不会自动创建数据库。账号表保存用户名、UUID 绑定、密码哈希、失败次数、锁定时间和最后登录信息。

不要把真实数据库密码提交到 Git、截图或日志中。

## 登录后进入大厅

大厅路由由 `routing.lobby-route-mode` 控制：

| 模式 | 使用方式 |
|---|---|
| `AUTO` | 检测到 Proxy 时由 Proxy 路由；没有 Proxy 时使用 Auth 本地兼容路由 |
| `PROXY` | 只由 Proxy 路由；未安装 Proxy 时会提示大厅路由失败 |
| `LOCAL_FALLBACK` | 仅用于没有 Proxy 的环境；检测到 Proxy 时仍交给 Proxy |

推荐配置：

- 同时安装 `MoBoxGame-Proxy`：使用 `AUTO` 或 `PROXY`。
- 不安装 Proxy：使用 `LOCAL_FALLBACK`，并配置 `routing.lobby-servers`。

相关配置：

```text
routing.login-group
routing.login-servers
routing.lobby-group
routing.lobby-servers
routing.lobby-route-mode
routing.lobby-selection
routing.lobby-retry-seconds
```

已认证玩家因 Proxy fallback 留在登录服时，Auth 默认每 10 秒尝试重新进入大厅：

- 有 Proxy 时重新向 Proxy 发送认证成功路由通知，不直接抢占 Proxy 路由。
- 没有 Proxy 时从 `routing.lobby-servers` 选择可用大厅重试。
- 大厅不可用时不重复断开玩家，也不周期性发送失败提示。

`LOCAL_FALLBACK` 下的大厅选择策略：

- `LEAST_PLAYERS`：选择在线人数最少且可访问的大厅。
- `FIRST_AVAILABLE`：按配置顺序选择第一个可用大厅。

修改普通配置后可以执行 `/auth reload`。服务器组、Proxy 或协议相关配置建议重启代理。

## 登录服认证状态通知

登录服可以安装 Spigot 伴随插件，通过插件消息接收认证成功状态，及时移除失明、缓慢等未认证限制。

配置项：

```text
integration.auth-state-channel
```

默认通道：

```text
moboxgame:authstate
```

发送时机：

```text
认证成功 -> 发送认证状态 -> Proxy/Auth 大厅路由
```

即使大厅路由失败、玩家仍停留在登录服，伴随插件也能先收到认证成功状态。

payload 是 UTF-8 文本，固定格式：

```text
v1|AUTH_SUCCESS|<玩家UUID>
```

示例：

```text
v1|AUTH_SUCCESS|00000000-0000-0000-0000-000000000001
```

Spigot 伴随插件应注册相同通道并解析该文本。修改通道后需要同步修改登录服伴随插件配置，并执行 `/auth reload` 或重启代理。

## 兼容性

- 适用于 BungeeCord 离线模式。
- 需要共享 `MoBoxGame-Lib` Bungee 插件。
- 与 `MoBoxGame-Proxy` 配合时，登录成功由 Proxy 统一进入大厅。
- 玩家认证状态只保存在代理内存中，代理重启后需要重新登录。
- 不依赖 Redis。
- 客户端和后端服务器版本由 BungeeCord、Proxy 与各后端实例决定。

## 常见问题

### 提示账号数据库不可用

检查 `plugins/MoBoxGame-Auth/mysql.yml` 的地址、端口、数据库名、账号和密码，确认数据库已经创建且网络可达。修改后执行 `/auth reload`。

### 注册成功后没有进入大厅

检查：

- `MoBoxGame-Lib` 是否已安装并正常启用。
- 使用 Proxy 时，`MoBoxGame-Proxy` 是否正常启用。
- `routing.login-servers` 是否与 BungeeCord 登录服务器名一致；使用本地兼容路由时同时检查 `routing.lobby-servers`。
- `routing.lobby-route-mode` 是否符合当前部署方式。
- 目标大厅服务器是否在线。

### 一直提示先登录

确认玩家使用的是 `/login <密码>` 或 `/l <密码>`，并检查账号是否已经注册。认证状态在代理重启或玩家重新连接后会重置。

### 忘记密码或被锁定

管理员可以执行：

```text
/auth reset <玩家名> <新密码>
```

该命令会同时清除失败次数和锁定。

### 更换了 UUID 或账号提示绑定异常

管理员可以执行：

```text
/auth unbind <玩家名>
```

解绑后，玩家下次成功登录会重新绑定当前 UUID。

### 已认证但一直停在登录服

检查大厅服务器是否在线。Auth 会按 `routing.lobby-retry-seconds` 自动重试；如果在未注册用户保护期间，需要等待保护解除或主动输入 `/lobby`。

### 修改消息或配置后没有生效

执行：

```text
/auth reload
```

服务器组、Proxy、协议等结构性变更建议重启 BungeeCord。
