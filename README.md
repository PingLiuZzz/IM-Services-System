# IM-Services-System

> 基于 Java 17 + Netty + Spring Boot 3 + Vue 3 构建的即时通讯（IM）系统，支持单聊、群聊、公共聊天室、好友关系链、消息多端同步等核心能力。

前后端分离架构。后端通过 **Netty** 承载 WebSocket 长连接并处理实时消息，通过 **Spring Boot** 提供业务 REST API；两者基于 **Spring ApplicationEvent** 事件总线解耦。前端使用 **Vue 3 + TypeScript** 实现聊天交互界面。

---

## 一、核心特性

- **即时通信**：基于 Netty 的 WebSocket 长连接，支持心跳保活、断线自动重连（指数退避）
- **多端会话**：用户多设备登录与会话管理，在线状态实时同步
- **消息能力**：文本 / 图片 / 语音 / 文件；支持消息撤回、回复引用、转发、@提及、置顶、消息搜索
- **关系链**：好友请求（同意/拒绝）、好友关系、黑名单、共同群聊查询
- **群组管理**：创建群、邀请入群、邀请链接入群、成员管理、管理员设置、群主转让、成员禁言、群公告
- **聊天室**：公共聊天室、群聊、私聊会话三种形态统一抽象为「房间（Room）」
- **隐私与通知**：谁能添加我为好友 / 查看手机号 / 查看最后在线时间；全局通知开关 + 单会话静音
- **群权限**：基于角色的细粒度群权限（发图、@所有人、置顶、改群信息、踢人、禁言等）
- **离线消息**：用户离线期间消息暂存 Redis，上线后自动同步
- **安全认证**：JWT 统一保护 REST API 与 WebSocket 握手，密码 BCrypt 加密

---

## 二、技术栈

### 后端（im-server，Maven 多模块）

| 分类 | 技术 | 版本 |
|------|------|------|
| 语言 / 框架 | Java + Spring Boot | 17 / 3.2.5 |
| 实时通信 | Netty | 4.1.109.Final |
| ORM | MyBatis-Plus | 3.5.6 |
| 认证 | JJWT | 0.12.5 |
| 工具库 | Hutool | 5.8.26 |
| 数据库 | MySQL | 8.x |
| 缓存 | Redis | — |

### 前端（im-web）

| 分类 | 技术 | 版本 |
|------|------|------|
| 框架 | Vue 3 + TypeScript | 3.4 / 5.4 |
| 构建工具 | Vite | 5.x |
| 状态管理 | Pinia | 2.x |
| 路由 | Vue Router | 4.x |
| UI 组件库 | Naive UI | 2.44 |
| HTTP | Axios | 1.7 |

---

## 三、系统架构

```
┌──────────────┐   WebSocket(ws://host:9090/ws)   ┌──────────────────────────┐
│              │ ───────────────────────────────▶ │      Netty 通信层        │
│   前端 Vue3  │                                   │  (编解码/鉴权/心跳/分发)  │
│  (Naive UI)  │                                   └─────────────┬────────────┘
│              │   REST(http://host:8080/api)                    │ ApplicationEvent
│              │ ───────────────────────────────▶ ┌──────────────▼────────────┐
└──────────────┘                                   │    Spring Boot 业务层     │
                                                   │ (认证/用户/好友/群/消息)  │
                                                   └──────────────┬────────────┘
                                                                  │
                                                ┌─────────────────┴───────────────┐
                                                ▼                                  ▼
                                         ┌────────────┐                    ┌────────────┐
                                         │   MySQL    │                    │   Redis    │
                                         │ (持久化)   │                    │(在线/离线) │
                                         └────────────┘                    └────────────┘
```

**模块间通信**：Netty 接收到 WebSocket 消息后，通过 Spring `ApplicationEvent` 发布事件（如 `ChatMessageEvent`、`UserOnlineEvent`），业务层监听处理，实现通信层与业务层的彻底解耦。

---

## 四、项目结构

```
IM-services-system/
├── im-server/                       # 后端 Maven 多模块工程
│   ├── im-common/                   # 公共模块：协议(WSMessage)、枚举、DTO、异常、JWT 校验器
│   ├── im-netty/                    # Netty WebSocket 通信层
│   │   ├── server/                  #   NettyWebSocketServer 启动与 Pipeline 装配
│   │   ├── codec/                   #   WSMessageEncoder / WSMessageDecoder 消息编解码
│   │   ├── handler/                 #   AuthHandler(鉴权) HeartbeatHandler(心跳) ChatMessageHandler MessageDispatcher
│   │   ├── session/                 #   SessionManager：Channel ↔ UserId 会话映射
│   │   └── event/                   #   通信层事件（上线/离线/消息转发等）
│   ├── im-service/                  # Spring Boot 业务层
│   │   ├── controller/              #   Auth / User / Friend / Group / Message / Search / File / RoomNotify
│   │   ├── service/                 #   接口与实现（面向接口编程）
│   │   ├── mapper/                  #   MyBatis-Plus Mapper
│   │   ├── entity/                  #   数据库实体
│   │   ├── dto/  vo/                #   入参 / 出参对象
│   │   ├── event/                   #   业务侧事件监听器（离线同步、上线推送等）
│   │   ├── config/                  #   MyBatis-Plus / Redis / Jackson / Web / 文件上传 配置
│   │   └── util/                    #   JwtUtil / UserContext / DeviceUtil 等
│   └── im-app/                      # Spring Boot 启动模块（ImApplication）
│
├── im-web/                          # 前端 Vue 3 工程
│   └── src/
│       ├── views/                   #   Login / Register / Chat / JoinGroup
│       ├── components/              #   会话列表、消息气泡、输入框、表情、转发、通话等组件
│       ├── composables/             #   useWebSocket（连接/重连/心跳）、useConfirm 等
│       ├── stores/                  #   Pinia：useUser / useChat / useConnection / useFriend / useTheme
│       ├── api/                     #   Axios 请求封装（按业务模块划分）
│       └── router/
│
└── docs/                            # 设计与规划文档
```

---

## 五、数据库设计

数据库 `im_db`，统一使用 `utf8mb4` 字符集，主键采用雪花算法，**逻辑删除**（`deleted` 字段，0=正常 / 1=已删除）。

| 数据表 | 说明 |
|--------|------|
| `im_user` | 用户信息（含隐私设置、资料扩展、全局通知偏好） |
| `im_user_session` | 用户多端登录会话 |
| `im_message` | 消息主表（发送者、接收者、消息类型、撤回标识、回复引用） |
| `im_chat_room` | 聊天室（公共聊天室 / 群聊 / 私聊会话） |
| `im_chat_room_member` | 聊天室成员（角色：普通/管理员/群主，禁言状态，已读位） |
| `im_friend` | 好友关系（双向双行设计，便于单列索引查询） |
| `im_friend_request` | 好友请求（待处理 / 已同意 / 已拒绝） |
| `im_group_permission` | 群权限（按角色配置细粒度操作权限） |
| `im_room_notify` | 单会话通知设置（默认 / 开启 / 静音） |
| `im_block_list` | 黑名单 |

### Redis 键设计

| Key 模式 | 类型 | 用途 |
|----------|------|------|
| `im:online:{userId}` | String | 在线状态（TTL 续期） |
| `im:offline:{userId}` | List | 离线消息队列 |
| `im:session:{userId}` | String | UserId ↔ Channel 映射缓存 |

---

## 六、通信协议

### WebSocket 握手认证

1. 客户端 `POST /api/auth/login` 获取 JWT
2. 携带 Token 建立 WebSocket 连接：`ws://host:9090/ws?token={jwt}`
3. Netty `AuthHandler` 在 HTTP 握手阶段校验 JWT，通过后绑定 `userId` 到 Channel 并移除自身
4. 推送离线消息（如有）

### 消息格式

```json
{
  "type": "CHAT",
  "data": {
    "msgId": "1876543210987654321",
    "senderId": 1001,
    "receiverId": 2001,
    "chatType": 0,
    "msgType": 0,
    "content": "你好",
    "timestamp": 1715400000000
  }
}
```

### 消息类型（type）

| type | 说明 | 方向 |
|------|------|------|
| `CHAT` | 聊天消息 | 双向 |
| `ACK` | 消息回执 | 客户端 → 服务端 |
| `SYSTEM` | 系统通知 | 服务端 → 客户端 |
| `HEARTBEAT` | 心跳 PING/PONG | 双向 |
| `SYNC` | 离线消息同步 | 服务端 → 客户端 |

---

## 七、快速开始

### 环境要求

- JDK 17+
- Maven 3.8+
- Node.js 18+
- MySQL 8.x
- Redis

### 1. 初始化数据库

按顺序执行 `im-server` 下的 SQL 脚本：

```bash
# 1. 基础建表
mysql -u root -p im_db < im-server/im-service/src/main/resources/db/schema.sql

# 2. 增量脚本（隐私/通知/群权限/黑名单等，按编号顺序执行）
mysql -u root -p im_db < im-server/sql/batch1.sql
mysql -u root -p im_db < im-server/sql/batch2.sql
mysql -u root -p im_db < im-server/sql/batch3.sql
```

### 2. 配置后端连接信息

修改 `im-server/im-service/src/main/resources/application.yml`，填入**你本地**的数据库与 Redis 连接信息：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/im_db?useUnicode=true&characterEncoding=utf-8&serverTimezone=Asia/Shanghai
    username: root
    password: <你的数据库密码>      # 请勿提交真实凭据
  data:
    redis:
      host: localhost
      port: 6379
      password: <你的Redis密码，无则留空>

jwt:
  secret: <请替换为足够长的随机密钥>  # HS256 要求至少 256 bit
  expiration: 86400000
```

> ⚠️ **安全提示**：示例中的 `<...>` 为占位符，请使用你自己的真实值替换，切勿将包含真实密码、密钥的配置文件提交到版本库。

### 3. 启动后端

```bash
cd im-server
mvn clean install -DskipTests
# 启动 im-app 模块下的 ImApplication，或：
mvn -pl im-app spring-boot:run
```

后端启动后：
- REST API 服务：`http://localhost:8080`
- WebSocket 服务：`ws://localhost:9090/ws`

### 4. 启动前端

```bash
cd im-web
npm install
npm run dev
```

前端开发服务默认运行在 `http://localhost:5173`，已配置将 `/api/*` 代理至 `8080`、`/ws` 代理至 `9090`。

### 端口一览

| 服务 | 端口 |
|------|------|
| Spring Boot REST API | 8080 |
| Netty WebSocket | 9090 |
| Vite Dev Server | 5173 |

---

## 八、模块依赖关系

```
im-app  └─▶  im-service  └─▶  im-netty  └─▶  im-common
```

- `im-common`：最底层，被所有模块依赖，提供协议、枚举、DTO、异常与通用工具
- `im-netty`：依赖 `im-common`，提供 WebSocket 通信能力，不依赖业务层
- `im-service`：依赖 `im-netty` 与 `im-common`，承载全部业务逻辑
- `im-app`：仅依赖 `im-service`，作为唯一启动入口

---

## 九、开发说明

- 后端严格遵循 **Controller → Service → ServiceImpl → Mapper** 分层，面向接口编程
- Netty 与 Spring Boot 通过事件总线解耦，新增消息类型仅需扩展协议枚举与对应处理器
- 前端状态统一由 Pinia 管理，WebSocket 逻辑封装于 `useWebSocket` 组合式函数
- 详细设计与阶段规划见 `docs/` 目录
