# 七洛框架Pro（qiluo）

**轻量、现代、可扩展的后台管理系统框架** · Spring Boot 3 + Vue 3

七洛框架Pro 是一个面向中小型管理系统的精简全栈起点：保留 RBAC 权限、动态菜单路由、操作/登录日志、字典参数、文件上传、对象存储、通知公告、AI 对话、数据大屏、轻量并发调度与通用并发锁等核心能力，并在此基础上提供 **RAM 风格服务模块开通制**与**多租户 SaaS 组织管理**。不包含代码生成、Quartz 重型定时任务、数据权限、多数据源、服务器监控等重型模块。

## 界面预览

<table>
  <tr>
    <td width="50%"><img src="assert/login.png" alt="登录页" width="100%" /></td>
    <td width="50%"><img src="assert/dashboard.png" alt="首页工作台" width="100%" /></td>
  </tr>
  <tr>
    <td align="center">登录页（滑块验证码 + 品牌 Hero）</td>
    <td align="center">首页工作台</td>
  </tr>
  <tr>
    <td width="50%"><img src="assert/tenant.png" alt="租户管理" width="100%" /></td>
    <td width="50%"><img src="assert/user.png" alt="用户管理" width="100%" /></td>
  </tr>
  <tr>
    <td align="center">租户管理（公司组织 + 租户视角）</td>
    <td align="center">用户管理（组织归属选择器化）</td>
  </tr>
  <tr>
    <td width="50%"><img src="assert/profile-modules.png" alt="个人中心 · 服务授权" width="100%" /></td>
    <td width="50%" valign="top">
      <b>核心特性速览</b><br/><br/>
      • 角色权限 ∩ 服务模块开通，RAM 风格按需授权<br/>
      • 多租户行级数据隔离（租户 = 公司）<br/>
      • 超管 / 公司管理员分级与租户视角<br/>
      • 轻量并发调度引擎 + 分布式锁模板<br/>
      • Langchain4j SSE 流式 AI 对话<br/>
      • Vue 3 + Naive UI + ECharts 现代前端
    </td>
  </tr>
  <tr>
    <td align="center">个人中心 · 服务授权（按需开通/取消）</td>
    <td></td>
  </tr>
</table>

> 截图使用 `npm run dev:mock` 演示模式内置样本数据拍摄，无后端即可复现。

## 功能特性

- **RBAC 权限体系**：用户 / 角色 / 菜单 / 字典 / 参数 / 操作日志 / 登录日志，后端动态路由 + 按钮级权限指令。
- **服务模块开通制（Pro）**：角色权限决定上限、服务模块开通决定实际可用面，二者取交集；`base` 基础模块全账号默认开通不可取消，其余模块支持个人中心自助开通/取消与管理员批量授权；支持模块级限流（按模块 `api_prefix` 独立配额）。
- **多租户 SaaS 与组织管理（Pro）**：`sys_tenant` 单实体承载「租户 = 公司组织」，租户内部门树 `sys_dept` + 岗位 `sys_post` 与用户归属；`core/tenant` 提供 `TenantContext`、MyBatis `TenantStatementInterceptor` 行级隔离（正向白名单 `qiluo.tenant.tables`）与 `TenantGuard`；超级管理员 / 公司管理员分级，超管可切换租户视角。
- **轻量并发调度引擎**：自研零新增依赖的调度引擎，支持 CRON / 固定频率 / 固定延迟、节点内串行、集群单实例互斥、全量执行日志；管理页增删改启停、保存即生效、手动执行；内置 `dataCleanup` 每日清理任务。
- **通用并发锁模板**：Redis 分布式锁与 JVM 本地锁同一套 API，支持值匹配释放、看门狗续期、同线程重入；提供 `@DistributedLock` 声明式注解。
- **AI 智能对话**：Langchain4j 1.20 集成，OpenAI 兼容多模型配置管理、会话与消息持久化、SSE 流式输出。
- **对象存储与文件管理**：AWS S3 SDK v2 存储 SPI，兼容本地磁盘 / 阿里云 OSS / 腾讯云 COS / MinIO；`sys_file` 仅存相对 key，访问地址按当前默认存储动态签发；密钥回显脱敏。
- **通知公告 / 数据大屏 / 数据清理**：Markdown 公告与已读跟踪、ECharts 数据大屏、`CleanupHandler` SPI 可配置保留期清理。
- **安全与稳定性**：Spring Security + JWT、tianai-captcha 1.5.2 四类验证码（滑块/旋转/滑动还原/文字点选）、分层限流（全局 / 角色 / 服务模块 + IP 黑白名单）、XSS 过滤、操作日志 AOP。
- **现代前端体验**：Vue 3.5 + TypeScript + Naive UI + Pinia + ECharts，Google 风设计 token、四套主题预设 + 自定义主色、明暗主题、响应式布局。
- **无后端 Mock 模式**：`npm run dev:mock` 在 axios adapter 层内置三角色会话与组织域样本数据，无后端即可走通登录与组织管理全流程，生产构建自动剥离。

## 技术栈

| 端 | 技术 |
| --- | --- |
| 后端 | Spring Boot 3.5.8 · JDK 17 · MyBatis + PageHelper · Redis（Lettuce）· MySQL 5.7 / 8.0 |
| 安全 | Spring Security + JWT（jjwt）· tianai-captcha 1.5.2 |
| AI / 存储 / 导出 | Langchain4j 1.20 · AWS S3 SDK v2 · Apache POI 4.1.2 |
| 前端 | Vue 3.5 · Vite · TypeScript · Naive UI · Pinia · Vue Router · ECharts · Axios |

## 项目结构

```text
.
├── qiluo/                       # 实际项目根目录（Maven 多模块 + 前端）
│   ├── qiluo-admin/             # Web 入口：启动类 / Controller / application.yml
│   ├── qiluo-framework/         # 框架层：Security / JWT / 限流 / 验证码 / 存储 SPI
│   ├── qiluo-system/            # 系统业务：用户/角色/菜单/租户/部门/岗位/服务模块等
│   ├── qiluo-ai/                # AI 模块：Langchain4j / 会话 / 模型配置
│   ├── qiluo-common/            # 通用层：统一响应 / 多租户内核 / 并发锁 / 调度引擎
│   ├── qiluo-ui/                # 前端应用（Vue 3 + Naive UI）
│   ├── sql/qiluo.sql            # 唯一建库脚本（表结构 + 初始化数据）
│   ├── README.md                # 详细功能、配置与升级说明
│   └── wiki.md                  # 全量架构 Wiki（源码索引）
├── assert/                      # README 界面截图
├── AGENTS.md                    # 开发约定与约束
└── LICENSE                      # MIT License
```

## 快速开始

### 环境要求

- JDK 17、Maven 3.8+
- MySQL 5.7 / 8.0、Redis 6+
- Node.js `^22.18.0 || >=24.12.0`

### 1. 初始化数据库

```bash
mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS qiluo DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;"
mysql -uroot -p qiluo < qiluo/sql/qiluo.sql
```

`qiluo/sql/qiluo.sql` 一条脚本完成全部建表与初始化数据（RBAC、通知公告、AI 模型配置、分层限流、服务模块开通制、数据清理、定时任务种子、多租户组织域等）。已有旧库升级执行文件末尾「Pro 增量升级段」。

### 2. 配置环境变量

敏感配置统一通过环境变量注入（开源 main 分支不包含任何硬编码密钥或凭证）：

```bash
export QILUO_DB_URL='jdbc:mysql://localhost:3306/qiluo?useUnicode=true&characterEncoding=utf8&zeroDateTimeBehavior=convertToNull&useSSL=true&serverTimezone=GMT%2B8'
export QILUO_DB_USERNAME=root
export QILUO_DB_PASSWORD='your-db-password'
export QILUO_REDIS_HOST=localhost
export QILUO_REDIS_PORT=6379
export QILUO_REDIS_PASSWORD=''
export QILUO_TOKEN_SECRET="$(openssl rand -base64 48)"   # 必填：JWT 签名密钥
export QILUO_PROFILE_PATH=/data/qiluo/uploadPath          # 可选：上传目录
```

也可在 IDE 运行配置或部署环境中设置同名环境变量；Windows PowerShell 使用 `$env:QILUO_TOKEN_SECRET="..."`。

### 3. 启动后端

```bash
cd qiluo
mvn package
java -jar qiluo-admin/target/qiluo-admin.jar
```

默认监听 `http://localhost:8080`。

### 4. 启动前端

```bash
cd qiluo/qiluo-ui
npm i
npm run dev
```

访问 `http://localhost:5173`，`/dev-api` 请求由 Vite 代理转发至 `http://localhost:8080`。

**无后端 Mock 模式**（体验界面与组织管理全流程）：

```bash
npm run dev:mock
```

内置三种演示角色：`admin` / `huayuadmin` / `zhangsan`，密码均为 `admin123`（AI SSE 流式接口不在 mock 范围）。

### 默认账号

| 账号 | 密码 | 说明 |
| --- | --- | --- |
| admin | admin123 | 超级管理员 |

> 首次登录后请立即修改默认密码；生产环境请同时替换 `QILUO_TOKEN_SECRET` 与数据库 / Redis 凭证。

### 前端生产构建

```bash
cd qiluo/qiluo-ui
npm run build   # 先 vue-tsc 类型检查再 Vite 构建，产物在 dist/
```

## 文档

- [qiluo/README.md](qiluo/README.md)：完整功能说明、配置项、多租户/服务模块机制、升级注意事项与扩展指引
- [qiluo/wiki.md](qiluo/wiki.md)：全量架构 Wiki（Onboarding / Getting Started / Deep Dive）
- [qiluo/qiluo-ui/README.md](qiluo/qiluo-ui/README.md)：前端开发与结构约定
- [AGENTS.md](AGENTS.md)：开发约束（数据库变更只改静态 SQL、分层边界、租户隔离红线等）

## 许可证

本项目基于 [MIT License](LICENSE) 开源，作者：nyx-1037/qiluo。
