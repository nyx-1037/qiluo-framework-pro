# 七洛框架Pro（qiluo）

> 项目总览、界面预览与快速开始请见仓库根目录 [README.md](../README.md)。

## 项目简介

七洛（qiluo）Pro 版是一个轻量级管理系统框架：保留 RBAC 权限模型、动态菜单路由、操作/登录日志、字典与参数配置、文件上传、**多租户行级数据隔离**、**通用并发锁模板**与**轻量并发定时任务引擎**等核心能力，不含代码生成、Quartz 重型定时任务（sys_job）、数据权限、多数据源、服务器监控等重型模块，适合作为中小型管理系统的精简起点。

Pro 版在轻量版基础上引入 **RAM 风格服务模块开通制**（参考阿里云 RAM / 腾讯云 CAM 的按需授权与最小权限思想，做轻量化裁剪）：

- **角色决定权限上限，服务模块开通决定实际可用面**：用户有效权限 = RBAC 角色权限 ∩ 已开通服务模块权限（归属模块任一开通即保留，未绑定模块的管理域不受影响）
- **基础权限保障**：`base` 基础模块（首页工作台、个人中心、站内公告提醒）全账号默认开通且不可取消，无需任何角色即可正常登录使用
- **自助开通 / 取消授权**：个人中心「服务授权」页按需开通或取消；未开通模块的菜单在侧边栏带"未开通"标记，首次点击弹窗二次确认后即时开通
- **管理员配套**：「系统管理 → 服务模块」管理页注册模块/绑定菜单/配置自助开通开关；用户管理页「分配模块」批量授权
- **模块级限流**：分层限流在"全局统一阈值 + 角色 RPM"之外，新增"服务模块 RPM"维度（按模块 `api_prefix` 对登录用户追加独立配额，封禁仅锁该模块不锁全账号）

在服务模块开通制之上，Pro 版进一步引入**多租户 SaaS 与组织管理**（租户=公司组织，单库行级隔离，2026-10 交付）：

- **租户即公司**：`sys_tenant` 单实体承载"租户=公司组织"（避免 company 双实体），组织层级由租户内部门树 `sys_dept`（parent_id + ancestors）承担，岗位 `sys_post` 租户内平铺；用户经 `sys_user.tenant_id` 归属唯一租户（开放注册一律归属默认租户 tenant_id=1）
- **行级数据隔离**：`qiluo-common/core/tenant` 租户上下文（`TenantContext`，由 JWT 过滤器每请求写入）+ MyBatis `TenantStatementInterceptor` 拦截器对隔离表白名单（`qiluo.tenant.tables`：sys_user / sys_dept / sys_post / sys_notice）自动注入 `tenant_id` 条件/列值——业务 mapper 零侵入，解析失败按 fail-closed 拒绝
- **管理员分级**：超级管理员（userId=1，硬编码特判保留）管理全平台租户，并可「进入租户视角」以单一租户身份查看/操作；公司管理员 = 预置全局角色 `company_admin`（role_id=3）+ 用户归属租户，权限上限仍走 RBAC ∩ 服务模块闸（语义零变更）
- **组织管理页**：系统管理下新增 租户管理 / 部门管理 / 岗位管理 三页（菜单 2050-2075），用户表单的公司/部门/岗位归属字段全面选择器化（无外键 ID 手填）

- 后端：Maven 多模块，包名 `com.qiluo`，统一接口协议（AjaxResult / TableDataInfo / 动态路由 RouterVo）
- 前端：`qiluo-ui` 单页应用（Vue 3.5 + Naive UI），接口统一走 `/dev-api` 前缀代理
- 扩展能力：AI 对话（Langchain4j，SSE 流式输出）、通知公告（Markdown 渲染 + 已读跟踪）、数据大屏、可配置保留期的数据清理、多主题配色

## 技术栈

| 端 | 技术 |
| --- | --- |
| 后端 | SpringBoot 3.5.8 · JDK 17 · MyBatis（mybatis-spring-boot-starter + PageHelper 分页）· Redis（Spring Data Redis + Lettuce） |
| 安全 | Spring Security + JWT（jjwt）· tianai-captcha 1.5.2 滑块验证码 |
| AI | Langchain4j 1.20（OpenAI 兼容接口，SSE 流式对话） |
| 存储 | MySQL 5.7 / 8.0 · AWS S3 SDK v2（对象存储，兼容本地磁盘 / 阿里云 OSS / 腾讯云 COS / MinIO） |
| 文档导出 | Apache POI 4.1.2（Excel 导入导出，保留） |
| 前端 | Vue 3.5 · Vite · TypeScript · Naive UI · Pinia · Vue Router · ECharts · Axios |

## 模块结构

| 模块 | 职责 |
| --- | --- |
| `qiluo-common` | 通用层：常量、异常、注解、工具类、统一响应与分页封装、Excel/文件上传工具、**多租户内核**（`core.tenant`：`TenantContext` 租户上下文、`TenantProperties` 隔离表白名单、`TenantStatementInterceptor` 行级注入拦截器、`TenantGuard` 单条资源守卫）、**通用并发锁模板**（Redis 分布式 / JVM 本地，`core.lock`）、**轻量并发调度引擎**（`core.scheduling`：线程池触发、节点串行、集群互斥、执行日志） |
| `qiluo-framework` | 框架层：Spring Security 认证鉴权、JWT 过滤器（含租户上下文写入）、分层限流过滤器（全局/角色/服务模块三维度）、滑块验证码、AOP 操作日志、`@DistributedLock` 注解式分布式锁、对象存储客户端（SPI + S3/本地实现）、Redis 配置（含锁释放/续约 Lua 脚本） |
| `qiluo-system` | 系统业务层：用户/角色/菜单/字典/参数/日志/文件/存储配置/**租户/部门/岗位（多租户组织域）**/**服务模块开通制**（`sys_service_module` / `sys_module_menu` / `sys_user_module`）的 domain + mapper + service |
| `qiluo-ai` | AI 模块：Langchain4j 集成、模型注册表、会话/消息管理、数据清理 Handler |
| `qiluo-admin` | Web 入口：启动类 `QiluoApplication`、各业务 Controller、`application.yml` 配置、验证码背景图资源 |
| `qiluo-ui` | 前端应用：动态路由 + Naive UI 按需引入，登录/首页大屏/系统管理/系统监控页面 |

## 快速启动

1. **建库导库**：创建 MySQL 数据库（5.7 / 8.0 均可），执行根目录 `sql/qiluo.sql` 一条脚本完成全部建表与初始化数据（RBAC、通知公告、AI 对话与模型配置、分层限流、服务模块开通制、数据清理、数据大屏、并发定时任务种子均已内置，无需其他脚本）；**已有旧库（轻量版）升级**：单独执行 `sql/qiluo.sql` 文件末尾注释标明的「Pro 增量升级段」即可（幂等）
2. **配置环境变量**：`application.yml` 中敏感配置均通过环境变量注入，请勿在仓库中提交真实密钥
   - 数据源：`QILUO_DB_URL`（默认本机 `qiluo` 库）、`QILUO_DB_USERNAME`（默认 `root`）、`QILUO_DB_PASSWORD`
   - Redis：`QILUO_REDIS_HOST`、`QILUO_REDIS_PORT`、`QILUO_REDIS_PASSWORD`
   - 令牌密钥：`QILUO_TOKEN_SECRET`（**必填**，使用足够长的随机值，如 `openssl rand -base64 48`）
   - 上传目录：`QILUO_PROFILE_PATH`（可选，默认 `D:/qiluo/uploadPath`）
3. **后端打包**：项目根目录执行 `mvn package`，产物为 `qiluo-admin/target/qiluo-admin.jar`，运行 `java -jar qiluo-admin/target/qiluo-admin.jar`（或 IDE 直接启动 `QiluoApplication`），默认端口 `8080`
4. **前端启动**：`qiluo-ui` 目录执行 `npm i && npm run dev`，访问 `http://localhost:5173`；开发环境 `.env.development` 中 `VITE_APP_BASE_API=/dev-api`，由 vite 代理到 `http://localhost:8080`（转发时自动去掉前缀）；**无后端的 mock 模式**：执行 `npm run dev:mock`（`VITE_APP_MOCK=true` 静态门控，axios adapter 层拦截，`src/mock/` 内置超管/公司管理员/普通用户三角色会话与组织域样本数据，localStorage 持久化），无后端即可走通登录与组织管理全流程，生产构建自动剥离 mock 代码（AI SSE 流式接口不在 mock 范围）
5. **前端生产构建**：`npm run build`（先 `vue-tsc` 类型检查再 vite 构建），产物在 `qiluo-ui/dist`

## 默认账号

| 账号 | 密码 | 说明 |
| --- | --- | --- |
| admin | admin123 | 超级管理员 |

## 对象存储与文件上传

- 存储配置预置于 `sys_oss_config` 表的 4 行记录：`local`（默认，免配置，本地磁盘模式）、`aliyun`、`tencent`、`minio`
- `local` 模式开箱即用：文件落盘目录取 `application.yml` 中的 `qiluo.profile`（如 `D:/qiluo/uploadPath`），经 `/profile/upload/**` 静态映射访问
- 使用云存储 / MinIO：在【系统管理 → 存储配置】中填写 `endpoint`、`access_key`、`secret_key`、`bucketName`，再将该配置设为默认即可；配置列表中 `secret_key` 回显脱敏（`******`），编辑时保持掩码不会覆盖真实密钥
- 文件信息表 `sys_file` 只保存相对 key 与文件类型等元数据，不落完整 URL；访问地址按"当前默认存储"动态签发——云存储为预签名 URL（有时效），本地存储为 `/profile/upload/` 静态路径
- 生产环境建议通过环境变量等安全方式注入 `access_key` / `secret_key`，避免明文密钥入库与入库后泄露

## 并发锁与定时任务

**通用并发锁模板**（`com.qiluo.common.core.lock`）：Redis 分布式锁（多节点互斥）与本地锁（单节点）同一套 API，`SET NX PX` 占位、Lua 值匹配释放、看门狗续期、同线程重入；Redis 故障 fail-fast 不静默降级。

```java
// 模板方法：持锁执行业务，结束（含异常）自动释放
lockTemplate.execute("qiluo:lock:order:" + orderId, 3000L, 30000L, () -> pay(orderId));

// 声明式：SpEL 从入参生成锁键
@DistributedLock(key = "'order:' + #orderId", waitTime = 3000)
public void pay(Long orderId) { ... }
```

**轻量并发定时任务引擎**（`com.qiluo.common.core.scheduling`）：替代 Quartz 的自研方案，零新增依赖。多任务并行执行、节点内串行（SERIAL）、集群单实例（CLUSTER，分布式锁互斥）、执行日志全量可查；管理页「系统监控 → 定时任务」可增删改、启停、手动执行，**保存即生效、无需重启**。

- 触发：CRON（6 位）/ 固定频率 / 固定延迟；错过触发点不补跑（防爆发）
- 新作业接入：实现 `ScheduledTaskHandler` 注册为 Spring Bean → 管理页新增任务（选执行器/触发器/并发策略/执行域）即可
- 内置任务：`dataCleanup`（每日 04:00 集群单实例，保留天数仍在「数据清理」页配置）
- 引擎参数：`application.yml` 的 `qiluo.scheduling.*`（线程池/超时/Redis 故障降级策略 SKIP|RUN）
- 相关表：`sys_scheduled_task`（任务定义）、`sys_scheduled_task_log`（执行台账，走 `sys.cleanup.jobLog` 清理策略）

## 验证码

登录页使用 tianai-captcha（1.5.2）滑块验证码，后端接口 `GET /captcha/generate` 与 `POST /captcha/check`：

- 背景图位于 `qiluo-admin/src/main/resources/captcha/bg`（bg1 ~ bg6.jpg），由 `CaptchaResourceConfiguration` 注册进资源库；滑块模板/字体使用 tianai 内置默认资源
- 前端为自绘滑块组件 `qiluo-ui/src/utils/captcha/SliderCaptcha.vue`（按 tianai 1.5.2 契约实现，背景/滑块图以 base64 返回）

## 行为变更与升级注意（多租户，2026-10）

本次交付新增：多租户（`sys_tenant`，租户=公司组织）、部门管理、岗位管理、超级管理员/公司管理员分级、超管租户视角切换、行级数据隔离（`core/tenant` + MyBatis 拦截器）。升级已有环境时注意以下差异：

1. **新增表与列**：新表 `sys_tenant` / `sys_dept` / `sys_post` / `sys_user_post`；`sys_user` 加 `tenant_id` 列（存量行回填 1）并启用既有 `dept_id`，`sys_notice` 加 `tenant_id` 列（not null default 1）。已有旧库执行 `sql/qiluo.sql` 文末「Pro 增量升级段」第 8 节（幂等，MySQL 5.7/8.0 通用）。
2. **新增配置**：`qiluo.tenant.*`（`enabled` 总开关，默认 true；`debug-sql` 注入 SQL 调试日志；`tables` 隔离表白名单 [sys_user, sys_dept, sys_post, sys_notice]——新增隔离表必须同步登记，新增共享表无需登记）。
3. **新增菜单与授权**：菜单 2050-2057（租户管理）、2060-2065（部门管理）、2070-2075（岗位管理）。超管角色（role 1）全量授权；新增预置角色 role 3「公司管理员」（`company_admin`）仅授系统管理目录+用户/部门/岗位，**并补授"角色查询"按钮（menu_id=1007，`system:role:query`，用于用户表单角色下拉数据源）**；租户管理不授 company_admin（防提权）。role 2（普通角色）**不授**部门/岗位/租户菜单。
4. **迁移空窗（存量会话）**：升级部署后，存量在线会话（Redis `login_tokens:*`）不携带租户上下文字段，隔离/守卫语义退化；**重新登录后恢复隔离语义**（建议升级后清理会话或通知全部用户重新登录）。
5. **半回退警告（回滚必读）**：如需将 `qiluo.tenant.enabled` 改回 `false` 回滚隔离，**必须先停用全部非默认租户**（租户管理页启停），否则系统退化为"有 tenant_id 列但不过滤"（隔离条件不注入，仅余业务代码自身守卫）。
6. **普通角色数据面收缩（有意收紧）**：role 2 用户不获得部门/岗位/租户任何菜单，可见数据面较升级前收缩，属预期行为而非缺陷。
7. **种子公告可见性**：种子公告 `tenant_id=1`，仅默认租户用户与全量视角超管可见；**新增租户公告列表为空**，不会自动获得种子公告。

## 扩展指引：组织域（部门 / 岗位，已实现）

部门/岗位能力已随多租户需求恢复（2026-10），不再是"待回填"项：`sys_dept`（租户内树）、`sys_post`（租户内平铺）、`sys_user_post` 关联表与 `SysDept`/`SysPost` 全套 domain/mapper/service/Controller 已落地（管理页「系统管理 → 部门管理/岗位管理」）。如需参考其分层范式扩展同类功能，可查看：后端 `qiluo-system` 的 `SysTenant*`/`SysDept*`/`SysPost*` 六件套与 `qiluo-admin` 对应 Controller，前端 `qiluo-ui` 的 `views/system/{tenant,dept,post}` 页面；新增隔离表时同步登记 `qiluo.tenant.tables` 白名单。

## 相对参考框架的差异清单

**已移除：**

- 代码生成（gen 模块与 `gen_*` 表）
- Quartz 定时任务（quartz 依赖与 `sys_job` 表）——改用框架自带的轻量并发调度引擎承载（见「并发锁与定时任务」），**Quartz 方案不加回**
- 数据权限（`@DataScope` 注解、data_scope 过滤与部门树关联列）
- 多数据源（Druid / dynamic-datasource，改用 Spring Boot 默认 HikariCP 单数据源）
- 服务器监控（Server / oshi；监控菜单仅保留缓存监控 `monitor/cache` 与在线用户 `monitor/online`）

**已回补 / 新增：**

- 多租户与组织域（Pro，2026-10）：`sys_tenant`/`sys_dept`/`sys_post`/`sys_user_post` 四表 + `sys_user.tenant_id` 归属列支撑的"租户=公司"单库行级隔离（`qiluo-common/core/tenant` 六类 + MyBatis `StatementHandler` 拦截器，隔离表白名单 `qiluo.tenant.tables`）；租户/部门/岗位三管理页 + 用户归属选择器化；超管（userId=1）可切换租户视角，公司管理员为预置角色 `company_admin`；跨租户资源统一 404、租户停用即清在线会话。详见「行为变更与升级注意」
- 服务模块开通制（Pro）：`sys_service_module` / `sys_module_menu` / `sys_user_module` 三表支撑的 RAM 风格按需授权——模块注册与菜单绑定（「服务模块」管理页）、个人中心自助开通/取消（`/system/user/profile/modules*`）、用户管理页管理员授权（`/system/user/authModule`，同步刷新目标用户在线会话权限）、路由 meta 携带 `moduleKey` 供前端弹窗引导；预置 `base`（基础功能）、`ai_chat`（AI 智能对话）、`file_service`（文件云服务）、`screen`（数据大屏）四个模块。注意：**开通生效需角色已包含对应菜单权限**（角色=上限、开通=开关，普通角色默认已含全部预置服务模块菜单）；`file_service` 不门控 `system:file:upload/download`（被通用接口 `/common/upload|download` 复用，如日志导出）
- 模块级限流（Pro）：`sys.ratelimit.module.<moduleKey>` 配置项，按模块 `api_prefix` 在全局限流之外追加独立窗口/封禁键（`rate_limit:win|ban:mod:<key>:<userId>`），封禁仅锁该模块；限流页「服务模块每分钟请求数」区块统一配置
- 通知公告：`/system/notice` CRUD（Markdown 内容）+ 首页公告展示与已读跟踪（`sys_notice_read` 表，`/dashboard/notices*` 登录即可访问）
- AI 对话：Langchain4j 集成，多模型配置管理（OpenAI 兼容端点）+ 会话/消息持久化 + SSE 流式输出（`/ai/chat/stream`）
- 数据大屏：ECharts 可视化页面（`GET /dashboard/screen`）
- 数据清理：`CleanupHandler` SPI 扩展点 + 调度引擎 `dataCleanup` 任务每日 04:00 执行（保留天数存 `sys_config`，键 `sys.cleanup.<key>`，含 `jobLog`）
- 并发锁模板：Redis/本地双实现的 `LockTemplate`（值匹配释放 + 看门狗续期 + 重入）+ `@DistributedLock` 声明式注解
- 并发定时任务引擎：`ScheduledTaskHandler` SPI + DB 任务管理（sys_scheduled_task，CRUD/启停/手动执行）+ 执行日志（sys_scheduled_task_log）；多节点集群互斥、节点内串行、执行隔离
- 多主题配色：谷歌风/极简/极客/小清新四预设 + 自定义主色派生，纯前端持久化（localStorage）

**配置开关控制（默认关闭）：**

- 开放注册：`POST /register` 匿名接口 + 登录页注册入口，由参数 `sys.account.registerEnabled`（true/false）控制；注册仅插 `sys_user` 单表不挂角色，角色由管理员后续分配（Pro 下自助注册用户仍具备基础功能，可按需自助开通服务模块）
- 站点名称 / 浏览器标题：参数 `sys.site.name`、`sys.site.title`（Pro 默认值「七洛框架Pro」），经匿名接口 `GET /site/config` 下发，登录页 / 侧边栏 / 标签页标题动态渲染；登录页、侧边栏 Logo 与注册页均带 PRO 渐变徽章

**保留：**

- POI 4.1.2：`@Excel` 注解 + `ExcelUtil` 的 Excel 导入导出能力完整保留，用户/角色/日志等列表页仍可导出
- 文件按钮级权限：文件查询/上传/下载/删除（`system:file:query|upload|download|remove`），通用端点 `/common/upload|download` 同样纳入 `system:file:*` 权限控制
