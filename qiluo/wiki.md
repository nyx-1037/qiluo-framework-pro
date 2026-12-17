# 七洛框架Pro（qiluo）项目 Wiki

> 面向新成员与架构评审的全量文档。层级：**一、Onboarding**（入职引导，置顶）→ **二、Getting Started**（上手）→ **三、Deep Dive**（深入）。
> 所有章节引用真实代码位置（`文件:行号`），与仓库同步更新；约定以 [README.md](README.md) 与 [../AGENTS.md](../AGENTS.md) 为准。

---

## 一、Onboarding（入职引导）

### 1.1 Principal 级架构指南

#### 1.1.1 唯一核心洞见：权限的「双闸合成」

整个 Pro 版的架构支点只有一条：**权限不是一个集合，而是两道闸门的合成结果**。RBAC 角色定义「权限上限」（管理员授权面），服务模块开通定义「实际可用面」（用户自助面），两者取交集；未绑定模块的权限（管理域）不受第二道闸影响，`userId=1` 直通全部。全系统只有一处实现该合成——`getMenuPermission()`，三个调用点（登录、getInfo、授权变更写回）共用，不存在第二份权限逻辑：

```python
# 核心语义的 Python 等价表达（真实实现为 Java，见
# qiluo-framework/src/main/java/com/qiluo/framework/web/service/SysPermissionService.java:79）

def effective_permissions(user) -> set[str]:
    if user.is_admin:                          # userId=1，见 SecurityUtils.isAdmin(userId)
        return {"*:*:*"}
    perms = union(rbac_perms(r) for r in user.roles)   # 第一闸：角色并集
    try:
        perm2mods = perm_module_map()          # perm ← 绑定菜单子树 perms 并集
        opened = opened_module_keys(user)      # sys_user_module ∩ 启用模块
    except ModuleServiceUnavailable:
        return perms                           # 降级：跳过门控，角色仍是上限
    return {
        p for p in perms
        if not (mods := perm2mods.get(p))      # 未绑定模块（管理域）：第二闸不拦
           or any(m in opened for m in mods)   # 绑定模块：任一开通即保留
    }
```

这条规则派生出系统里所有看似独立的机制：侧边栏"未开通"锁标（路由 meta 携带 `moduleKey`）、首次使用弹窗（未开通→前端引导开通）、接口 403（perms 被剔除后 `@PreAuthorize` 自然拒绝）、模块级限流（只对开通者有意义的配额维度）。

#### 1.1.2 系统架构图

```mermaid
flowchart LR
    SPA["Vue3 SPA (qiluo-ui :5173/dist)"] -->|"/dev-api 前缀代理"| APP
    subgraph APP["qiluo-admin :8080 (QiluoApplication)"]
        direction LR
        JWT["JwtAuthenticationTokenFilter<br/>令牌→Redis→SecurityContext"] --> RL["RateLimitFilter<br/>分层限流裁决"]
        RL --> SEC["Spring Security<br/>@PreAuthorize @ss.hasPermi"]
        SEC --> CTRL["web/controller/**"]
    end
    CTRL --> SYS["qiluo-system<br/>RBAC/模块/限流/公告/文件"]
    CTRL --> AIC["qiluo-ai<br/>Langchain4j"]
    SYS --> DB[(MySQL 27 表)]
    SYS --> RDS[(Redis)]
    AIC --> RDS
    AIC -->|"OpenAI 兼容 SSE"| LLM["LLM 服务"]
    JWT -. "login_tokens:*" .-> RDS
    RL -. "Lua 原子裁决" .-> RDS
    SYS -. "任务执行日志" .-> DB
    SYS --> ENG["调度引擎<br/>common/core/scheduling"]
    ENG -. "集群锁 qiluo:lock:job:*" .-> RDS
```

过滤器链装配见 `qiluo-framework/src/main/java/com/qiluo/framework/config/SecurityConfig.java:93`（限流链注册于 `:121`，在 JWT 认证之后执行，因此能拿到登录用户）。

#### 1.1.3 领域模型 ER（核心 12 实体）

```mermaid
erDiagram
    sys_tenant ||--o{ sys_user : "归属"
    sys_tenant ||--o{ sys_dept : "租户内树"
    sys_tenant ||--o{ sys_post : "租户内平铺"
    sys_user ||--o{ sys_user_role : "拥有"
    sys_role ||--o{ sys_user_role : ""
    sys_role ||--o{ sys_role_menu : "授权"
    sys_menu ||--o{ sys_role_menu : ""
    sys_user ||--o{ sys_user_module : "开通"
    sys_service_module ||--o{ sys_user_module : ""
    sys_service_module ||--o{ sys_module_menu : "绑定"
    sys_menu ||--o{ sys_module_menu : ""
    sys_user ||--o{ ai_chat_session : ""
    ai_chat_session ||--o{ ai_chat_message : ""
    sys_tenant {
        bigint tenant_id PK
        varchar tenant_code UK "租户编码"
        varchar tenant_name "租户=公司"
        char status "1停用"
    }
    sys_user {
        bigint user_id PK
        varchar user_name "账号"
        char status "0正常1停用"
        bigint tenant_id "归属租户"
        bigint dept_id "所属部门可空"
    }
    sys_role {
        bigint role_id PK
        varchar role_key "admin/common"
        char del_flag "软删"
    }
    sys_menu {
        bigint menu_id PK
        char menu_type "M目录C菜单F按钮"
        varchar perms "权限字符"
        bigint parent_id "父子树"
    }
    sys_service_module {
        bigint module_id PK
        varchar module_key UK "base/ai_chat/..."
        char is_base "基础模块仅一条"
        char self_open "允许自助开通"
        varchar api_prefix "限流路由前缀"
    }
    sys_user_module {
        bigint user_id PK
        bigint module_id PK
        char open_type "1自助2管理员"
    }
    ai_chat_session {
        bigint session_id PK
        bigint user_id
        bigint model_id "失效回退默认"
    }
```

模块三表 DDL 在 `sql/qiluo.sql:636`（sys_service_module）、`:669`（sys_module_menu）、`:699`（sys_user_module）；RBAC 五表在 `sql/qiluo.sql:14/49/76/217/233`。

#### 1.1.4 五个关键设计权衡

| 权衡 | 选择 | 理由与代价 |
| --- | --- | --- |
| 模块开通 = 交集还是并集 | **交集**（角色∩开通），见 1.1.1 | 并集意味着用户可自助绕过管理员提权；交集保证「管理员不授角色，开通也无效」。代价：预置角色必须配齐模块菜单（`sql/qiluo.sql:317-325`），否则"开通成功但不可用" |
| 未开通模块的菜单隐藏还是可见 | **可见 + 锁标 + 弹窗引导** | 隐藏则用户永远不知道有该服务（RAM 控制台惯例是可见可申请）。代价：路由树仍含未开通页面，安全完全依赖权限合成而非菜单裁剪 |
| 权限变更的生效时机 | **三处同步点**：登录计算、getInfo 差量刷新、授权变更即时写回 | 变更不踢线（保留剩余 TTL），管理员回收走 `refreshOnlineUserPermissions`（`SysPermissionService.java:167`）扫描在线会话写回 |
| 限流配置存储 | **sys_config 键值 + 30 秒进程内快照**（`RateLimitService.java:137`） | 复用参数表的缓存与热更新通道，避免新增配置表；代价是键名约定即协议（`sys.ratelimit.*`） |
| 限流基础设施故障 | **fail-open 放行**（`RateLimitFilter.java:60` 的 catch 分支） | Redis 故障不应放大为全站不可用；权限门控同类异常**降级为纯 RBAC**（`SysPermissionService.java:119`），角色上限语义仍是安全底线 |
| 分布式锁 Redis 故障 | **fail-fast 抛错**（`RedisLockTemplate`），与限流 fail-open 相反 | 锁保护的是并发关键区，无锁放行等于互斥失效；宁可本次请求失败，也不静默双跑。集群任务另有降级策略（SKIP/RUN，见 3.10） |
| 定时任务载体 | **自研轻量引擎替代 Quartz**（`com.qiluo.common.core.scheduling`） | Quartz 是持久化 JobStore + 集群 +  misfire 的完整方案，对"每日跑几次报表"过重；引擎只做「触发 + 节点串行 + 集群锁 + 执行日志」四件事，依赖零新增。代价：错过触发点不补跑（无 misfire 补偿），需要补偿的作业用 FIXED_DELAY 自续 |
| 任务超时语义 | **观察态 TIMEOUT，不强杀线程** | 强杀线程会让执行到一半的事务/IO 处于未知态，比慢更危险；超时只打标告警，锁等 handler 自然返回才释放 |
| 锁租约续期 | **看门狗续期（leaseTime<0）+ Lua 值匹配释放** | 固定租约在长任务下会提前失效被他节点抢入；续期由持锁节点自己完成，宕机后 30 秒租约到期自动移交，兼顾不重入与不死锁 |

#### 1.1.5 深入阅读顺序（战略视角）

1. `sql/qiluo.sql`（1300+ 行通读）——27 张表即全部领域模型，无隐藏 schema
2. `SysPermissionService.java:79` → `SysServiceModuleServiceImpl.java:185` —— 权限合成与归集
3. `RateLimitFilter.java:60` + `RateLimitService.java:253/294/322` —— 三维度裁决链
4. `SysLoginController.java:98/128` —— getInfo/getRouters 两个前端契约入口
5. `qiluo-ui/src/router/index.ts:115` —— 前端如何消费 moduleKey 做弹窗引导
6. `common/core/lock/LockTemplate` → `RedisLockTemplate` —— 并发锁模板（Lua 释放 + 看门狗）
7. `common/core/scheduling/ScheduledTaskDispatcher` → `ScheduledTaskCoordinator` —— 并发调度引擎

### 1.2 零基础到精通（Zero-to-Hero）学习路径

#### 1.2.1 Part I：技术基础（对照 Python 生态）

| 本项目技术 | Python 生态对照 | 关键差异 |
| --- | --- | --- |
| Spring Boot 3.5 / JDK 17 | FastAPI / Django | 依赖注入是容器级（`@Autowired`）而非函数参数级；`pom.xml` 多模块（`pom.xml` 聚合 common←system/ai←framework←admin） |
| Spring Security 过滤器链 | ASGI middleware | 鉴权是**过滤器序列**而非装饰器：JWT→限流→授权规则（`SecurityConfig.java:93`）；方法级守卫用 SpEL：`@PreAuthorize("@ss.hasPermi('system:user:list')")` |
| MyBatis XML mapper | SQLAlchemy ORM | SQL 手写在 `*/mapper/{system,ai}/*.xml`，结果集→POJO 靠 resultMap；无魔法但要维护两处（接口+XML） |
| PageHelper 分页 | LIMIT/OFFSET 手拼 | Controller 里 `startPage()` 一行接管下一条查询（见 `SysModuleController.java:43`） |
| Vue 3 组合式 API + Pinia | React hooks + Redux | `<script setup>` 自动导入（`qiluo-ui/src/types/auto-imports.d.ts`），Naive UI 组件免注册 |
| vue-router 动态路由 | Django urls.py 静态声明 | 后端下发菜单树，前端 `addRoute` 注入（`qiluo-ui/src/stores/permission.ts:29`） |

#### 1.2.2 Part II：本库架构与领域模型

按 1.1.2/1.1.3 的图与 ER 建立"请求怎么走、数据长什么样"的心智模型；然后读 1.2.3 的实战动线。领域术语全部收录在附录 A 术语表。

#### 1.2.3 Part III：开发环境、验证、导航与贡献

1. 环境：JDK 17 + Maven + MySQL 5.7/8.0 + Redis + Node 22（`qiluo-ui` 要求 `^22.18.0 || >=24.12.0`）
2. 建库：执行 `sql/qiluo.sql` 一条脚本；旧库升级执行文末「Pro 增量升级段」（幂等，多租户组织域在第 8 节）
3. 后端：根目录 `mvn package` → `java -jar qiluo-admin/target/qiluo-admin.jar`（:8080）；**无测试代码**，`mvn test` 不验证任何东西
4. 前端：`cd qiluo-ui && npm i && npm run dev`（:5173）；`npm run dev:mock` 为无后端 mock 模式；提交前必过 `npm run type-check`
5. 贡献边界：**禁止加回**代码生成/Quartz 定时任务（sys_job）/数据权限/多数据源/服务器监控（README「差异清单」）；**部门/岗位已随多租户恢复（2026-10），不得删除或绕过**；**新定时作业走框架轻量调度引擎**（实现 `ScheduledTaskHandler` + 管理页注册，见 3.10）；数据库只改本地 SQL 文件，禁止连真实库

---

## 二、Getting Started

### 2.1 项目概览

七洛框架Pro 是轻量级管理系统框架：RBAC + 动态菜单 + RAM 风格服务模块开通制 + 分层限流 + AI 对话 + 多对象存储 + 公告/大屏/数据清理 + 通用并发锁模板 + 轻量并发定时任务引擎。技术栈：SpringBoot 3.5.8 · MyBatis+PageHelper · Redis(Lettuce) · Spring Security+JWT · tianai-captcha 1.5.2 · Langchain4j 1.20 · AWS S3 SDK v2 · Vue 3.5 + Naive UI。

### 2.2 环境搭建

1. 建库导库：`sql/qiluo.sql`（新库一条完成；已有轻量版旧库单跑文末增量段）
2. 配置：`qiluo-admin/src/main/resources/application.yml`（数据源、Redis、`qiluo.profile` 上传目录）
3. 打包启动：`mvn package` → `qiluo-admin/target/qiluo-admin.jar`
4. 前端：`npm run dev`（开发代理到 :8080）/ `npm run build`
5. 默认账号 `admin / admin123`（`sql/qiluo.sql:45`，BCrypt 密文）

### 2.3 使用指引（三条最常用动线）

**用户自助开通服务**：个人中心 →「服务授权」标签（`qiluo-ui/src/views/system/user/profile/userModules.vue`）→ 服务模块卡片「立即开通」（`userModules.vue:33`）→ 即时生效。取消授权走 `handleClose`（`userModules.vue:48`），需二次确认，基础模块不可取消。

**首次点击未开通菜单**：侧边栏带"未开通"锁标的菜单 → 点击 → 二次确认弹窗（`qiluo-ui/src/router/index.ts:137`）→「立即开通」→ 自动刷新权限并进入页面。

**管理员配置限流**：配置中心 → 访问限流 → 全局阈值统一调整 / 角色每分钟请求数 / 服务模块每分钟请求数单独调整（`qiluo-ui/src/views/monitor/ratelimit/index.vue:142`）→「保存配置」即时生效。

### 2.4 速查表

| 类别 | 内容 |
| --- | --- |
| 核心 REST | `POST /login`、`GET /getInfo`、`GET /getRouters`（`SysLoginController.java:82/98/128`）；模块自助 `GET|POST|DELETE /system/user/profile/modules*`（`SysProfileController.java:211/223/237`）；管理员授权 `PUT /system/user/authModule`（`SysUserController.java:261`）；模块 CRUD `/system/module`（`SysModuleController.java:33`）；限流 `/monitor/ratelimit/*`；定时任务 `/monitor/job/*`（`SysJobController`，含 `/run/{taskKey}` 手动执行、`/log/*` 执行日志） |
| 多租户 REST | 租户 `/system/tenant/*`（list/CRUD/changeStatus/optionselect/adminCandidates/assignAdmin/switch，`SysTenantController`，超管专用）；部门 `/system/dept/*`（含 treeselect/optionselect，`SysDeptController`）；岗位 `/system/post/*`（`SysPostController`）；用户候选 `/system/user/optionselect` |
| 关键参数键 | `sys.site.name/title`（品牌）、`sys.account.registerEnabled/captchaEnabled/captchaTypes`、`sys.ratelimit.*`（全局限流）、`sys.ratelimit.role.<roleKey>`（角色 RPM）、`sys.ratelimit.module.<moduleKey>`（模块 RPM）、`sys.cleanup.<key>`（清理保留天数，含 `jobLog` 任务日志） |
| 引擎配置键 | `qiluo.scheduling.*`（application.yml：`enabled/pool-size/default-timeout-ms/lock-fail-strategy/manual-wait-seconds`）；`qiluo.tenant.*`（`enabled/debug-sql/tables` 隔离表白名单） |
| 权限字符 | `system:user|role|menu|module|config|dict|notice|file|oss:*`、`system:tenant|dept|post:*`（menu 2050-2075）、`monitor:*`、`ai:chat|model:*`；服务模块管理为 `system:module:list|query|add|edit|remove`（`sql/qiluo.sql:209-213`，menu 2030~2034）；定时任务为 `monitor:job:list|query|add|edit|remove|run|changeStatus|queryLog|removeLog`（menu 2040~2048） |
| 账号 | admin/admin123（超管，userId=1 直通全部权限） |

---

## 三、Deep Dive

### 3.1 架构总览：一次请求的生命周期

以「普通用户点击未开通的 AI 对话菜单并确认开通」为例，贯穿全部子系统：

1. **前端拦截**：路由守卫检测 `to.meta.moduleKey` 且未开通（`qiluo-ui/src/router/index.ts:115`）→ 弹窗 `confirmOpenModule`（`:137`）→ `openUserModule` API
2. **认证**：`JwtAuthenticationTokenFilter.java:34` 从 token 解析 uuid → Redis 取 `login_tokens:<uuid>` 还原 `LoginUser`（权限集合随缓存放大/收缩）
3. **限流**：`RateLimitFilter.java:60` 依次裁决 IP 白名单→黑名单→用户 scope→IP scope→**模块 scope**（`:100`，`/ai/chat` 命中 ai_chat 模块前缀）
4. **业务**：`SysProfileController.openModule`（`:223`）→ `SysServiceModuleServiceImpl.openModule`（`:311`，幂等、校验 self_open）→ `refreshModulePerms`（`SysProfileController.java:249`）重算权限写回缓存
5. **回显**：前端重拉 `getInfo`（`SysLoginController.java:98`，返回 `modules` 字段）→ 侧边栏锁标消失 → 放行导航

### 3.2 安全子系统（认证 / 令牌 / 验证码 / 异常出口）

- **认证入口**：`UserDetailsServiceImpl.java:38` 按用户名加载 + 状态检查（停用/删除）+ 密码错误计数锁定；`createLoginUser`（`:62`）在登录时完成首次权限合成
- **令牌模型**：JWT 只携带 `login_user_key`(uuid) 与用户名（`TokenService.createToken`），权限不在 JWT 里而在 Redis 的 `LoginUser.permissions`——这是「改权限能生效」的前提；续期策略为剩余 20 分钟内自动刷新（`TokenService.verifyToken`）
- **登录限流**：接口级 `@RateLimiter(limitType = IP)`（`SysLoginController.java:76` 上方注解）与分层限流是两套并行机制
- **滑块验证码**：tianai 1.5.2，`SysLoginService.validateCaptcha`（`:112`）校验 ticket（一次性 2 分钟）；类型可配 `sys.account.captchaTypes`
- **403 出口**：`AccessDeniedException` 统一转 JSON（`GlobalExceptionHandler.java:34`），前端 `request.ts:80` 对 code 403 提示"可在个人中心「服务授权」中开通"
- **密码策略**：初始密码提醒、更新周期、重试锁定均由 `sys_config` 驱动

### 3.3 服务模块开通制（本框架核心增量）

- **模块注册三表**：模块键唯一（`sql/qiluo.sql:641`）、基础模块 `is_base=1` 全系统仅一条（`SysServiceModuleServiceImpl` `ensureBaseUnique`）、`api_prefix` 供限流路由
- **权限归集**：`selectPermModuleMap()`（`SysServiceModuleServiceImpl.java:185`）——绑定菜单按父子树**深度优先收集子孙 perms**（`collectSubtreePerms:376`），翻转为 perm→模块集合；权限归属多模块时任一开通即保留
- **路由标注**：`annotateModuleKey`（`:236`）按"最近祖先绑定"给菜单树打 `moduleKey`，`buildMenus` 经 `withModuleKey` 透传进 MetaVo（`SysMenuServiceImpl.java:187`）；异常时降级静默返回
- **自助开通/取消**：`openModule/closeModule`（`:311/:332`）——基础模块拒取消、`self_open=0` 拒自助、开通幂等
- **管理员授权**：`insertUserAuthModules`（`:348`，过滤无效模块）+ 在线会话刷新（`SysPermissionService.java:167`）
- **菜单删除守卫**：被模块绑定的菜单禁删（`SysMenuServiceImpl.java:364`）
- **管理台**：`SysModuleController.java:33`（list/add/edit/changeStatus/remove，详情含 menuIds 回显）

### 3.4 分层限流子系统

- **配置快照**：`TierConfig`（`RateLimitService.java:137`）30 秒进程内快照，模块切片 `readModuleLimits`（`:194`）仅保留 rpm>0 且有 api_prefix 的启用模块；读取走 sys_config 的 Redis 旁路缓存
- **三维裁决**：用户 scope（角色 RPM 取最大，`checkUser:253`）→ IP scope（`checkIp:272`）→ 模块 scope（`matchModule:294` 精确/前缀匹配，`checkModuleScope:322`）——模块级窗口/封禁键独立（`rate_limit:win|ban:mod:<key>:<userId>`），**封禁只锁该模块**；验证码信任期复用全局用户键
- **Lua 原子裁决**：计数+验证码线+封禁线一步完成（自然分钟固定窗口），Redis 异常 fail-open
- **配置读写**：`selectConfig`（`:448`）输出全局阈值+角色+模块三段；`updateConfig`（`:499`）校验封禁线>验证码线，模块 rpm 置空=删除配置键回归全局
- **管控台**：`SysRateLimitController.java:44/68`；活跃封禁含 `mod` 类型，可手动解禁

### 3.5 AI 对话子系统

- **模型配置**：`ai_model_config`（OpenAI 兼容端点，api_key 回显 `******` 掩码，编辑遇掩码不覆盖），`AiModelConfigController` + `AiModelRegistry` 注册表
- **会话/消息**：`ai_chat_session`/`ai_chat_message`（模型快照字段保证配置删除后历史可读）；清理走 `AiChatMessageCleanupHandler`
- **流式输出**：`AiChatController.stream`（`:109`，`text/event-stream`）→ Langchain4j SSE；深度思考 `thinking_depth` 映射 reasoning_effort
- **权限耦合**：SSE 端点同受 `ai:chat:list` 门控——未开通 ai_chat 模块时前端根本到不了页面

### 3.6 对象存储与文件子系统

- **存储 SPI**：`FileStorageClient` 接口 + `LocalStorageClient` / `S3StorageClient`（兼容阿里云 OSS/腾讯云 COS/MinIO），`OssFactory` 按当前默认配置取客户端
- **URL 签发**：`sys_file` 只存相对 key；访问地址按默认存储动态签发（云存储预签名 URL / 本地 `/profile/upload/` 静态路径）
- **门控边界**：`CommonController.java:48/78` 的通用下载/上传挂 `system:file:upload/download`，但这两个权限字符**不属** file_service 模块绑定（`sql/qiluo.sql:687-692`）——日志导出等原生功能不受模块开通影响；文件管理页（2000/2001/2004）受门控
- **头像**：走 `/system/user/profile/avatar`（登录即可），不依赖文件模块

### 3.7 运营支撑子系统（公告 / 清理 / 大屏 / 字典参数）

- **通知公告**：Markdown 内容 + `sys_notice_read` 已读跟踪；首页公告走 `/dashboard/notices*`（登录即可，属基础模块能力）
- **数据清理**：`CleanupHandler` SPI（operLog/logininfor/aiChatMessage/rateLimitLog/jobLog），由调度引擎 `dataCleanup` 任务每日 04:00 触发（种子定义见 `sql/qiluo.sql` 的 sys_scheduled_task，管理页可改 cron/启停/手动执行，见 3.10），保留天数存 `sys.cleanup.*`
- **数据大屏**：`/dashboard/screen`（需 `system:screen:list`）——未开通 screen 模块时该权限被门控剔除
- **字典/参数**：`sys_dict_*` 字典缓存与 `sys_config` 旁路缓存均支持管理页"刷新缓存"热生效

### 3.8 前端架构（qiluo-ui）

- **状态层**：`stores/user.ts:19` 的 `isAdminUser`（与后端 userId=1 对齐）、`:47` 的 `isModuleOpened`、`modules` 列表由 getInfo 下发
- **路由层**：动态路由单次递归映射（`stores/permission.ts:29`）；守卫的模块弹窗带防重闸门与 `$dialog` 未就绪兜底（`router/index.ts:137`）
- **侧边栏**：`renderLabel`（`layout/index.vue:84`）对未开通模块追加弱化"未开通"标记（内联样式，因 naive-ui 渲染上下文使 scoped 样式不可达）
- **请求层**：`utils/request.ts` 统一处理 401/403/423/429——429 转入滑块验证守卫（`:77` `handleCaptchaRequired`，验证通过自动重试一次）
- **主题/品牌**：四预设 + 自定义主色（localStorage 持久化，`theme/`）；`ProBadge.vue` 渐变胶囊随 `--ql-primary` 自适应，应用于登录 hero/登录卡/侧边栏 Logo/注册页
- **模块管理页**：`views/system/module/index.vue`（表格 + 级联菜单树绑定 + api_prefix/self_open 编辑）；**分配模块**：`views/system/user/index.vue:345`（镜像分配角色交互）

### 3.9 并发锁模板子系统

- **接口与实现**：`com.qiluo.common.core.lock.LockTemplate`（模板接口：`tryAcquire/tryAcquire 释放/execute/isHeldByCurrentThread`）；`RedisLockTemplate`（分布式，`@Primary`）与 `LocalLockTemplate`（JVM 进程内，零依赖）。基类 `AbstractLockTemplate` 统一实现 execute 模板与**同线程重入计数**（嵌套持锁不再触碰 Redis）
- **准确性三件套**：加锁 `SET key uuid NX PX lease` 一步占位；释放走 Lua `lockReleaseScript`（`RedisConfig`）**值匹配才删**，杜绝"锁到期后误删他人新锁"；看门狗线程每 3s 对续期登记中的锁执行 `lockRenewScript` 续约，宕机后租约 30s 到期自动移交
- **租约语义**：`leaseTime>0` 固定租约；`leaseTime<0` 看门狗续期（绝对值为基础租约）；`waitTime=0` 只尝试一次。Redis 故障 **fail-fast** 抛 `LockException`（不降级无锁），与限流 fail-open 刻意相反
- **声明式用法**：`@DistributedLock(prefix, key(SpEL), waitTime, leaseTime, failFast)`（`com.qiluo.framework.lock`），切面用 `LockKeyGenerator` 从方法入参求值锁键（`"'order:' + #orderId"`）；`failFast=false` 时未获取到锁记日志跳过。示例：`@DistributedLock(key = "'order:' + #orderId", waitTime = 3000)`
- **Redis 键**：`qiluo:lock:<业务>:<值>`（`CacheConstants.LOCK_KEY`），释放/续约脚本 Bean 在 `RedisConfig`（lockReleaseScript / lockRenewScript），装配见 `LockConfig`

### 3.10 并发定时任务系统（替代 Quartz 的轻量引擎）

- **分层**：引擎在 `com.qiluo.common.core.scheduling`（通用层，不依赖业务）；表/Mapper/Service 在 `qiluo-system`；管理台 Controller `SysJobController`（`/monitor/job`）在 `qiluo-admin`；AOP/注解锁在 `qiluo-framework`。**模块依赖方向不变**：system → common，framework → system
- **执行管线**（`ScheduledTaskDispatcher.runOnce`）：handler 解析 → 准入（`ScheduledTaskCoordinator`）→ 执行 → 收尾（超时观察 / 释放 / 通知监听）。handler 异常被捕获为 FAILED，不扩散到调度循环与其他任务
- **三道准入**（准确性的核心）：
  1. **节点内 SERIAL**：`ConcurrentHashMap` CAS 运行标记，上次未结束直接跳过（SKIPPED/RUNNING）；
  2. **集群 CLUSTER**：凭 `qiluo:lock:job:<taskKey>` 分布式锁竞争执行权，SKIPPED/CLUSTER_BUSY；看门狗续期防长任务丢锁，宕机 30s 后他节点自动接任；
  3. **锁降级策略**：`qiluo.scheduling.lock-fail-strategy`（默认 SKIP——Redis 故障宁可不跑也不双跑；RUN=牺牲全局互斥保本地执行）
- **触发与并发**：CRON / FIXED_RATE / FIXED_DELAY 三种触发器（`ScheduledTriggerType`）；专用 `ThreadPoolTaskScheduler`（`ql-job-*` 线程，默认 8，`qiluo.scheduling.pool-size`）承载多任务**并行**；任务级 SERIAL/PARALLEL（`TaskConcurrency`）；超时仅观察态标记 TIMEOUT（`qiluo.scheduling.default-timeout-ms`，不中断线程）
- **注册与热生效**：`ScheduledTaskRegistry` 定义唯一注册处；DB 任务由 `ScheduledTaskBootstrap`（ApplicationRunner）启动装载，管理页增/改/删/启停（`SysScheduledTaskServiceImpl`）即时同步注册表**保存即生效、无需重启**；程序化任务由业务模块自行 register
- **可观测**：每次触发（含跳过）一条 `sys_scheduled_task_log`（`ScheduledTaskLogListener` 落库）：runId 贯穿、nodeId 标记执行节点、outcome/skipCode/durationMs 全量；任务表回写 `run_count/last_run_time/last_result`；日志保留天数走 `sys.cleanup.jobLog`
- **内置任务**：`dataCleanup`（`DataCleanupJobHandler`，每日 04:00 集群单实例）——替代原 `CleanupSchedule` 的 `@Scheduled` 硬编码触发，口径不变（保留天数仍在数据清理页配置）
- **手动执行**：`POST /monitor/job/run/{taskKey}` 提交到调度线程池并同步等待（`manual-wait-seconds`），与定时触发走同一套准入，不会撞车；执行结果（SUCCESS/FAILED/TIMEOUT/SKIPPED）同步返回
- **跳过原因字典**（`TaskSkipCode`）：RUNNING（节点内执行中）/ CLUSTER_BUSY（他节点执行中）/ LOCK_FAIL（集群锁不可用）/ DISABLED（已停用）/ NO_HANDLER（执行器缺失）
- **扩展一个新作业**：实现 `ScheduledTaskHandler` 注册为 Spring Bean（指定 bean 名）→ 管理页「定时任务」新增（选执行器/触发器/并发/执行域）→ 保存即入册。无需改任何既有代码

### 3.11 多租户与组织域子系统（租户=公司 · 行级隔离 · 管理员分级）

> 本节引用真实文件路径（相对 `qiluo/`）与关键类名，不写具体行号；架构决策详见任务报告 02（ADR-01~11）。

- **租户模型**：`sys_tenant` 单实体承载"租户=公司组织"（ADR-02：不设 company 双实体，避免语义误导；层级由租户内 `sys_dept` 的 parent_id/ancestors 树承担）；`sys_post` 租户内平铺；`sys_user.tenant_id` 单列归属（默认租户 tenant_id=1，`Constants.DEFAULT_TENANT_ID`，admin 归属且禁停用/禁删；开放注册一律归属默认租户）。业务表与租户表 DDL 全在 `sql/qiluo.sql`（主建表段 + 文末增量段第 8 节幂等双写）。
- **上下文链路**：登录时 `UserDetailsServiceImpl.createLoginUser` 带出 `user.tenantId` → `SysLoginService.checkTenantEnabled` 签发前校验租户存在且 status='0'（停用拒绝："所属公司已停用，请联系平台管理员"）→ 每请求 `qiluo-framework/.../security/filter/JwtAuthenticationTokenFilter` 写 `TenantContext`（`qiluo-common/core/tenant/TenantContext`，ThreadLocal，try/finally clear 防线程池串号）：非超管=归属租户、超管+viewTenantId=视角租户、超管全量视角/匿名路径不设置（上下文空=不隔离）。
- **行级隔离拦截器**：`qiluo-common/core/tenant/TenantStatementInterceptor` 拦截 MyBatis `StatementHandler.prepare`——**正向白名单**驱动（`qiluo.tenant.tables`：sys_user/sys_dept/sys_post/sys_notice）：语句驱动表（INSERT 为目标表）命中白名单才改写，SELECT/UPDATE/DELETE 注入 `tenant_id = <n> and (原条件)`、INSERT 列清单尾插列并逐元组尾插值；解析产物按 statementId 缓存 + 形状校验；注入值为 **Long 字面量内联**（无参数序错位）；**fail-closed**：UPDATE/DELETE 缺 where、INSERT 缺显式列清单、CTE/派生表/顶层 UNION 等歧义形态命中白名单表名扫描 → 抛 `TenantException` 拒绝执行；PageHelper 的 count/limit 包裹形态先剥外壳对内层递归注入（total 随租户收缩）。调试开关 `qiluo.tenant.debug-sql`。降级开关 `qiluo.tenant.enabled=false`：拦截器不注册 + 上下文不设置 + 登录不校验租户 + TenantGuard 直通。
- **隔离表与共享表**：V1 隔离 4 表如上（`sys_file`/`ai_*` 列 V1.1 演进，机制已就绪）；其余全部为共享表（sys_tenant 本身、角色/菜单/字典/参数/服务模块/日志/文件/AI/定时任务/限流等），不注入不登记。**新增隔离表必须同步登记 `qiluo.tenant.tables` 并加列；新增共享表无需登记**（"不隔离表及理由"安全文档见 `TenantProperties` javadoc）。
- **管理员分级**：超管 = `userId==1` 硬编码特判保留 +「租户管理」菜单 + **viewTenantId 视角切换**（`POST/DELETE /system/tenant/switch`，`TokenService.setTenantView/clearTenantView` 写 Redis 会话；前端 `layout/index.vue` 顶部横幅显示视角并整页刷新重拉 getInfo/getRouters；视角下读写放行、数据面被拦截器自动收敛）；公司管理员 = 预置全局角色 `company_admin`（role_id=3，种子仅授系统管理目录+用户/部门/岗位+**角色查询按钮 menu_id=1007**（用户表单角色下拉数据源所需）；租户管理不授防提权），"谁是某租户管理员"由 `sys_user_role` 绑定（`assignAdmin` 全量替换 + 旧/新管理员在线会话权限即时刷新）；权限合成与模块闸（`SysPermissionService`）**零变更**。role 2（普通角色）不授部门/岗位/租户菜单——数据面收缩属有意收紧。
- **防伪造三层**：① Controller 层 `applyTenantScope`——非超管请求中的 tenantId 一律覆盖为会话租户；② Service 写路径 `resolveWriteTenantId`——非超管取 LoginUser 归属租户（不依赖 ThreadLocal），编辑一律以既有行归属覆盖（归属禁改），另 `checkRoleAssignAllowed` 防非超管绑定超管角色；③ 单条资源 `TenantGuard.assertOwned(rowTenantId)`——超管/上下文空直通，不匹配抛 `TenantNotFoundException` → `GlobalExceptionHandler` 统一 404"资源不存在"（响应体零资源字段，不泄露存在性），`@PreAuthorize` 权限字符兜底。**租户停用 = 登录拒绝 + 即清会话**：`SysTenantServiceImpl.evictTenantSessions` 扫 `login_tokens:*` 删除该租户用户会话与正驻留该租户视角的超管会话，在线用户下一请求 401（非每请求查库）。
- **前端**：`views/system/{tenant,dept,post}/index.vue` 三新页 + `views/system/user/index.vue` 归属选择器化（公司 n-select / 部门与上级 n-tree-select / 岗位多选，未选公司级联禁用）；mock 基建：`npm run dev:mock`（`VITE_APP_MOCK` 静态门控 + axios adapter，`src/mock/` 三 persona 会话与样本数据，localStorage 持久化，生产构建剥离；AI SSE 流式不在 mock 范围）。
- **开发者红线**（违反即 500 或隔离失效）：① 隔离表相关 mapper **禁用含 ` where `/` from ` 词形的字符串字面量**（拦截器按词边界定位注入点，字面量会误定位）；② 新增"共享驱动表 + 子查询引用隔离表"的 mapper 会被 fail-closed 拒绝（500），需先评审；③ 业务代码**禁止直接调 `TenantContext.setTenantId`**（上下文由 JwtFilter 单点收口，异步/调度线程如需租户语义须在入口显式 set + finally clear）；④ 新增隔离表登记白名单、新增共享表评审注入影响（见 3.10 同款"注册即生效"之外的唯一运维项）。
- **升级与验证注意**：① **迁移空窗**——升级部署后存量在线会话（Redis 旧 `login_tokens:*`）不带 tenantId/viewTenantId，隔离语义退化，重新登录后恢复；② **半回退警告**——回滚 `qiluo.tenant.enabled=false` 前必须先停用全部非默认租户，否则退化为"有 tenant_id 列但不过滤"；③ 后端无 MySQL/Redis 运行环境，以下项**未经运行时验证，列入手测清单**：双租户交叉访问（列表/详情/写/PUT authRole·authModule 404）、PageHelper total 随租户收缩（含角色分配/未分配分页）、停用租户清在线会话（含超管视角会话）、`qiluo.tenant.enabled=false` 降级开关、真库聚合 userCount 双视角。

---

## 附录 A：术语表（62 条）

| # | 术语 | 释义 |
| --- | --- | --- |
| 1 | RAM | 阿里云 Resource Access Management，本框架服务开通制的参考模型 |
| 2 | RBAC | 基于角色的访问控制（sys_user/role/menu 三实体五表） |
| 3 | 服务模块 | 可开通的功能单元（sys_service_module），如 ai_chat |
| 4 | 基础模块 | `is_base=1`，全账号默认开通且不可取消/删除/停用 |
| 5 | module_key | 模块唯一键（字母开头+数字下划线），前端弹窗/限流键的协议字段 |
| 6 | 权限上限 | RBAC 角色授予的 perms 并集，第一道闸 |
| 7 | 实际可用面 | 上限 ∩ 已开通模块权限，最终 `LoginUser.permissions` |
| 8 | perms / 权限字符 | `system:user:list` 风格字符串，绑在 F 按钮菜单上 |
| 9 | ALL_PERMISSION | `*:*:*`，admin 专属通配权限 |
| 10 | LoginUser | Spring Security UserDetails 实现，缓存在 Redis，含 permissions 集合 |
| 11 | login_tokens | Redis 前缀 `login_tokens:<uuid>`，一次登录一个会话键 |
| 12 | moduleKey（前端） | 路由 meta 字段，getRouters 标注，驱动锁标与弹窗 |
| 13 | 最近祖先绑定 | 菜单树 moduleKey 标注规则：绑定节点覆盖继承值 |
| 14 | perms 归集 | 模块权限 = 绑定菜单及其全部子孙菜单 perms 并集 |
| 15 | self_open | 是否允许自助开通/取消；0=仅管理员授权 |
| 16 | open_type | 1 自助开通 / 2 管理员授权（sys_user_module） |
| 17 | 分层限流 | IP 白/黑名单 → 用户/IP scope → 模块 scope 的阶梯裁决 |
| 18 | RPM | 每分钟请求数；0=不限，null=跟随默认 |
| 19 | 验证码线 | RPM 的百分比（默认 80%），达线 429 弹滑块 |
| 20 | 封禁线 | RPM 的百分比（默认 120%），达线 423 临时封禁 |
| 21 | 信任期 | 滑块通过后的免验证码窗口（分钟），计数与封禁线照常 |
| 22 | 固定窗口 | 自然分钟时间片，键含 `yyyyMMddHHmm`，TTL 120s |
| 23 | Lua 原子裁决 | rateLimitTierScript：计数+双线判定+封禁写入一步完成 |
| 24 | fail-open | 限流基础设施异常时放行请求，避免故障放大 |
| 25 | 降级（权限） | 模块服务异常时跳过门控回落纯 RBAC |
| 26 | 模块级封禁 | `rate_limit:ban:mod:<key>:<userId>`，只锁该模块 |
| 27 | 30 秒快照 | TierConfig 进程内缓存，保存配置后立即失效 |
| 28 | 旁路缓存 | sys_config 读取：Redis miss → DB → 回填（SysConfigService） |
| 29 | ticket | tianai 滑块通过凭证，一次性 2 分钟 |
| 30 | tianai-captcha | 滑块/旋转/滑动还原/文字点选验证码组件（1.5.2） |
| 31 | SSE | Server-Sent Events，AI 流式回复通道（text/event-stream） |
| 32 | Langchain4j | Java LLM 框架，OpenAI 兼容协议接入 |
| 33 | 深度思考 | thinking_depth（none/low/medium/high）映射 reasoning_effort |
| 34 | 模型快照 | ai_chat_message.model_name，配置删除后历史可读 |
| 35 | 预签名 URL | 云存储带时效的访问地址，按当前默认存储签发 |
| 36 | 存储_SPI | FileStorageClient 接口 + local/S3 实现，OssFactory 取用 |
| 37 | CleanupHandler SPI | 数据清理扩展点，保留天数存 sys.cleanup.* |
| 38 | AjaxResult | 统一响应 HashMap：业务在 data，附加键平铺顶层 |
| 39 | TableDataInfo | 分页响应 {total, rows}，配 PageHelper startPage() |
| 40 | RouterVo / MetaVo | 动态路由节点与元信息 VO，MetaVo.moduleKey 为 Pro 新增 |
| 41 | 动态路由 | 后端菜单树 → 前端 addRoute，单次递归无深拷贝 |
| 42 | 路由守卫 | beforeEach：初始化 getInfo→addRoute→404 兜底→模块弹窗 |
| 43 | v-hasPermi | 按钮权限指令，`*:*:*` 或 admin 直通 |
| 44 | ProBadge | PRO 渐变胶囊品牌徽章，随 --ql-primary 双主题自适应 |
| 45 | 增量升级段 | qiluo.sql 末尾幂等块，轻量版旧库升级 Pro 专用 |
| 46 | LockTemplate | 通用并发锁模板接口（tryAcquire/release/execute），Redis 与本地两种实现 |
| 47 | @DistributedLock | 声明式分布式锁注解（SpEL 键 + 等待/租约/failFast），AOP 切面实现 |
| 48 | 值匹配释放 | Lua 脚本比对锁值与持有者 UUID 一致才删除，防误删他人锁 |
| 49 | 看门狗续期 | 持锁节点周期续约（leaseTime<0 启用），宕机后租约到期自动移交 |
| 50 | 同线程重入 | 同线程嵌套持同一把锁只加引用计数，不再次触碰 Redis/Lock |
| 51 | ScheduledTaskHandler | 任务执行器 SPI（Spring Bean 按名引用），业务零侵入接入 |
| 52 | ScheduledTaskDispatcher | 调度引擎核心：专用线程池 + 准入 + 执行 + 收尾 + 监听通知 |
| 53 | TaskSkipCode | 跳过原因字典（RUNNING/CLUSTER_BUSY/LOCK_FAIL/DISABLED/NO_HANDLER） |
| 54 | SERIAL / PARALLEL | 任务并发策略：串行（跳过叠加触发）/ 并行（允许多次并发） |
| 55 | CLUSTER / INSTANCE | 任务执行域：集群单实例（分布式锁互斥）/ 每节点都执行 |
| 56 | nodeId | 执行节点标识（主机-pid-启动戳），日志标记"哪台机器跑的" |
| 57 | 观察态超时 | 超时只打 TIMEOUT 标记告警、不中断线程，避免强杀导致状态错乱 |
| 58 | runId | 单次执行 ID（一次触发一个），贯穿任务日志与异常排查 |
| 59 | 租户=公司 | sys_tenant 单实体语义（ADR-02）：租户即公司组织，层级由租户内 sys_dept 树承担 |
| 60 | 租户上下文 | TenantContext ThreadLocal，JwtFilter 每请求写入/finally 清理；空=不隔离（超管全量/匿名） |
| 61 | 隔离表白名单 | qiluo.tenant.tables 正向清单（sys_user/sys_dept/sys_post/sys_notice），命中才注入 tenant_id |
| 62 | 视角切换 | 超管 viewTenantId 进入单一租户视角（switch 接口 + 前端横幅），退出恢复全量 |

## 附录 B：关键文件索引

| 文件 | 职责一句话 |
| --- | --- |
| `sql/qiluo.sql` | 唯一建库脚本（27 表 + 全量初始化 + Pro 增量段，含多租户组织域第 8 节） |
| `qiluo-framework/.../web/service/SysPermissionService.java` | 权限双闸合成 + 在线会话权限刷新（**全系统唯一权限逻辑**） |
| `qiluo-system/.../service/impl/SysServiceModuleServiceImpl.java` | 模块开通制全部业务（归集/标注/开通/取消/授权） |
| `qiluo-framework/.../web/service/RateLimitService.java` | 三维限流配置快照与裁决 |
| `qiluo-framework/.../security/filter/RateLimitFilter.java` | 限流执行点（白→黑→用户→IP→模块） |
| `qiluo-framework/.../config/SecurityConfig.java` | 过滤器链与授权规则装配 |
| `qiluo-framework/.../web/service/TokenService.java` | JWT 签发与 Redis 会话生命周期 |
| `qiluo-admin/.../controller/system/SysLoginController.java` | site/config、login、getInfo、getRouters 契约 |
| `qiluo-admin/.../controller/system/SysModuleController.java` | 模块管理台 REST |
| `qiluo-admin/.../controller/system/SysProfileController.java` | 个人中心（含自助开通三接口） |
| `qiluo-ui/src/router/index.ts` | 守卫：动态路由注册 + 首次使用开通弹窗 |
| `qiluo-ui/src/stores/user.ts` | 登录态 + 模块开通状态 |
| `qiluo-ui/src/utils/request.ts` | 统一响应码处理（401/403/423/429） |
| `qiluo-ui/src/views/system/module/index.vue` | 模块管理页 |
| `qiluo-ui/src/views/system/user/profile/userModules.vue` | 个人中心「服务授权」页 |
| `qiluo-ui/src/views/monitor/job/index.vue` | 定时任务管理页（任务定义/启停/手动执行/执行日志） |
| `qiluo-ui/src/components/ProBadge.vue` | PRO 品牌徽章 |
| `qiluo-common/.../core/lock/LockTemplate.java` | 并发锁模板接口（Redis/本地双实现，基类管重入） |
| `qiluo-common/.../core/lock/RedisLockTemplate.java` | 分布式锁：SET NX PX + Lua 值匹配释放 + 看门狗续期 |
| `qiluo-common/.../core/lock/LocalLockTemplate.java` | JVM 本地锁（锁单元 + 引用计数自动清理） |
| `qiluo-framework/.../lock/DistributedLockAspect.java` | @DistributedLock 注解切面 |
| `qiluo-framework/.../config/RedisConfig.java` | Redis 序列化 + 限流/锁（释放/续约）Lua 脚本 Bean |
| `qiluo-common/.../core/scheduling/ScheduledTaskDispatcher.java` | 调度引擎核心（线程池 + 准入 + 执行 + 收尾） |
| `qiluo-common/.../core/scheduling/ScheduledTaskCoordinator.java` | 准入协调器（SERIAL CAS + 集群分布式锁 + 降级策略） |
| `qiluo-common/.../core/scheduling/ScheduledTaskRegistry.java` | 任务定义注册表（注册即同步调度器） |
| `qiluo-system/.../job/ScheduledTaskBootstrap.java` | 启动装载 DB 任务入注册表 |
| `qiluo-system/.../job/DataCleanupJobHandler.java` | 数据清理任务执行器（替代原 CleanupSchedule） |
| `qiluo-system/.../job/ScheduledTaskLogListener.java` | 执行日志监听（落库 + 回写任务统计） |
| `qiluo-common/.../core/tenant/TenantContext.java` | 租户上下文 ThreadLocal（JwtFilter 写入，try/finally 清理） |
| `qiluo-common/.../core/tenant/TenantStatementInterceptor.java` | 行级隔离核心：StatementHandler 白名单驱动注入 tenant_id（statementId 缓存 + Long 字面量 + fail-closed） |
| `qiluo-common/.../core/tenant/TenantProperties.java` | qiluo.tenant.* 配置（enabled/debug-sql/tables）+ 不隔离表安全文档 |
| `qiluo-common/.../core/tenant/TenantGuard.java` | 单条资源归属断言（不匹配抛 TenantNotFoundException → 404） |
| `qiluo-system/.../service/impl/SysTenantServiceImpl.java` | 租户业务（CRUD/启停/assignAdmin/evictTenantSessions 停用清会话） |
| `qiluo-admin/.../controller/system/SysTenantController.java` | 租户管理 REST（含视角切换 switch） |
| `qiluo-ui/src/views/system/tenant/index.vue` | 租户（公司组织）管理页 |
| `qiluo-ui/src/views/system/dept/index.vue` | 部门管理页（租户内树表） |
| `qiluo-ui/src/views/system/post/index.vue` | 岗位管理页（租户内平铺） |
| `qiluo-ui/src/mock/index.ts` | mock 基建入口（VITE_APP_MOCK 门控 + axios adapter，dev:mock 使用） |
