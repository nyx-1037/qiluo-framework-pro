# AGENTS.md — 七洛框架Pro（qiluo）

## ⚠️ 核心规则：数据库只碰本地静态 SQL，禁止 MCP

**开发阶段的所有数据库结构与数据变更，必须直接编辑本地静态 SQL 文件 `qiluo/sql/qiluo.sql`；严禁通过 MCP 数据库工具连接、查询或修改任何真实数据库。** 不执行 DDL/DML 到运行库，不依赖 MCP 查询表结构——需要了解 schema 时就读本 SQL 文件。新增表/字段/菜单/字典/参数等初始化数据，一律同步写进 `sql/qiluo.sql`，保证新库一条脚本即可完整初始化。

## 项目位置与结构

工作区根目录只是容器，**实际项目在 `qiluo/` 子目录**（根目录没有 pom.xml/package.json）：

- `qiluo/` — Maven 多模块 Spring Boot 后端 + `qiluo-ui/` 前端；`sql/qiluo.sql` 唯一建库脚本；`README.md` 是最权威的项目文档（含模块职责、差异清单、扩展指引），`wiki.md` 是全量架构 Wiki（Onboarding / Getting Started / Deep Dive，引用真实 file:line），改敏感区域前先读它们
- `.zcode/skills/`（`.qoder/skills/`、`.qoder-cn/skills/` 为同内容副本）— 项目级技能：`GoogleDesignForQiLuo`（本项目 UI 设计 token 与规则）、`ruoyi-vue3-dev`、`springboot-patterns/-security/-tdd/-verification`、`vue-testing-best-practices` 等，做对应工作前应调用
- `.qoder/agents/` — 通用角色提示词（team-lead/backend-expert 等），非本项目事实，仅作参考
- 工作区与 `qiluo/` 均无 git 仓库

## 后端（qiluo/）

- 技术栈：SpringBoot 3.5.8 · JDK 17 · MyBatis（XML mapper）+ PageHelper · Redis(Lettuce) · Spring Security + JWT · tianai-captcha 滑块验证码 · Langchain4j 1.20（SSE 流式 AI 对话）· AWS S3 SDK v2（存储 SPI，兼容本地/OSS/COS/MinIO）· POI 4.1.2
- 构建：根目录 `mvn package` → 产物 `qiluo-admin/target/qiluo-admin.jar`，默认端口 8080。**无测试代码**（没有 src/test），`mvn test` 不会验证任何东西
- 模块依赖方向：`qiluo-common` ← `qiluo-system` / `qiluo-ai`；`qiluo-framework` 依赖 `qiluo-system`；`qiluo-admin`（启动类 `QiluoApplication`）依赖 `qiluo-ai` + `qiluo-framework`
- 分层边界：所有 Controller 在 `qiluo-admin/src/main/java/com/qiluo/web/controller/**`；domain/mapper/service 在 `qiluo-system`（系统业务）与 `qiluo-ai`（AI）；通用封装在 `qiluo-common`（统一响应 AjaxResult / TableDataInfo / RouterVo）
- 通用并发锁模板在 `qiluo-common/core/lock`（`LockTemplate`：Redis 分布式 + JVM 本地双实现，框架层 `@DistributedLock` 注解在 `qiluo-framework/lock`）；轻量并发调度引擎在 `qiluo-common/core/scheduling`（`ScheduledTaskRegistry/Dispatcher/Coordinator`），DB 任务定义与执行日志在 `qiluo-system/job` + `sys_scheduled_task`/`sys_scheduled_task_log` 两表，管理页 Controller `SysJobController`（`/monitor/job`）；多租户内核在 `qiluo-common/core/tenant`（`TenantContext` 租户上下文 + `TenantStatementInterceptor` 行级隔离拦截器 + `TenantGuard` 单条资源守卫，隔离表白名单 `qiluo.tenant.tables`）。**新定时作业实现 `ScheduledTaskHandler` 注册为 Bean + 管理页注册，禁止引 quartz/sys_job**
- MyBatis XML 位于各模块 `src/main/resources/mapper/{system,ai}/`，新增 mapper XML 别放错模块。**租户隔离红线**：隔离表（sys_user/sys_dept/sys_post/sys_notice）相关 mapper 禁用含 ` where `/` from ` 词形的字符串字面量（拦截器按词边界定位注入点，字面量会误定位）；新增"共享驱动表 + 子查询引用隔离表"的 mapper 会被拦截器 fail-closed 拒绝（500），需先评审
- 运行配置唯一入口：`qiluo-admin/src/main/resources/application.yml`（数据源、Redis、`qiluo.profile` 上传目录、`qiluo.scheduling.*` 调度引擎参数、`qiluo.tenant.*` 租户隔离开关与隔离表白名单、日志级别）。日志级别以 application.yml 为唯一事实源，格式与滚动策略在 `logback-spring.xml`
- 数据清理走 `CleanupHandler` SPI（`qiluo-common/.../cleanup/CleanupHandler.java`），实现类在 system/ai 模块，由调度引擎种子任务 `dataCleanup`（`DataCleanupJobHandler`，默认每日 04:00 集群单实例，管理页可改）触发；保留天数存 `sys_config`（键 `sys.cleanup.<key>`，任务日志为 `jobLog`）

## 前端（qiluo/qiluo-ui/）

- 技术栈：Vue 3.5 + Vite + TypeScript + Naive UI + Pinia + ECharts。Node 要求 `^22.18.0 || >=24.12.0`
- 命令（在 `qiluo-ui/` 内执行）：`npm run dev`（端口 5173）· `npm run dev:mock`（`VITE_APP_MOCK` 静态门控的 mock 模式，axios adapter 层拦截、`src/mock/` 内置三角色会话与样本数据，无后端全流程可测，生产构建自动剥离）· `npm run type-check`（vue-tsc）· `npm run build`（先类型检查再构建）
- **自动导入**：vue/vue-router/pinia API 由 unplugin-auto-import 注入，Naive UI 组件由 NaiveUiResolver 自动注册——不要手写这些 import（类型声明在 `src/types/auto-imports.d.ts`、`components.d.ts`）
- 接口约定：所有请求走 `VITE_APP_BASE_API=/dev-api` 前缀，vite 代理到 `http://localhost:8080` 并去掉前缀；API 封装集中在 `src/api/{login,system,monitor,dashboard,ai}.ts`；路径别名 `@` → `src`
- UI 风格遵循 `GoogleDesignForQiLuo` 技能的 token（主色、8px 圆角、近零阴影、紧凑仪表盘密度）；主题四预设 + 自定义主色为纯前端 localStorage 持久化

## 数据库（sql/qiluo.sql）

- 单文件 27 张表：`sys_*`（用户/角色/菜单/RBAC 关联/日志/字典/参数/文件/存储配置/公告/限流/定时任务+执行日志/**多租户组织域**：sys_tenant + sys_dept + sys_post + sys_user_post（`sys_user.tenant_id`、`sys_notice.tenant_id` 租户归属列）/**服务模块开通制**：sys_service_module + sys_module_menu + sys_user_module）+ `ai_*`（模型配置/会话/消息）。RBAC、公告、AI、限流、数据清理、大屏、服务模块、定时任务种子（dataCleanup）、多租户组织域（默认租户/预置角色 company_admin/菜单 2050-2075）的初始化数据全部内置在该脚本；已有旧库升级执行文件末尾「Pro 增量升级段」（幂等）
- **服务模块开通制（Pro 核心）**：角色（RBAC）决定权限上限、服务模块开通决定实际可用面，两者取交集（`SysPermissionService.applyModuleGate`）；`base` 基础模块全账号默认开通不可取消；模块权限 = 绑定菜单及其子孙菜单 perms 并集；路由 meta 携带 `moduleKey`，前端对未开通模块弹窗引导开通。新增可开通服务时在「服务模块」管理页注册即可，无需改代码
- 改表流程：编辑 `sql/qiluo.sql` 建表/加列/加初始化数据 → 同步更新对应 domain/mapper（XML）/service → 前端如需新页面，菜单与权限字符 SQL 也写进 `qiluo.sql`（权限字符命名沿用 `system:xxx:*` 风格）

## 已知坑与边界

- **有意移除的功能不要加回**：代码生成、Quartz 重型定时任务（`sys_job` 表 + quartz 依赖）、数据权限(@DataScope)、多数据源、服务器监控均被刻意删除（定时能力已由框架轻量调度引擎承载，见上）；**部门/岗位已随多租户需求恢复（2026-10）**——现为 `sys_tenant`/`sys_dept`/`sys_post`/`sys_user_post` + 租户/部门/岗位管理页与行级隔离（`core/tenant`），不要删除或绕过（隔离表 mapper 红线见上）；`sys_user.dept_id` 已启用为用户归属部门（可空），不再是无依赖预留字段
- 默认账号 admin/admin123；开放注册与站点名称由 `sys_config` 参数控制（`sys.account.registerEnabled`、`sys.site.name`）
- `sys_file` 只存相对 key，不落完整 URL；访问地址按"当前默认存储"动态签发（云存储为预签名 URL，本地为 `/profile/upload/` 静态路径）；存储密钥 `secret_key` 回显脱敏，编辑保持掩码以免覆盖真实密钥
- 验证码背景图在 `qiluo-admin/src/main/resources/captcha/bg`（bg1~bg6.jpg），前端自绘滑块组件 `qiluo-ui/src/utils/captcha/SliderCaptcha.vue` 按 tianai 1.5.2 契约实现
- 代码/配置/日志中严禁硬编码密钥密码；敏感配置走环境变量注入
