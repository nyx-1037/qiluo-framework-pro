-- ----------------------------
-- 七洛框架Pro 数据库初始化脚本（一体化：全新库单脚本执行即完成全部安装）
-- 表结构说明：在通用 RBAC 权限模型基础上轻量化裁剪，叠加 RAM 风格服务模块开通制
-- 拆除：代码生成；Quartz 重型定时任务模块（改为轻量并发调度引擎承载，见 sys_scheduled_task）
--       注：部门/岗位已随多租户恢复（2026-10，见 sys_tenant/sys_dept/sys_post/sys_user_post）
-- 内置：RBAC 与动态菜单、通知公告（含已读跟踪）、AI 对话与模型配置、
--       文件上传与对象存储、分层限流（角色/服务模块双维度）、数据清理、数据大屏菜单、
--       服务模块开通制（基础权限保障 + 用户自助开通/取消 + 管理员授权）、
--       并发定时任务（引擎见 com.qiluo.common.core.scheduling）、
--       多租户组织域（租户=公司：默认租户、部门树、岗位、用户归属与预置角色 company_admin）
-- 新增：对象存储配置表 sys_oss_config、文件信息表 sys_file、
--       服务模块表 sys_service_module、模块菜单绑定表 sys_module_menu、用户模块开通表 sys_user_module、
--       定时任务表 sys_scheduled_task、定时任务执行日志表 sys_scheduled_task_log、
--       多租户组织域表 sys_tenant、sys_dept、sys_post、sys_user_post（sys_user/sys_notice 加 tenant_id 列）
-- 适用：MySQL 5.7 / 8.0（已有旧库升级：单独执行文件末尾「Pro 增量升级段」）
-- ----------------------------

-- ----------------------------
-- 1、用户信息表
-- ----------------------------
drop table if exists sys_user;
create table sys_user (
  user_id           bigint(20)      not null auto_increment    comment '用户ID',
  dept_id           bigint(20)      default null               comment '部门ID（预留，可空）',
  tenant_id         bigint(20)      default null               comment '所属租户ID',
  user_name         varchar(30)     not null                   comment '用户账号',
  nick_name         varchar(30)     not null                   comment '用户昵称',
  user_type         varchar(2)      default '00'               comment '用户类型（00系统用户）',
  email             varchar(50)     default ''                 comment '用户邮箱',
  phonenumber       varchar(11)     default ''                 comment '手机号码',
  sex               char(1)         default '0'                comment '用户性别（0男 1女 2未知）',
  avatar            varchar(100)    default ''                 comment '头像地址',
  password          varchar(100)    default ''                 comment '密码',
  status            char(1)         default '0'                comment '账号状态（0正常 1停用）',
  del_flag          char(1)         default '0'                comment '删除标志（0代表存在 2代表删除）',
  login_ip          varchar(128)    default ''                 comment '最后登录IP',
  login_date        datetime                                   comment '最后登录时间',
  pwd_update_date   datetime                                   comment '密码最后更新时间',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default null               comment '备注',
  primary key (user_id),
  key idx_dept_id (dept_id),
  key idx_user_tenant (tenant_id, status)
) engine=innodb auto_increment=100 comment = '用户信息表';

-- ----------------------------
-- 初始化-用户信息表数据
-- ----------------------------
insert into sys_user values(1, null, 1, 'admin', '七洛', '00', 'admin@example.com', '15888888888', '1', '', '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', '127.0.0.1', sysdate(), sysdate(), 'admin', sysdate(), '', null, '七洛');


-- ----------------------------
-- 2、角色信息表（轻量版：已拆除数据范围与部门树关联列）
-- ----------------------------
drop table if exists sys_role;
create table sys_role (
  role_id              bigint(20)      not null auto_increment    comment '角色ID',
  role_name            varchar(30)     not null                   comment '角色名称',
  role_key             varchar(100)    not null                   comment '角色权限字符串',
  role_sort            int(4)          not null                   comment '显示顺序',
  menu_check_strictly  tinyint(1)      default 1                  comment '菜单树选择项是否关联显示',
  status               char(1)         not null                   comment '角色状态（0正常 1停用）',
  del_flag             char(1)         default '0'                comment '删除标志（0代表存在 2代表删除）',
  create_by            varchar(64)     default ''                 comment '创建者',
  create_time          datetime                                   comment '创建时间',
  update_by            varchar(64)     default ''                 comment '更新者',
  update_time          datetime                                   comment '更新时间',
  remark               varchar(500)    default null               comment '备注',
  primary key (role_id)
) engine=innodb auto_increment=100 comment = '角色信息表';

-- ----------------------------
-- 初始化-角色信息表数据
-- ----------------------------
insert into sys_role values('1', '超级管理员', 'admin',  1, 1, '0', '0', 'admin', sysdate(), '', null, '超级管理员');
insert into sys_role values('2', '普通角色',   'common', 2, 1, '0', '0', 'admin', sysdate(), '', null, '普通角色');
insert into sys_role values('3', '公司管理员', 'company_admin', 3, 1, '0', '0', 'admin', sysdate(), '', null, '公司管理员（租户级管理）');


-- ----------------------------
-- 3、菜单权限表
-- ----------------------------
drop table if exists sys_menu;
create table sys_menu (
  menu_id           bigint(20)      not null auto_increment    comment '菜单ID',
  menu_name         varchar(50)     not null                   comment '菜单名称',
  parent_id         bigint(20)      default 0                  comment '父菜单ID',
  order_num         int(4)          default 0                  comment '显示顺序',
  path              varchar(200)    default ''                 comment '路由地址',
  component         varchar(255)    default null               comment '组件路径',
  query             varchar(255)    default null               comment '路由参数',
  route_name        varchar(50)     default ''                 comment '路由名称',
  is_frame          int(1)          default 1                  comment '是否为外链（0是 1否）',
  is_cache          int(1)          default 0                  comment '是否缓存（0缓存 1不缓存）',
  menu_type         char(1)         default ''                 comment '菜单类型（M目录 C菜单 F按钮）',
  visible           char(1)         default 0                  comment '菜单状态（0显示 1隐藏）',
  status            char(1)         default 0                  comment '菜单状态（0正常 1停用）',
  perms             varchar(100)    default null               comment '权限标识',
  icon              varchar(100)    default '#'                comment '菜单图标',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default ''                 comment '备注',
  primary key (menu_id)
) engine=innodb auto_increment=2080 comment = '菜单权限表';

-- ----------------------------
-- 初始化-菜单信息表数据
-- ----------------------------
-- 一级菜单
insert into sys_menu values('1', '系统管理', '0', '1', 'system',           null, '', '', 1, 0, 'M', '0', '0', '', 'system',   'admin', sysdate(), '', null, '系统管理目录');
insert into sys_menu values('2', '系统监控', '0', '2', 'monitor',          null, '', '', 1, 0, 'M', '0', '0', '', 'monitor',  'admin', sysdate(), '', null, '系统监控目录');
insert into sys_menu values('5', 'AI 应用',  '0', '3', 'ai',   null,             '', '', 1, 0, 'M', '0', '0', '',                'sparkles', 'admin', sysdate(), '', null, 'AI应用目录');
insert into sys_menu values('4', '七洛官网', '0', '4', 'http://qiluo.vip', null, '', '', 0, 0, 'M', '0', '0', '', 'guide',    'admin', sysdate(), '', null, '七洛官网地址');
insert into sys_menu values('2026', '配置中心', '0', '5', 'configcenter', null, '', '', 1, 0, 'M', '0', '0', '', 'configcenter', 'admin', sysdate(), '', null, '配置中心目录（访问限流、模型配置等参数页）');
-- 二级菜单（系统管理）
insert into sys_menu values('2022', '数据大屏', '1', '1', 'screen', 'system/screen/index', '', '', 1, 0, 'C', '0', '0', 'system:screen:list', 'screen', 'admin', sysdate(), '', null, '数据大屏菜单（运营级统计）');
insert into sys_menu values('100',  '用户管理', '1',   '2', 'user',       'system/user/index',        '', '', 1, 0, 'C', '0', '0', 'system:user:list',        'user',          'admin', sysdate(), '', null, '用户管理菜单');
insert into sys_menu values('101',  '角色管理', '1',   '3', 'role',       'system/role/index',        '', '', 1, 0, 'C', '0', '0', 'system:role:list',        'peoples',       'admin', sysdate(), '', null, '角色管理菜单');
insert into sys_menu values('102',  '菜单管理', '1',   '4', 'menu',       'system/menu/index',        '', '', 1, 0, 'C', '0', '0', 'system:menu:list',        'tree-table',    'admin', sysdate(), '', null, '菜单管理菜单');
insert into sys_menu values('105',  '字典管理', '1',   '5', 'dict',       'system/dict/index',        '', '', 1, 0, 'C', '0', '0', 'system:dict:list',        'dict',          'admin', sysdate(), '', null, '字典管理菜单');
insert into sys_menu values('106',  '参数设置', '1',   '6', 'config',     'system/config/index',      '', '', 1, 0, 'C', '0', '0', 'system:config:list',      'edit',          'admin', sysdate(), '', null, '参数设置菜单');
insert into sys_menu values('107',  '通知公告', '1',   '7', 'notice',     'system/notice/index',      '', '', 1, 0, 'C', '0', '0', 'system:notice:list',      'message',       'admin', sysdate(), '', null, '通知公告菜单');
insert into sys_menu values('108',  '日志管理', '1',   '8', 'log',        '',                         '', '', 1, 0, 'M', '0', '0', '',                        'log',           'admin', sysdate(), '', null, '日志管理菜单');
insert into sys_menu values('2000', '文件管理', '1', '9', 'file',      'system/file/index',        '', '', 1, 0, 'C', '0', '0', 'system:file:list',        'upload',        'admin', sysdate(), '', null, '文件管理菜单');
insert into sys_menu values('2005', '存储配置', '1', '10', 'oss',       'system/oss/index',         '', '', 1, 0, 'C', '0', '0', 'system:oss:list',         'server',        'admin', sysdate(), '', null, '存储配置菜单');
-- 二级菜单（系统监控）
insert into sys_menu values('109',  '在线用户', '2',   '1', 'online',     'monitor/online/index',     '', '', 1, 0, 'C', '0', '0', 'monitor:online:list',     'online',        'admin', sysdate(), '', null, '在线用户菜单');
insert into sys_menu values('2019', '数据清理', '2', '3', 'cleanup', 'monitor/cleanup/index', '', '', 1, 0, 'C', '0', '0', 'monitor:cleanup:list', 'log', 'admin', sysdate(), '', null, '数据清理菜单（库表体量与日志清理）');
insert into sys_menu values('113',  '缓存监控', '2',   '5', 'cache',      'monitor/cache/index',      '', '', 1, 0, 'C', '0', '0', 'monitor:cache:list',      'redis',         'admin', sysdate(), '', null, '缓存监控菜单');
insert into sys_menu values('114',  '缓存列表', '2',   '6', 'cacheList',  'monitor/cache/list',       '', '', 1, 0, 'C', '0', '0', 'monitor:cache:list',      'redis-list',    'admin', sysdate(), '', null, '缓存列表菜单');
-- 二级菜单（AI 应用 / 配置中心）
insert into sys_menu values('2010', 'AI 对话',  '5',    '1', 'chat', 'ai/chat/index',  '', '', 1, 0, 'C', '0', '0', 'ai:chat:list',    'chat',     'admin', sysdate(), '', null, 'AI在线对话菜单');
insert into sys_menu values('2023', '访问限流', '2026', '1', 'ratelimit', 'monitor/ratelimit/index', '', '', 1, 0, 'C', '0', '0', 'monitor:ratelimit:list', 'log', 'admin', sysdate(), '', null, '分层限流管控（角色每分钟请求数、IP 黑白名单、验证码/封禁阈值、封禁解禁、限流日志）');
insert into sys_menu values('2011', '模型配置', '2026', '2', 'model', 'ai/model/index', '', '', 1, 0, 'C', '0', '0', 'ai:model:list',   'server',   'admin', sysdate(), '', null, 'AI模型配置菜单');
-- 三级菜单（日志管理）
insert into sys_menu values('500',  '操作日志', '108', '1', 'operlog',    'monitor/operlog/index',    '', '', 1, 0, 'C', '0', '0', 'monitor:operlog:list',    'form',          'admin', sysdate(), '', null, '操作日志菜单');
insert into sys_menu values('501',  '登录日志', '108', '2', 'logininfor', 'monitor/logininfor/index', '', '', 1, 0, 'C', '0', '0', 'monitor:logininfor:list', 'logininfor',    'admin', sysdate(), '', null, '登录日志菜单');
-- 用户管理按钮
insert into sys_menu values('1000', '用户查询', '100', '1',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:user:query',          '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1001', '用户新增', '100', '2',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:user:add',            '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1002', '用户修改', '100', '3',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:user:edit',           '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1003', '用户删除', '100', '4',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:user:remove',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1004', '用户导出', '100', '5',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:user:export',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1005', '用户导入', '100', '6',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:user:import',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1006', '重置密码', '100', '7',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:user:resetPwd',       '#', 'admin', sysdate(), '', null, '');
-- 角色管理按钮
insert into sys_menu values('1007', '角色查询', '101', '1',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:role:query',          '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1008', '角色新增', '101', '2',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:role:add',            '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1009', '角色修改', '101', '3',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:role:edit',           '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1010', '角色删除', '101', '4',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:role:remove',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1011', '角色导出', '101', '5',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:role:export',         '#', 'admin', sysdate(), '', null, '');
-- 菜单管理按钮
insert into sys_menu values('1012', '菜单查询', '102', '1',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:menu:query',          '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1013', '菜单新增', '102', '2',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:menu:add',            '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1014', '菜单修改', '102', '3',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:menu:edit',           '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1015', '菜单删除', '102', '4',  '', '', '', '', 1, 0, 'F', '0', '0', 'system:menu:remove',         '#', 'admin', sysdate(), '', null, '');
-- 字典管理按钮
insert into sys_menu values('1025', '字典查询', '105', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dict:query',          '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1026', '字典新增', '105', '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dict:add',            '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1027', '字典修改', '105', '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dict:edit',           '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1028', '字典删除', '105', '4', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dict:remove',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1029', '字典导出', '105', '5', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dict:export',         '#', 'admin', sysdate(), '', null, '');
-- 参数设置按钮
insert into sys_menu values('1030', '参数查询', '106', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:config:query',        '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1031', '参数新增', '106', '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:config:add',          '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1032', '参数修改', '106', '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:config:edit',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1033', '参数删除', '106', '4', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:config:remove',       '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1034', '参数导出', '106', '5', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:config:export',       '#', 'admin', sysdate(), '', null, '');
-- 通知公告按钮
insert into sys_menu values('1035', '公告查询', '107', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:notice:query',  '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1036', '公告新增', '107', '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:notice:add',    '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1037', '公告修改', '107', '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:notice:edit',   '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1038', '公告删除', '107', '4', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:notice:remove', '#', 'admin', sysdate(), '', null, '');
-- 操作日志按钮
insert into sys_menu values('1039', '操作查询', '500', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:operlog:query',      '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1040', '操作删除', '500', '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:operlog:remove',     '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1041', '日志导出', '500', '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:operlog:export',     '#', 'admin', sysdate(), '', null, '');
-- 登录日志按钮
insert into sys_menu values('1042', '登录查询', '501', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:logininfor:query',   '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1043', '登录删除', '501', '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:logininfor:remove',  '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1044', '日志导出', '501', '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:logininfor:export',  '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1045', '账户解锁', '501', '4', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:logininfor:unlock',  '#', 'admin', sysdate(), '', null, '');
-- 在线用户按钮
insert into sys_menu values('1046', '在线查询', '109', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:online:query',       '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('1048', '单条强退', '109', '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:online:forceLogout', '#', 'admin', sysdate(), '', null, '');
-- 数据清理按钮
insert into sys_menu values('2020', '立即清理', '2019', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:cleanup:run',  '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2021', '策略修改', '2019', '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:cleanup:edit', '#', 'admin', sysdate(), '', null, '');
-- 访问限流按钮
insert into sys_menu values('2024', '限流配置修改', '2023', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:ratelimit:edit', '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2025', '封禁手动解禁', '2023', '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:ratelimit:unban', '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2027', '限流日志清空', '2023', '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:ratelimit:remove', '#', 'admin', sysdate(), '', null, '');
-- AI 对话 / 模型配置按钮
insert into sys_menu values('2012', '会话新增',   '2010', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'ai:chat:add',        '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2013', '会话重命名', '2010', '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'ai:chat:edit',       '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2014', '会话删除',   '2010', '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'ai:chat:remove',     '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2015', '模型查询',   '2011', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'ai:model:query',     '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2016', '模型新增',   '2011', '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'ai:model:add',       '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2017', '模型修改',   '2011', '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'ai:model:edit',      '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2018', '模型删除',   '2011', '4', '#', '', '', '', 1, 0, 'F', '0', '0', 'ai:model:remove',    '#', 'admin', sysdate(), '', null, '');
-- 文件管理按钮
insert into sys_menu values('2001', '文件查询', '2000', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:file:query',          '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2002', '文件上传', '2000', '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:file:upload',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2003', '文件下载', '2000', '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:file:download',       '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2004', '文件删除', '2000', '4', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:file:remove',         '#', 'admin', sysdate(), '', null, '');
-- 存储配置按钮
insert into sys_menu values('2006', '存储查询', '2005', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:oss:query',           '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2007', '存储新增', '2005', '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:oss:add',             '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2008', '存储修改', '2005', '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:oss:edit',            '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2009', '存储删除', '2005', '4', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:oss:remove',          '#', 'admin', sysdate(), '', null, '');
-- 服务模块按钮（服务模块开通制管理页）
insert into sys_menu values('2030', '服务模块', '1',   '11', 'module', 'system/module/index', '', '', 1, 0, 'C', '0', '0', 'system:module:list', 'apps', 'admin', sysdate(), '', null, '服务模块开通制管理（模块注册、菜单绑定、自助开通开关、模块级限流前缀）');
insert into sys_menu values('2031', '模块查询', '2030', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:module:query',        '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2032', '模块新增', '2030', '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:module:add',          '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2033', '模块修改', '2030', '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:module:edit',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2034', '模块删除', '2030', '4', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:module:remove',       '#', 'admin', sysdate(), '', null, '');

-- 定时任务管理菜单（并发调度引擎：任务定义/启停/手动执行/执行日志）
insert into sys_menu values('2040', '定时任务', '2',  '4', 'job',   'monitor/job/index', '', '', 1, 0, 'C', '0', '0', 'monitor:job:list',          'clock', 'admin', sysdate(), '', null, '并发定时任务管理（CRON/固定周期触发、SERIAL/PARALLEL 并发、CLUSTER/INSTANCE 执行域、手动执行、执行日志）');
insert into sys_menu values('2041', '任务查询', '2040', '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:query',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2042', '任务新增', '2040', '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:add',           '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2043', '任务修改', '2040', '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:edit',          '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2044', '任务删除', '2040', '4', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:remove',        '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2045', '任务执行', '2040', '5', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:run',           '#', 'admin', sysdate(), '', null, '手动执行一次（与定时触发同一套并发/集群准入控制）');
insert into sys_menu values('2046', '任务启停', '2040', '6', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:changeStatus',  '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2047', '日志查询', '2040', '7', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:queryLog',      '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2048', '日志清空', '2040', '8', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:removeLog',     '#', 'admin', sysdate(), '', null, '');

-- 租户/部门/岗位管理菜单（多租户组织域，固定 menu_id 2050-2075，避开现有 1-2048）
insert into sys_menu values('2050', '租户管理', '1',   '12', 'tenant',     'system/tenant/index',      '', '', 1, 0, 'C', '0', '0', 'system:tenant:list',      'company',       'admin', sysdate(), '', null, '租户管理（公司组织）菜单（超管专用）');
insert into sys_menu values('2051', '租户查询', '2050', '1',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:tenant:query',        '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2052', '租户新增', '2050', '2',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:tenant:add',          '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2053', '租户修改', '2050', '3',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:tenant:edit',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2054', '租户删除', '2050', '4',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:tenant:remove',       '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2055', '租户启停', '2050', '5',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:tenant:changeStatus', '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2056', '分配管理员', '2050', '6', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:tenant:assignAdmin',  '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2057', '切换视角', '2050', '7',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:tenant:switch',       '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2060', '部门管理', '1',   '13', 'dept',       'system/dept/index',        '', '', 1, 0, 'C', '0', '0', 'system:dept:list',        'tree',          'admin', sysdate(), '', null, '部门管理菜单（租户内部门树）');
insert into sys_menu values('2061', '部门查询', '2060', '1',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dept:query',          '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2062', '部门新增', '2060', '2',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dept:add',            '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2063', '部门修改', '2060', '3',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dept:edit',           '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2064', '部门删除', '2060', '4',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dept:remove',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2065', '部门启停', '2060', '5',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dept:changeStatus',   '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2070', '岗位管理', '1',   '14', 'post',       'system/post/index',        '', '', 1, 0, 'C', '0', '0', 'system:post:list',        'post',          'admin', sysdate(), '', null, '岗位管理菜单（租户内岗位平铺）');
insert into sys_menu values('2071', '岗位查询', '2070', '1',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:post:query',          '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2072', '岗位新增', '2070', '2',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:post:add',            '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2073', '岗位修改', '2070', '3',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:post:edit',           '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2074', '岗位删除', '2070', '4',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:post:remove',         '#', 'admin', sysdate(), '', null, '');
insert into sys_menu values('2075', '岗位启停', '2070', '5',  '#', '', '', '', 1, 0, 'F', '0', '0', 'system:post:changeStatus',   '#', 'admin', sysdate(), '', null, '');


-- ----------------------------
-- 4、用户和角色关联表  用户N-1角色
-- ----------------------------
drop table if exists sys_user_role;
create table sys_user_role (
  user_id   bigint(20) not null comment '用户ID',
  role_id   bigint(20) not null comment '角色ID',
  primary key(user_id, role_id)
) engine=innodb comment = '用户和角色关联表';

-- ----------------------------
-- 初始化-用户和角色关联表数据
-- ----------------------------
insert into sys_user_role values ('1', '1');


-- ----------------------------
-- 5、角色和菜单关联表  角色1-N菜单
-- ----------------------------
drop table if exists sys_role_menu;
create table sys_role_menu (
  role_id   bigint(20) not null comment '角色ID',
  menu_id   bigint(20) not null comment '菜单ID',
  primary key(role_id, menu_id)
) engine=innodb comment = '角色和菜单关联表';

-- ----------------------------
-- 初始化-角色和菜单关联表数据
-- 超级管理员(role_id=1)在代码中默认拥有全部菜单，此处显式授权新增菜单；
-- 普通角色(role_id=2)按轻量版菜单全集授权
-- ----------------------------
insert into sys_role_menu values ('2', '1');
insert into sys_role_menu values ('2', '2');
insert into sys_role_menu values ('2', '4');
insert into sys_role_menu values ('2', '100');
insert into sys_role_menu values ('2', '101');
insert into sys_role_menu values ('2', '102');
insert into sys_role_menu values ('2', '105');
insert into sys_role_menu values ('2', '106');
insert into sys_role_menu values ('2', '108');
insert into sys_role_menu values ('2', '109');
insert into sys_role_menu values ('2', '113');
insert into sys_role_menu values ('2', '114');
insert into sys_role_menu values ('2', '500');
insert into sys_role_menu values ('2', '501');
insert into sys_role_menu values ('2', '1000');
insert into sys_role_menu values ('2', '1001');
insert into sys_role_menu values ('2', '1002');
insert into sys_role_menu values ('2', '1003');
insert into sys_role_menu values ('2', '1004');
insert into sys_role_menu values ('2', '1005');
insert into sys_role_menu values ('2', '1006');
insert into sys_role_menu values ('2', '1007');
insert into sys_role_menu values ('2', '1008');
insert into sys_role_menu values ('2', '1009');
insert into sys_role_menu values ('2', '1010');
insert into sys_role_menu values ('2', '1011');
insert into sys_role_menu values ('2', '1012');
insert into sys_role_menu values ('2', '1013');
insert into sys_role_menu values ('2', '1014');
insert into sys_role_menu values ('2', '1015');
insert into sys_role_menu values ('2', '1025');
insert into sys_role_menu values ('2', '1026');
insert into sys_role_menu values ('2', '1027');
insert into sys_role_menu values ('2', '1028');
insert into sys_role_menu values ('2', '1029');
insert into sys_role_menu values ('2', '1030');
insert into sys_role_menu values ('2', '1031');
insert into sys_role_menu values ('2', '1032');
insert into sys_role_menu values ('2', '1033');
insert into sys_role_menu values ('2', '1034');
insert into sys_role_menu values ('2', '1039');
insert into sys_role_menu values ('2', '1040');
insert into sys_role_menu values ('2', '1041');
insert into sys_role_menu values ('2', '1042');
insert into sys_role_menu values ('2', '1043');
insert into sys_role_menu values ('2', '1044');
insert into sys_role_menu values ('2', '1045');
insert into sys_role_menu values ('2', '1046');
insert into sys_role_menu values ('2', '1048');
-- 文件管理/存储配置 菜单授权（管理员角色 + 普通角色）
insert into sys_role_menu values ('1', '2000');
insert into sys_role_menu values ('1', '2001');
insert into sys_role_menu values ('1', '2002');
insert into sys_role_menu values ('1', '2003');
insert into sys_role_menu values ('1', '2004');
insert into sys_role_menu values ('1', '2005');
insert into sys_role_menu values ('1', '2006');
insert into sys_role_menu values ('1', '2007');
insert into sys_role_menu values ('1', '2008');
insert into sys_role_menu values ('1', '2009');
insert into sys_role_menu values ('2', '2000');
insert into sys_role_menu values ('2', '2001');
insert into sys_role_menu values ('2', '2002');
insert into sys_role_menu values ('2', '2003');
insert into sys_role_menu values ('2', '2004');
insert into sys_role_menu values ('2', '2005');
insert into sys_role_menu values ('2', '2006');
insert into sys_role_menu values ('2', '2007');
insert into sys_role_menu values ('2', '2008');
insert into sys_role_menu values ('2', '2009');
-- 服务模块可开通资格（普通角色含以下菜单后，用户在个人中心开通对应服务模块即可用；
-- 开通生效需角色已包含绑定菜单权限——角色是权限上限、模块开通是实际可用面）
insert into sys_role_menu values ('2', '5');
insert into sys_role_menu values ('2', '2010');
insert into sys_role_menu values ('2', '2012');
insert into sys_role_menu values ('2', '2013');
insert into sys_role_menu values ('2', '2014');
insert into sys_role_menu values ('2', '2022');
-- 服务模块管理菜单（仅管理员角色显式授权，普通角色不授）
insert into sys_role_menu values ('1', '2030');
insert into sys_role_menu values ('1', '2031');
insert into sys_role_menu values ('1', '2032');
insert into sys_role_menu values ('1', '2033');
insert into sys_role_menu values ('1', '2034');
-- 定时任务管理菜单（并发调度引擎管理台，仅管理员角色授权）
insert into sys_role_menu values ('1', '2040');
insert into sys_role_menu values ('1', '2041');
insert into sys_role_menu values ('1', '2042');
insert into sys_role_menu values ('1', '2043');
insert into sys_role_menu values ('1', '2044');
insert into sys_role_menu values ('1', '2045');
insert into sys_role_menu values ('1', '2046');
insert into sys_role_menu values ('1', '2047');
insert into sys_role_menu values ('1', '2048');
-- 租户/部门/岗位菜单授权：超管(role_id=1)全量显式授权；公司管理员(role_id=3)仅授系统管理目录+用户管理+部门/岗位（租户管理不授，防提权）；
-- 普通角色(role_id=2)不授部门/岗位/租户菜单（V1 收紧，发布说明标注）
insert into sys_role_menu values ('1', '2050');
insert into sys_role_menu values ('1', '2051');
insert into sys_role_menu values ('1', '2052');
insert into sys_role_menu values ('1', '2053');
insert into sys_role_menu values ('1', '2054');
insert into sys_role_menu values ('1', '2055');
insert into sys_role_menu values ('1', '2056');
insert into sys_role_menu values ('1', '2057');
insert into sys_role_menu values ('1', '2060');
insert into sys_role_menu values ('1', '2061');
insert into sys_role_menu values ('1', '2062');
insert into sys_role_menu values ('1', '2063');
insert into sys_role_menu values ('1', '2064');
insert into sys_role_menu values ('1', '2065');
insert into sys_role_menu values ('1', '2070');
insert into sys_role_menu values ('1', '2071');
insert into sys_role_menu values ('1', '2072');
insert into sys_role_menu values ('1', '2073');
insert into sys_role_menu values ('1', '2074');
insert into sys_role_menu values ('1', '2075');
-- 公司管理员：系统管理目录 + 用户管理（查询/新增/修改/删除/重置密码）+ 部门/岗位全按钮；租户管理(2050-2057)不授
insert into sys_role_menu values ('3', '1');
insert into sys_role_menu values ('3', '100');
insert into sys_role_menu values ('3', '1000');
insert into sys_role_menu values ('3', '1001');
insert into sys_role_menu values ('3', '1002');
insert into sys_role_menu values ('3', '1003');
insert into sys_role_menu values ('3', '1006');
insert into sys_role_menu values ('3', '1007'); -- 角色查询：用户表单角色下拉数据源 /system/role/optionselect 所需（G7）
insert into sys_role_menu values ('3', '2060');
insert into sys_role_menu values ('3', '2061');
insert into sys_role_menu values ('3', '2062');
insert into sys_role_menu values ('3', '2063');
insert into sys_role_menu values ('3', '2064');
insert into sys_role_menu values ('3', '2065');
insert into sys_role_menu values ('3', '2070');
insert into sys_role_menu values ('3', '2071');
insert into sys_role_menu values ('3', '2072');
insert into sys_role_menu values ('3', '2073');
insert into sys_role_menu values ('3', '2074');
insert into sys_role_menu values ('3', '2075');


-- ----------------------------
-- 6、操作日志记录
-- ----------------------------
drop table if exists sys_oper_log;
create table sys_oper_log (
  oper_id           bigint(20)      not null auto_increment    comment '日志主键',
  title             varchar(50)     default ''                 comment '模块标题',
  business_type     int(2)          default 0                  comment '业务类型（0其它 1新增 2修改 3删除）',
  method            varchar(200)    default ''                 comment '方法名称',
  request_method    varchar(10)     default ''                 comment '请求方式',
  operator_type     int(1)          default 0                  comment '操作类别（0其它 1后台用户 2手机端用户）',
  oper_name         varchar(50)     default ''                 comment '操作人员',
  oper_url          varchar(255)    default ''                 comment '请求URL',
  oper_ip           varchar(128)    default ''                 comment '主机地址',
  oper_location     varchar(255)    default ''                 comment '操作地点',
  oper_param        varchar(2000)   default ''                 comment '请求参数',
  json_result       varchar(2000)   default ''                 comment '返回参数',
  status            int(1)          default 0                  comment '操作状态（0正常 1异常）',
  error_msg         varchar(2000)   default ''                 comment '错误消息',
  oper_time         datetime                                   comment '操作时间',
  cost_time         bigint(20)      default 0                  comment '消耗时间',
  primary key (oper_id),
  key idx_sys_oper_log_bt (business_type),
  key idx_sys_oper_log_s  (status),
  key idx_sys_oper_log_ot (oper_time)
) engine=innodb auto_increment=100 comment = '操作日志记录';


-- ----------------------------
-- 7、字典类型表
-- ----------------------------
drop table if exists sys_dict_type;
create table sys_dict_type
(
  dict_id          bigint(20)      not null auto_increment    comment '字典主键',
  dict_name        varchar(100)    default ''                 comment '字典名称',
  dict_type        varchar(100)    default ''                 comment '字典类型',
  status           char(1)         default '0'                comment '状态（0正常 1停用）',
  create_by        varchar(64)     default ''                 comment '创建者',
  create_time      datetime                                   comment '创建时间',
  update_by        varchar(64)     default ''                 comment '更新者',
  update_time      datetime                                   comment '更新时间',
  remark           varchar(500)    default null               comment '备注',
  primary key (dict_id),
  unique (dict_type)
) engine=innodb auto_increment=100 comment = '字典类型表';

insert into sys_dict_type values(1,  '用户性别', 'sys_user_sex',        '0', 'admin', sysdate(), '', null, '用户性别列表');
insert into sys_dict_type values(2,  '菜单状态', 'sys_show_hide',       '0', 'admin', sysdate(), '', null, '菜单状态列表');
insert into sys_dict_type values(3,  '系统开关', 'sys_normal_disable',  '0', 'admin', sysdate(), '', null, '系统开关列表');
insert into sys_dict_type values(6,  '系统是否', 'sys_yes_no',          '0', 'admin', sysdate(), '', null, '系统是否列表');
insert into sys_dict_type values(9,  '操作类型', 'sys_oper_type',       '0', 'admin', sysdate(), '', null, '操作类型列表');
insert into sys_dict_type values(10, '系统状态', 'sys_common_status',   '0', 'admin', sysdate(), '', null, '登录状态列表');
insert into sys_dict_type values(11, '公告类型', 'sys_notice_type',   '0', 'admin', sysdate(), '', null, '通知公告类型列表');
insert into sys_dict_type values(12, '公告状态', 'sys_notice_status', '0', 'admin', sysdate(), '', null, '通知公告状态列表');


-- ----------------------------
-- 8、字典数据表
-- ----------------------------
drop table if exists sys_dict_data;
create table sys_dict_data
(
  dict_code        bigint(20)      not null auto_increment    comment '字典编码',
  dict_sort        int(4)          default 0                  comment '字典排序',
  dict_label       varchar(100)    default ''                 comment '字典标签',
  dict_value       varchar(100)    default ''                 comment '字典键值',
  dict_type        varchar(100)    default ''                 comment '字典类型',
  list_class       varchar(100)    default null               comment '表格回显样式',
  is_default       char(1)         default 'N'                comment '是否默认（Y是 N否）',
  status           char(1)         default '0'                comment '状态（0正常 1停用）',
  create_by        varchar(64)     default ''                 comment '创建者',
  create_time      datetime                                   comment '创建时间',
  update_by        varchar(64)     default ''                 comment '更新者',
  update_time      datetime                                   comment '更新时间',
  remark           varchar(500)    default null               comment '备注',
  primary key (dict_code)
) engine=innodb auto_increment=100 comment = '字典数据表';

insert into sys_dict_data values(1,  1,  '男',       '0',       'sys_user_sex',        '',        'Y', '0', 'admin', sysdate(), '', null, '性别男');
insert into sys_dict_data values(2,  2,  '女',       '1',       'sys_user_sex',        '',        'N', '0', 'admin', sysdate(), '', null, '性别女');
insert into sys_dict_data values(3,  3,  '未知',     '2',       'sys_user_sex',        '',        'N', '0', 'admin', sysdate(), '', null, '性别未知');
insert into sys_dict_data values(4,  1,  '显示',     '0',       'sys_show_hide',       'primary', 'Y', '0', 'admin', sysdate(), '', null, '显示菜单');
insert into sys_dict_data values(5,  2,  '隐藏',     '1',       'sys_show_hide',       'danger',  'N', '0', 'admin', sysdate(), '', null, '隐藏菜单');
insert into sys_dict_data values(6,  1,  '正常',     '0',       'sys_normal_disable',  'primary', 'Y', '0', 'admin', sysdate(), '', null, '正常状态');
insert into sys_dict_data values(7,  2,  '停用',     '1',       'sys_normal_disable',  'danger',  'N', '0', 'admin', sysdate(), '', null, '停用状态');
insert into sys_dict_data values(12, 1,  '是',       'Y',       'sys_yes_no',          'primary', 'Y', '0', 'admin', sysdate(), '', null, '系统默认是');
insert into sys_dict_data values(13, 2,  '否',       'N',       'sys_yes_no',          'danger',  'N', '0', 'admin', sysdate(), '', null, '系统默认否');
insert into sys_dict_data values(18, 99, '其他',     '0',       'sys_oper_type',       'info',    'N', '0', 'admin', sysdate(), '', null, '其他操作');
insert into sys_dict_data values(19, 1,  '新增',     '1',       'sys_oper_type',       'info',    'N', '0', 'admin', sysdate(), '', null, '新增操作');
insert into sys_dict_data values(20, 2,  '修改',     '2',       'sys_oper_type',       'info',    'N', '0', 'admin', sysdate(), '', null, '修改操作');
insert into sys_dict_data values(21, 3,  '删除',     '3',       'sys_oper_type',       'danger',  'N', '0', 'admin', sysdate(), '', null, '删除操作');
insert into sys_dict_data values(22, 4,  '授权',     '4',       'sys_oper_type',       'primary', 'N', '0', 'admin', sysdate(), '', null, '授权操作');
insert into sys_dict_data values(23, 5,  '导出',     '5',       'sys_oper_type',       'warning', 'N', '0', 'admin', sysdate(), '', null, '导出操作');
insert into sys_dict_data values(24, 6,  '导入',     '6',       'sys_oper_type',       'warning', 'N', '0', 'admin', sysdate(), '', null, '导入操作');
insert into sys_dict_data values(25, 7,  '强退',     '7',       'sys_oper_type',       'danger',  'N', '0', 'admin', sysdate(), '', null, '强退操作');
insert into sys_dict_data values(27, 9,  '清空数据', '9',       'sys_oper_type',       'danger',  'N', '0', 'admin', sysdate(), '', null, '清空操作');
insert into sys_dict_data values(28, 1,  '成功',     '0',       'sys_common_status',   'primary', 'N', '0', 'admin', sysdate(), '', null, '正常状态');
insert into sys_dict_data values(29, 2,  '失败',     '1',       'sys_common_status',   'danger',  'N', '0', 'admin', sysdate(), '', null, '停用状态');
insert into sys_dict_data values(30, 1, '通知', '1', 'sys_notice_type',   'warning', 'Y', '0', 'admin', sysdate(), '', null, '通知');
insert into sys_dict_data values(31, 2, '公告', '2', 'sys_notice_type',   'success', 'N', '0', 'admin', sysdate(), '', null, '公告');
insert into sys_dict_data values(32, 1, '正常', '0', 'sys_notice_status', 'primary', 'Y', '0', 'admin', sysdate(), '', null, '正常状态');
insert into sys_dict_data values(33, 2, '关闭', '1', 'sys_notice_status', 'danger',  'N', '0', 'admin', sysdate(), '', null, '关闭状态');


-- ----------------------------
-- 9、参数配置表
-- ----------------------------
drop table if exists sys_config;
create table sys_config (
  config_id         int(5)          not null auto_increment    comment '参数主键',
  config_name       varchar(100)    default ''                 comment '参数名称',
  config_key        varchar(100)    default ''                 comment '参数键名',
  config_value      varchar(500)    default ''                 comment '参数键值',
  config_type       char(1)         default 'N'                comment '系统内置（Y是 N否）',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default null               comment '备注',
  primary key (config_id)
) engine=innodb auto_increment=100 comment = '参数配置表';

insert into sys_config values(2, '用户管理-账号初始密码',         'sys.user.initPassword',            '123456',        'Y', 'admin', sysdate(), '', null, '初始化密码 123456' );
insert into sys_config values(4, '账号自助-验证码开关',           'sys.account.captchaEnabled',       'true',          'Y', 'admin', sysdate(), '', null, '是否开启验证码功能（true开启，false关闭）');
insert into sys_config values(5, '账号自助-开放注册开关',         'sys.account.registerEnabled',      'false',         'Y', 'admin', sysdate(), '', null, '是否开放自助注册（true开启，false关闭）；开启后登录页显示注册入口');
insert into sys_config values(9, '站点设置-站点名称',             'sys.site.name',                    '七洛框架Pro',   'Y', 'admin', sysdate(), '', null, '侧边栏 Logo 与登录页展示的站点名称');
insert into sys_config values(10, '站点设置-浏览器标题',          'sys.site.title',                   '七洛框架Pro',   'Y', 'admin', sysdate(), '', null, '浏览器标签页标题（登录页与后台通用）');
insert into sys_config values(6, '用户登录-黑名单列表',           'sys.login.blackIPList',            '',              'Y', 'admin', sysdate(), '', null, '设置登录IP黑名单限制，多个匹配项以;分隔，支持匹配（*通配、网段）');
insert into sys_config values(7, '用户管理-初始密码修改策略',     'sys.account.initPasswordModify',   '1',             'Y', 'admin', sysdate(), '', null, '0：初始密码修改策略关闭，没有任何提示，1：提醒用户，如果未修改初始密码，则在登录时就会提醒修改密码对话框');
insert into sys_config values(8, '用户管理-账号密码更新周期',     'sys.account.passwordValidateDays', '0',             'Y', 'admin', sysdate(), '', null, '密码更新周期（填写数字，数据初始化值为0不限制，若修改必须为大于0小于365的正整数），如果超过这个周期登录系统时，则在登录时就会提醒修改密码对话框');
insert into sys_config values(11, '数据清理-操作日志保留天数',   'sys.cleanup.operLog',       '90',  'Y', 'admin', sysdate(), '', null, 'sys_oper_log 按保留天数自动清理，0 为停用（数据清理页可改）');
insert into sys_config values(12, '数据清理-登录日志保留天数',   'sys.cleanup.logininfor',    '90',  'Y', 'admin', sysdate(), '', null, 'sys_logininfor 按保留天数自动清理，0 为停用（数据清理页可改）');
insert into sys_config values(13, '数据清理-AI消息保留天数',     'sys.cleanup.aiChatMessage', '180', 'Y', 'admin', sysdate(), '', null, 'ai_chat_message 按保留天数自动清理，0 为停用（数据清理页可改）');
insert into sys_config values(14, '分层限流总开关',                   'sys.ratelimit.enabled',           'true', 'Y', 'admin', sysdate(), '', null, '关闭后分层限流整体停用（黑白名单一并失效；接口上的注解式 @RateLimiter 不受影响）');
insert into sys_config values(15, '分层限流-角色默认每分钟请求数',     'sys.ratelimit.defaultRpm',        '120',  'Y', 'admin', sysdate(), '', null, '未单独配置的角色按此 RPM 限流，0 为不限流');
insert into sys_config values(16, '分层限流-单IP每分钟请求数',         'sys.ratelimit.ipRpm',             '300',  'Y', 'admin', sysdate(), '', null, 'IP 维度上限（含匿名请求），0 为不限流');
insert into sys_config values(17, '分层限流-验证码线（RPM百分比）',    'sys.ratelimit.captchaRatio',      '80',   'Y', 'admin', sysdate(), '', null, '达到该角色/IP RPM 的百分比触发滑块验证码（429）');
insert into sys_config values(18, '分层限流-封禁线（RPM百分比）',      'sys.ratelimit.banRatio',          '120',  'Y', 'admin', sysdate(), '', null, '达到该角色/IP RPM 的百分比临时封禁 IP 与用户（423），必须大于验证码线');
insert into sys_config values(19, '分层限流-临时封禁时长（分钟）',     'sys.ratelimit.banMinutes',        '10',   'Y', 'admin', sysdate(), '', null, '触发封禁后自动恢复的等待时间，也可在限流页手动解禁');
insert into sys_config values(20, '分层限流-验证码信任期（分钟）',     'sys.ratelimit.captchaPassMinutes', '10',  'Y', 'admin', sysdate(), '', null, '滑块验证通过后的信任期，期内不再弹验证码（计数与封禁线照常）');
insert into sys_config values(21, '分层限流-角色[admin]每分钟请求数',  'sys.ratelimit.role.admin',        '600',  'Y', 'admin', sysdate(), '', null, '超管角色示例：超管(userId=1)用户维度默认不限流，此键供页面展示与策略参考');
insert into sys_config values(22, '分层限流-IP白名单',                'sys.ratelimit.ipWhitelist',        '',    'Y', 'admin', sysdate(), '', null, '受信地址跳过所有限流；分号分隔、支持 * 通配（如 192.168.1.*;10.0.0.5），限流页可改');
insert into sys_config values(23, '分层限流-IP黑名单',                'sys.ratelimit.ipBlacklist',        '',    'Y', 'admin', sysdate(), '', null, '拒绝地址直接 423；分号分隔、支持 * 通配（如 203.0.113.7），仅作用于 API 请求（登录专用黑名单 sys.login.blackIPList 不受影响），限流页可改');
insert into sys_config values(24, '数据清理-限流日志保留天数',        'sys.cleanup.rateLimitLog',         '30',  'Y', 'admin', sysdate(), '', null, 'sys_rate_limit_log 按保留天数自动清理，0 为停用（数据清理页可改）');
insert into sys_config values(29, '账号自助-验证码类型',              'sys.account.captchaTypes',         'SLIDER', 'Y', 'admin', sysdate(), '', null, '验证码类型：SLIDER滑块、ROTATE旋转、CONCAT滑动还原、WORD_IMAGE_CLICK文字点选；单值固定，逗号分隔则每次生成随机混用，缺省或值非法时回落滑块（改后即热生效）');


-- ----------------------------
-- 10、系统访问记录
-- ----------------------------
drop table if exists sys_logininfor;
create table sys_logininfor (
  info_id        bigint(20)     not null auto_increment   comment '访问ID',
  user_name      varchar(50)    default ''                comment '用户账号',
  ipaddr         varchar(128)   default ''                comment '登录IP地址',
  login_location varchar(255)   default ''                comment '登录地点',
  browser        varchar(50)    default ''                comment '浏览器类型',
  os             varchar(50)    default ''                comment '操作系统',
  status         char(1)        default '0'               comment '登录状态（0成功 1失败）',
  msg            varchar(255)   default ''                comment '提示消息',
  login_time     datetime                                 comment '访问时间',
  primary key (info_id),
  key idx_sys_logininfor_s  (status),
  key idx_sys_logininfor_lt (login_time)
) engine=innodb auto_increment=100 comment = '系统访问记录';


-- ----------------------------
-- 11、对象存储配置表（新增）
-- ----------------------------
drop table if exists sys_oss_config;
create table sys_oss_config (
  oss_config_id     bigint(20)      not null auto_increment    comment '配置ID',
  config_key        varchar(20)     default ''                 comment '配置键（aliyun/tencent/minio/local）',
  access_key        varchar(255)    default ''                 comment '访问密钥',
  secret_key        varchar(255)    default ''                 comment '秘密密钥',
  endpoint          varchar(255)    default ''                 comment '对象存储端点',
  bucket_name       varchar(255)    default ''                 comment '存储桶名称',
  is_https          char(1)         default 'N'                comment '是否HTTPS（Y是 N否）',
  status            char(1)         default '1'                comment '状态（0默认存储 1停用）',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default null               comment '备注',
  primary key (oss_config_id)
) engine=innodb auto_increment=5 comment = '对象存储配置表';

-- ----------------------------
-- 初始化-对象存储配置表数据（密钥留空待填，local 为默认存储）
-- ----------------------------
insert into sys_oss_config values(1, 'aliyun',  '', '', 'https://oss-cn-hangzhou.aliyuncs.com',  'qiluo', 'Y', '1', 'admin', sysdate(), '', null, '阿里云对象存储（密钥待填）');
insert into sys_oss_config values(2, 'tencent', '', '', 'https://cos.ap-guangzhou.myqcloud.com', 'qiluo', 'Y', '1', 'admin', sysdate(), '', null, '腾讯云对象存储（密钥待填）');
insert into sys_oss_config values(3, 'minio',   '', '', 'http://127.0.0.1:9000',                 'qiluo', 'N', '1', 'admin', sysdate(), '', null, 'MinIO 对象存储（密钥待填）');
insert into sys_oss_config values(4, 'local',   '', '', '',                                      '',      'N', '0', 'admin', sysdate(), '', null, '本地存储（默认）');


-- ----------------------------
-- 12、文件信息表（新增）
-- ----------------------------
drop table if exists sys_file;
create table sys_file (
  file_id           bigint(20)      not null auto_increment    comment '文件ID',
  file_name         varchar(100)    default ''                 comment '存储对象名（生成名）',
  original_name     varchar(100)    default ''                 comment '原始文件名',
  file_key          varchar(500)    default ''                 comment '对象存储相对key',
  file_type         varchar(20)     default ''                 comment '存储类型（对应sys_oss_config.config_key）',
  mime_type         varchar(100)    default ''                 comment 'MIME类型',
  file_size         bigint(20)      default 0                  comment '文件大小（字节）',
  remark            varchar(500)    default null               comment '备注',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  primary key (file_id),
  key idx_file_type (file_type)
) engine=innodb auto_increment=100 comment = '文件信息表';


-- ----------------------------
-- 13、通知公告表（公告内容为 Markdown 文本）
-- ----------------------------
drop table if exists sys_notice;
create table sys_notice (
  notice_id      bigint(20)      not null auto_increment    comment '公告ID',
  notice_title   varchar(100)    not null                   comment '公告标题',
  notice_type    char(1)         not null                   comment '公告类型（1通知 2公告）',
  notice_content longtext        default null               comment '公告内容（Markdown）',
  status         char(1)         default '0'                comment '公告状态（0正常 1关闭）',
  create_by      varchar(64)     default ''                 comment '创建者',
  create_time    datetime                                   comment '创建时间',
  update_by      varchar(64)     default ''                 comment '更新者',
  update_time    datetime                                   comment '更新时间',
  remark         varchar(255)    default null               comment '备注',
  tenant_id      bigint(20)      not null default 1         comment '所属租户ID',
  primary key (notice_id)
) engine=innodb auto_increment=100 comment = '通知公告表';

-- ----------------------------
-- 14、公告已读记录表
-- ----------------------------
drop table if exists sys_notice_read;
create table sys_notice_read (
  read_id        bigint(20)      not null auto_increment    comment '已读记录ID',
  notice_id      bigint(20)      not null                   comment '公告ID',
  user_id        bigint(20)      not null                   comment '用户ID',
  read_time      datetime                                   comment '已读时间',
  primary key (read_id),
  unique key uk_notice_user (notice_id, user_id)
) engine=innodb auto_increment=100 comment = '公告已读记录表';

-- ----------------------------
-- 初始化-种子公告（首页/公告列表演示数据）
-- ----------------------------
insert into sys_notice values(1, '欢迎使用七洛框架Pro', '2', '欢迎使用**七洛框架Pro**！\n\n本系统是一个轻量级管理系统框架（Pro 版），内置：\n\n- 基于角色的权限控制（RBAC）与动态菜单路由\n- RAM 风格服务模块开通制：基础功能全账号默认可用，AI 对话、文件云服务、数据大屏等服务按需自助开通/取消\n- 通知公告（支持已读跟踪）\n- AI 在线对话与模型配置\n- 文件上传与多对象存储\n- 分层限流：全局统一阈值 + 角色/服务模块双维度单独配额\n\n使用建议：在个人中心「服务授权」页按需开通服务模块；在右上角「系统设置」中挑选喜欢的主题配色。', '0', 'admin', sysdate(), '', null, '种子公告', 1);
insert into sys_notice values(2, '系统上线通知', '1', '七洛框架Pro已完成部署上线。\n\n各业务系统接入或二次开发前，请先阅读项目 `AGENTS.md` 与 `README.md` 中的模块边界与开发约定。', '0', 'admin', sysdate(), '', null, '种子公告', 1);


-- ----------------------------
-- 15、限流日志表（验证码挑战/临时封禁/黑名单拒绝事件）
-- ----------------------------
drop table if exists sys_rate_limit_log;
create table sys_rate_limit_log (
  log_id      bigint(20)      not null auto_increment    comment '日志ID',
  type        char(1)         not null default '1'       comment '事件类型（1验证码挑战 2临时封禁 3黑名单拒绝）',
  user_name   varchar(50)     default ''                 comment '触发用户（匿名空）',
  ipaddr      varchar(128)    default ''                 comment '触发IP',
  uri         varchar(255)    default ''                 comment '请求URI',
  msg         varchar(255)    default ''                 comment '事件描述',
  log_time    datetime                                   comment '事件时间',
  primary key (log_id),
  key idx_rate_limit_log_type (type),
  key idx_rate_limit_log_lt (log_time)
) engine=innodb auto_increment=100 comment = '限流日志表';


-- ----------------------------
-- 16、服务模块表（RAM 风格服务开通制：角色决定权限上限，模块开通决定实际可用面）
-- ----------------------------
drop table if exists sys_service_module;
create table sys_service_module (
  module_id         bigint(20)      not null auto_increment    comment '模块ID',
  module_key        varchar(50)     not null                   comment '模块键（唯一，如 base/ai_chat/file_service）',
  module_name       varchar(50)     not null                   comment '模块名称',
  description       varchar(500)    default ''                 comment '模块描述',
  icon              varchar(100)    default '#'                comment '模块图标',
  is_base           char(1)         default '0'                comment '是否基础模块（1是：全账号默认开通且不可取消，仅一条）',
  self_open         char(1)         default '1'                comment '是否允许用户自助开通/取消（1是 0否：仅管理员授权）',
  api_prefix        varchar(500)    default ''                 comment 'API前缀（分号分隔，模块级限流路由用，如 /ai/chat;/system/file）',
  status            char(1)         default '0'                comment '模块状态（0启用 1停用）',
  sort              int(4)          default 0                  comment '显示顺序',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default null               comment '备注',
  primary key (module_id),
  unique key uk_service_module_key (module_key)
) engine=innodb auto_increment=100 comment = '服务模块表';

-- ----------------------------
-- 初始化-服务模块表数据（基础模块 + 三个自助服务模块）
-- ----------------------------
insert into sys_service_module values(1, 'base',         '基础功能',   '首页工作台、个人中心与站内公告提醒，所有账号默认开通且不可取消', 'home',    '1', '0', '',                     '0', '1', 'admin', sysdate(), '', null, '基础模块（全账号保障）');
insert into sys_service_module values(2, 'ai_chat',      'AI 智能对话', '在线 AI 对话服务：多会话管理、流式回复、深度思考',               'chat',    '0', '1', '/ai/chat',             '0', '2', 'admin', sysdate(), '', null, '绑定菜单：AI 应用目录及其下对话功能；开通生效需角色已包含绑定菜单权限');
insert into sys_service_module values(3, 'file_service', '文件云服务', '文件管理（页面/查询/删除）：本地/阿里云/腾讯云/MinIO 多存储后端；通用上传/下载（如日志导出）不受此模块门控', 'upload',  '0', '1', '/system/file',         '0', '3', 'admin', sysdate(), '', null, '绑定菜单：文件管理页面/查询/删除；通用上传下载走 RBAC 不门控');
insert into sys_service_module values(4, 'screen',       '数据大屏',   '运营级数据大屏：用户/角色/文件/AI 用量聚合统计',                 'screen',  '0', '1', '/dashboard/screen',    '0', '4', 'admin', sysdate(), '', null, '绑定菜单：数据大屏；开通生效需角色已包含绑定菜单权限');


-- ----------------------------
-- 17、服务模块菜单绑定表（模块权限 = 绑定菜单及其全部子孙菜单的 perms 并集）
-- ----------------------------
drop table if exists sys_module_menu;
create table sys_module_menu (
  module_id   bigint(20) not null comment '模块ID',
  menu_id     bigint(20) not null comment '菜单ID',
  primary key(module_id, menu_id)
) engine=innodb comment = '服务模块菜单绑定表';

-- ----------------------------
-- 初始化-模块菜单绑定数据（与 sys_service_module 种子一一对应）
-- ----------------------------
-- ai_chat：AI 应用目录 + AI 对话菜单 + 会话按钮
insert into sys_module_menu values (2, 5);
insert into sys_module_menu values (2, 2010);
insert into sys_module_menu values (2, 2012);
insert into sys_module_menu values (2, 2013);
insert into sys_module_menu values (2, 2014);
-- file_service：文件管理页面/查询/删除按钮（不含上传/下载按钮——
-- system:file:upload/download 同时被通用接口 /common/upload|download 复用（如日志导出），
-- 纳入模块门控会误伤未开通用户的框架原生功能，通用上传下载回归 RBAC 管控）
insert into sys_module_menu values (3, 2000);
insert into sys_module_menu values (3, 2001);
insert into sys_module_menu values (3, 2004);
-- screen：数据大屏菜单
insert into sys_module_menu values (4, 2022);
-- base：基础功能不绑定菜单（首页/个人中心/公告提醒为登录即可访问的接口，不参与权限门控）


-- ----------------------------
-- 18、用户模块开通表（用户N-1服务模块；open_type：1自助开通 2管理员授权）
-- ----------------------------
drop table if exists sys_user_module;
create table sys_user_module (
  user_id     bigint(20)  not null comment '用户ID',
  module_id   bigint(20)  not null comment '模块ID',
  open_type   char(1)     default '1' comment '开通方式（1自助开通 2管理员授权）',
  open_time   datetime                 comment '开通时间',
  primary key (user_id, module_id)
) engine=innodb comment = '用户模块开通表';


-- ----------------------------
-- 19、AI模型配置表（动态模型配置，密钥回显掩码******，编辑遇掩码不覆盖）
-- ----------------------------
drop table if exists ai_model_config;
create table ai_model_config (
  model_id          bigint(20)      not null auto_increment    comment '模型配置ID',
  config_key        varchar(64)     not null                   comment '配置键（唯一，模型注册/缓存标识）',
  model_name        varchar(100)    default ''                 comment '显示名称',
  provider          varchar(32)     default 'openai'           comment '供应商类型（openai=OpenAI兼容协议）',
  base_url          varchar(255)    default ''                 comment 'API基础地址（OpenAI兼容端点）',
  api_key           varchar(255)    default ''                 comment 'API密钥（列表与详情回显为******）',
  model             varchar(100)    default ''                 comment '模型标识（如 deepseek-chat / qwen-plus）',
  system_prompt     varchar(2000)   default null               comment '系统提示词（可空）',
  temperature       double          default 0.7                comment '温度（0-2）',
  max_tokens        int(11)         default null               comment '单次回复最大输出token数（空则跟随服务端默认）',
  max_messages      int(11)         default 20                 comment '携带历史消息条数（上下文窗口）',
  timeout_seconds   int(11)         default 120                comment '请求超时时间（秒）',
  supports_thinking char(1)         default '1'                comment '是否支持深度思考（0否 1是）',
  is_default        char(1)         default '0'                comment '是否默认模型（0否 1是）',
  status            char(1)         default '0'                comment '状态（0正常 1停用）',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default null               comment '备注',
  primary key (model_id),
  unique key uk_ai_model_config_key (config_key)
) engine=innodb auto_increment=100 comment = 'AI模型配置表';

-- ----------------------------
-- 初始化-AI模型配置表数据（OpenAI兼容示例，默认停用，管理员填入 base_url/model/api_key 后启用）
-- ----------------------------
insert into ai_model_config (config_key, model_name, provider, base_url, api_key, model, temperature, max_messages, timeout_seconds, supports_thinking, is_default, status, create_by, create_time, remark)
values ('example-compat', 'OpenAI兼容示例', 'openai', 'https://api.deepseek.com/v1', '', 'deepseek-chat', 0.7, 20, 120, '1', '0', '1', 'admin', sysdate(), '示例配置：填入任意 OpenAI 兼容端点的 base_url / model / api_key 后启用');


-- ----------------------------
-- 20、AI对话会话表
-- ----------------------------
drop table if exists ai_chat_session;
create table ai_chat_session (
  session_id        bigint(20)      not null auto_increment    comment '会话ID',
  user_id           bigint(20)      not null default 0         comment '所属用户ID',
  title             varchar(100)    default '新对话'           comment '会话标题',
  model_id          bigint(20)      default null               comment '模型配置ID（关联ai_model_config，失效时回退默认模型）',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  primary key (session_id),
  key idx_ai_session_user (user_id),
  key idx_ai_session_model (model_id)
) engine=innodb auto_increment=100 comment = 'AI对话会话表';


-- ----------------------------
-- 21、AI对话消息表
-- ----------------------------
drop table if exists ai_chat_message;
create table ai_chat_message (
  message_id        bigint(20)      not null auto_increment    comment '消息ID',
  session_id        bigint(20)      not null default 0         comment '会话ID（关联ai_chat_session）',
  role              varchar(16)     not null default 'user'    comment '角色（user/assistant）',
  content           mediumtext                                 comment '消息内容',
  thinking          mediumtext                                 comment '思考/推理过程内容（可空）',
  thinking_depth    varchar(16)     default 'none'             comment '生成时的思考深度（none/low/medium/high）',
  model_name        varchar(100)    default ''                 comment '实际使用模型标识（快照，配置删除后历史可读）',
  total_tokens      int(11)         default null               comment '本次回复token用量',
  create_time       datetime                                   comment '创建时间',
  primary key (message_id),
  key idx_ai_message_session (session_id)
) engine=innodb auto_increment=100 comment = 'AI对话消息表';


-- ----------------------------
-- 22、定时任务表（并发调度引擎承载：定义与执行分离，触发/并发/集群互斥由引擎承担）
-- ----------------------------
drop table if exists sys_scheduled_task;
create table sys_scheduled_task (
  task_id       bigint(20)      not null auto_increment    comment '任务ID',
  task_key      varchar(64)     not null                   comment '任务键（唯一，字母开头仅含字母数字下划线）',
  task_name     varchar(50)     not null                   comment '任务名称',
  handler_bean  varchar(64)     not null                   comment '执行器Bean名（ScheduledTaskHandler实现的Spring Bean）',
  trigger_type  varchar(16)     not null default 'CRON'    comment '触发类型（CRON/FIXED_RATE/FIXED_DELAY）',
  cron_expr     varchar(64)     default null               comment 'Cron表达式（6位：秒 分 时 日 月 周）',
  fixed_seconds bigint(20)      default null               comment '固定周期秒数（FIXED_RATE/FIXED_DELAY 类型必填）',
  concurrency   varchar(16)     not null default 'SERIAL'  comment '并发策略（SERIAL上次未结束则跳过/PARALLEL允许并行）',
  scope         varchar(16)     not null default 'CLUSTER' comment '执行域（CLUSTER集群单实例/INSTANCE每节点都执行）',
  timeout_ms    bigint(20)      not null default 0         comment '超时毫秒数（0=不限；仅观察标记不中断线程）',
  enabled       char(1)         not null default '0'       comment '状态（0启用 1停用）',
  run_count     bigint(20)      default 0                  comment '累计执行次数（含跳过）',
  last_run_time datetime        default null               comment '最近一次执行时间',
  last_result   varchar(16)     default ''                 comment '最近一次执行结果（SUCCESS/FAILED/TIMEOUT/SKIPPED）',
  create_by     varchar(64)     default ''                 comment '创建者',
  create_time   datetime                                   comment '创建时间',
  update_by     varchar(64)     default ''                 comment '更新者',
  update_time   datetime                                   comment '更新时间',
  remark        varchar(500)    default null               comment '备注',
  primary key (task_id),
  unique key uk_scheduled_task_key (task_key)
) engine=innodb auto_increment=100 comment = '定时任务表';

-- ----------------------------
-- 23、定时任务执行日志表（每次触发一条，含跳过：runId贯穿链路，nodeId标记执行节点）
-- ----------------------------
drop table if exists sys_scheduled_task_log;
create table sys_scheduled_task_log (
  log_id         bigint(20)      not null auto_increment   comment '日志ID',
  task_id        bigint(20)      default null              comment '任务ID（任务删除后为空，task_key 快照仍可读）',
  task_key       varchar(64)     not null default ''       comment '任务键（快照）',
  task_name      varchar(50)     default ''                comment '任务名称（快照）',
  node_id        varchar(100)    default ''                comment '执行节点标识（主机-pid-启动戳）',
  run_id         varchar(32)     default ''                comment '本次执行ID（一次触发一个）',
  trigger_source varchar(16)     default 'SCHEDULE'        comment '触发来源（SCHEDULE定时/MANUAL手动/STARTUP启动）',
  fire_time      datetime        default null              comment '触发时刻',
  end_time       datetime        default null              comment '结束时刻',
  duration_ms    bigint(20)      default 0                 comment '耗时毫秒',
  outcome        varchar(16)     default ''                comment '执行结果（SUCCESS/FAILED/TIMEOUT/SKIPPED）',
  skip_code      varchar(16)     default ''                comment '跳过原因（RUNNING/CLUSTER_BUSY/LOCK_FAIL/DISABLED/NO_HANDLER）',
  msg            varchar(500)    default ''                comment '执行信息（异常摘要 / 跳过说明）',
  log_time       datetime                                   comment '记录时间',
  primary key (log_id),
  key idx_scheduled_task_log_key (task_key),
  key idx_scheduled_task_log_lt (log_time)
) engine=innodb auto_increment=100 comment = '定时任务执行日志表';

-- ----------------------------
-- 初始化-定时任务种子（数据清理：由调度引擎承载，替代原 @Scheduled 硬编码触发，
-- 保留天数仍在【系统监控-数据清理】页配置 sys.cleanup.*，口径与原实现一致）
-- ----------------------------
insert into sys_scheduled_task (task_id, task_key, task_name, handler_bean, trigger_type, cron_expr, fixed_seconds, concurrency, scope, timeout_ms, enabled, run_count, last_result, create_by, create_time, remark)
values (1, 'dataCleanup', '数据清理', 'dataCleanupJobHandler', 'CRON', '0 0 4 * * ?', null, 'SERIAL', 'CLUSTER', 0, '0', 0, '', 'admin', sysdate(), '每日 04:00 对保留天数>0 的清理目标按时间截点清理；集群单实例，多节点部署也只由一个节点执行');


-- ----------------------------
-- 24、租户信息表（租户=公司组织，层级由租户内部门树承担；超管管理面，自身不隔离）
-- ----------------------------
drop table if exists sys_tenant;
create table sys_tenant (
  tenant_id         bigint(20)      not null auto_increment    comment '租户ID',
  tenant_code       varchar(64)     not null                   comment '租户编码（字母开头仅含字母数字下划线，活记录范围唯一，应用层校验）',
  tenant_name       varchar(50)     not null                   comment '租户名称',
  contact_user_name varchar(50)     default ''                 comment '联系人',
  contact_phone     varchar(11)     default ''                 comment '联系电话',
  status            char(1)         default '0'                comment '租户状态（0正常 1停用）',
  del_flag          char(1)         default '0'                comment '删除标志（0代表存在 2代表删除）',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default null               comment '备注',
  primary key (tenant_id),
  key idx_tenant_code (tenant_code)
) engine=innodb auto_increment=100 comment = '租户表';

-- ----------------------------
-- 初始化-租户信息表数据（默认租户：admin 归属，禁停用，禁删除）
-- ----------------------------
insert into sys_tenant values(1, 'default', '平台默认租户', 'admin', '15888888888', '0', '0', 'admin', sysdate(), '', null, '默认租户（admin 归属，禁停用）');

-- ----------------------------
-- 25、部门信息表（租户内 parent_id 树，ancestors 组树与防环）
-- ----------------------------
drop table if exists sys_dept;
create table sys_dept (
  dept_id           bigint(20)      not null auto_increment    comment '部门ID',
  tenant_id         bigint(20)      default null               comment '所属租户ID',
  parent_id         bigint(20)      default 0                  comment '父部门ID（0=一级部门）',
  ancestors         varchar(500)    default ''                 comment '祖级列表（如 0,1,5；组树与防环用）',
  dept_name         varchar(50)     not null                   comment '部门名称（同租户内唯一，应用层校验）',
  leader_user_id    bigint(20)      default null               comment '负责人用户ID',
  phone             varchar(11)     default ''                 comment '联系电话',
  order_num         int(4)          default 0                  comment '显示顺序',
  status            char(1)         default '0'                comment '部门状态（0正常 1停用）',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default null               comment '备注',
  primary key (dept_id),
  key idx_dept_tenant (tenant_id, parent_id)
) engine=innodb auto_increment=100 comment = '部门信息表';

-- ----------------------------
-- 26、岗位信息表（租户内平铺）
-- ----------------------------
drop table if exists sys_post;
create table sys_post (
  post_id           bigint(20)      not null auto_increment    comment '岗位ID',
  tenant_id         bigint(20)      default null               comment '所属租户ID',
  post_code         varchar(64)     not null                   comment '岗位编码（同租户内唯一，应用层校验）',
  post_name         varchar(50)     not null                   comment '岗位名称（同租户内唯一，应用层校验）',
  order_num         int(4)          default 0                  comment '显示顺序',
  status            char(1)         default '0'                comment '岗位状态（0正常 1停用）',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default null               comment '备注',
  primary key (post_id),
  key idx_post_tenant (tenant_id, status)
) engine=innodb auto_increment=100 comment = '岗位信息表';

-- ----------------------------
-- 27、用户和岗位关联表  用户N-N岗位
-- ----------------------------
drop table if exists sys_user_post;
create table sys_user_post (
  user_id   bigint(20) not null comment '用户ID',
  post_id   bigint(20) not null comment '岗位ID',
  primary key(user_id, post_id),
  key idx_user_post_post (post_id)
) engine=innodb comment = '用户和岗位关联表';


-- ----------------------------
-- ============================
-- 【Pro 增量升级段】已有旧库（轻量版）升级到 Pro 时，单独执行本段即可；
-- 全新库执行上方完整脚本即可，无需重复执行本段。
-- ============================
-- 1、站点品牌更新
update sys_config set config_value = '七洛框架Pro' where config_key in ('sys.site.name', 'sys.site.title');

-- 2、服务模块开通制三表（与上方建表语句一致，IF NOT EXISTS 幂等）
create table if not exists sys_service_module (
  module_id         bigint(20)      not null auto_increment    comment '模块ID',
  module_key        varchar(50)     not null                   comment '模块键（唯一，如 base/ai_chat/file_service）',
  module_name       varchar(50)     not null                   comment '模块名称',
  description       varchar(500)    default ''                 comment '模块描述',
  icon              varchar(100)    default '#'                comment '模块图标',
  is_base           char(1)         default '0'                comment '是否基础模块（1是：全账号默认开通且不可取消，仅一条）',
  self_open         char(1)         default '1'                comment '是否允许用户自助开通/取消（1是 0否：仅管理员授权）',
  api_prefix        varchar(500)    default ''                 comment 'API前缀（分号分隔，模块级限流路由用）',
  status            char(1)         default '0'                comment '模块状态（0启用 1停用）',
  sort              int(4)          default 0                  comment '显示顺序',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default null               comment '备注',
  primary key (module_id),
  unique key uk_service_module_key (module_key)
) engine=innodb auto_increment=100 comment = '服务模块表';

create table if not exists sys_module_menu (
  module_id   bigint(20) not null comment '模块ID',
  menu_id     bigint(20) not null comment '菜单ID',
  primary key(module_id, menu_id)
) engine=innodb comment = '服务模块菜单绑定表';

create table if not exists sys_user_module (
  user_id     bigint(20)  not null comment '用户ID',
  module_id   bigint(20)  not null comment '模块ID',
  open_type   char(1)     default '1' comment '开通方式（1自助开通 2管理员授权）',
  open_time   datetime                 comment '开通时间',
  primary key (user_id, module_id)
) engine=innodb comment = '用户模块开通表';

-- 3、模块种子（幂等：按 module_key 去重）
insert ignore into sys_service_module (module_id, module_key, module_name, description, icon, is_base, self_open, api_prefix, status, sort, create_by, create_time, remark)
values
(1, 'base',         '基础功能',   '首页工作台、个人中心与站内公告提醒，所有账号默认开通且不可取消', 'home',   '1', '0', '',                     '0', '1', 'admin', sysdate(), '基础模块（全账号保障）'),
(2, 'ai_chat',      'AI 智能对话', '在线 AI 对话服务：多会话管理、流式回复、深度思考',               'chat',   '0', '1', '/ai/chat',             '0', '2', 'admin', sysdate(), '绑定菜单：AI 应用目录及其下对话功能；开通生效需角色已包含绑定菜单权限'),
(3, 'file_service', '文件云服务', '文件管理（页面/查询/删除）：本地/阿里云/腾讯云/MinIO 多存储后端；通用上传/下载（如日志导出）不受此模块门控', 'upload', '0', '1', '/system/file',         '0', '3', 'admin', sysdate(), '绑定菜单：文件管理页面/查询/删除；通用上传下载走 RBAC 不门控'),
(4, 'screen',       '数据大屏',   '运营级数据大屏：用户/角色/文件/AI 用量聚合统计',                 'screen', '0', '1', '/dashboard/screen',    '0', '4', 'admin', sysdate(), '绑定菜单：数据大屏；开通生效需角色已包含绑定菜单权限');

-- 4、服务模块管理菜单（幂等：固定 menu_id；仅管理员角色授权）
insert ignore into sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
values
(2030, '服务模块', 1, '11', 'module', 'system/module/index', '', '', 1, 0, 'C', '0', '0', 'system:module:list', 'apps', 'admin', sysdate(), '', null, '服务模块开通制管理（模块注册、菜单绑定、自助开通开关、模块级限流前缀）'),
(2031, '模块查询', 2030, '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:module:query', '#', 'admin', sysdate(), '', null, ''),
(2032, '模块新增', 2030, '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:module:add', '#', 'admin', sysdate(), '', null, ''),
(2033, '模块修改', 2030, '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:module:edit', '#', 'admin', sysdate(), '', null, ''),
(2034, '模块删除', 2030, '4', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:module:remove', '#', 'admin', sysdate(), '', null, '');
insert ignore into sys_role_menu values ('1', '2030');
insert ignore into sys_role_menu values ('1', '2031');
insert ignore into sys_role_menu values ('1', '2032');
insert ignore into sys_role_menu values ('1', '2033');
insert ignore into sys_role_menu values ('1', '2034');

-- 5、模块菜单绑定种子（幂等）
insert ignore into sys_module_menu values (2, 5);
insert ignore into sys_module_menu values (2, 2010);
insert ignore into sys_module_menu values (2, 2012);
insert ignore into sys_module_menu values (2, 2013);
insert ignore into sys_module_menu values (2, 2014);
-- file_service 不绑定 2002/2003（上传/下载按钮）：system:file:upload/download 被通用接口
-- /common/upload|download 复用（如日志导出），纳入模块门控会误伤未开通用户的原生功能；
-- 已执行过旧版增量段的库需清理历史绑定（幂等）
delete from sys_module_menu where module_id = 3 and menu_id in (2002, 2003);
insert ignore into sys_module_menu values (3, 2000);
insert ignore into sys_module_menu values (3, 2001);
insert ignore into sys_module_menu values (3, 2004);
insert ignore into sys_module_menu values (4, 2022);

-- 6、普通角色服务模块可开通资格（幂等；开通生效需角色已包含绑定菜单权限）
insert ignore into sys_role_menu values ('2', '5');
insert ignore into sys_role_menu values ('2', '2010');
insert ignore into sys_role_menu values ('2', '2012');
insert ignore into sys_role_menu values ('2', '2013');
insert ignore into sys_role_menu values ('2', '2014');
insert ignore into sys_role_menu values ('2', '2022');

-- 7、并发定时任务（调度引擎承载，替代原 @Scheduled 硬编码触发；Quartz 不加回）
create table if not exists sys_scheduled_task (
  task_id       bigint(20)      not null auto_increment    comment '任务ID',
  task_key      varchar(64)     not null                   comment '任务键（唯一，字母开头仅含字母数字下划线）',
  task_name     varchar(50)     not null                   comment '任务名称',
  handler_bean  varchar(64)     not null                   comment '执行器Bean名（ScheduledTaskHandler实现的Spring Bean）',
  trigger_type  varchar(16)     not null default 'CRON'    comment '触发类型（CRON/FIXED_RATE/FIXED_DELAY）',
  cron_expr     varchar(64)     default null               comment 'Cron表达式（6位：秒 分 时 日 月 周）',
  fixed_seconds bigint(20)      default null               comment '固定周期秒数（FIXED_RATE/FIXED_DELAY 类型必填）',
  concurrency   varchar(16)     not null default 'SERIAL'  comment '并发策略（SERIAL上次未结束则跳过/PARALLEL允许并行）',
  scope         varchar(16)     not null default 'CLUSTER' comment '执行域（CLUSTER集群单实例/INSTANCE每节点都执行）',
  timeout_ms    bigint(20)      not null default 0         comment '超时毫秒数（0=不限；仅观察标记不中断线程）',
  enabled       char(1)         not null default '0'       comment '状态（0启用 1停用）',
  run_count     bigint(20)      default 0                  comment '累计执行次数（含跳过）',
  last_run_time datetime        default null               comment '最近一次执行时间',
  last_result   varchar(16)     default ''                 comment '最近一次执行结果（SUCCESS/FAILED/TIMEOUT/SKIPPED）',
  create_by     varchar(64)     default ''                 comment '创建者',
  create_time   datetime                                   comment '创建时间',
  update_by     varchar(64)     default ''                 comment '更新者',
  update_time   datetime                                   comment '更新时间',
  remark        varchar(500)    default null               comment '备注',
  primary key (task_id),
  unique key uk_scheduled_task_key (task_key)
) engine=innodb auto_increment=100 comment = '定时任务表';

create table if not exists sys_scheduled_task_log (
  log_id         bigint(20)      not null auto_increment   comment '日志ID',
  task_id        bigint(20)      default null              comment '任务ID（任务删除后为空，task_key 快照仍可读）',
  task_key       varchar(64)     not null default ''       comment '任务键（快照）',
  task_name      varchar(50)     default ''                comment '任务名称（快照）',
  node_id        varchar(100)    default ''                comment '执行节点标识（主机-pid-启动戳）',
  run_id         varchar(32)     default ''                comment '本次执行ID（一次触发一个）',
  trigger_source varchar(16)     default 'SCHEDULE'        comment '触发来源（SCHEDULE定时/MANUAL手动/STARTUP启动）',
  fire_time      datetime        default null              comment '触发时刻',
  end_time       datetime        default null              comment '结束时刻',
  duration_ms    bigint(20)      default 0                 comment '耗时毫秒',
  outcome        varchar(16)     default ''                comment '执行结果（SUCCESS/FAILED/TIMEOUT/SKIPPED）',
  skip_code      varchar(16)     default ''                comment '跳过原因（RUNNING/CLUSTER_BUSY/LOCK_FAIL/DISABLED/NO_HANDLER）',
  msg            varchar(500)    default ''                comment '执行信息（异常摘要 / 跳过说明）',
  log_time       datetime                                   comment '记录时间',
  primary key (log_id),
  key idx_scheduled_task_log_key (task_key),
  key idx_scheduled_task_log_lt (log_time)
) engine=innodb auto_increment=100 comment = '定时任务执行日志表';

-- 数据清理任务种子（幂等：固定 task_key；保留天数在【系统监控-数据清理】配置，口径与原 @Scheduled 一致）
insert ignore into sys_scheduled_task (task_id, task_key, task_name, handler_bean, trigger_type, cron_expr, fixed_seconds, concurrency, scope, timeout_ms, enabled, run_count, last_result, create_by, create_time, remark)
values (1, 'dataCleanup', '数据清理', 'dataCleanupJobHandler', 'CRON', '0 0 4 * * ?', null, 'SERIAL', 'CLUSTER', 0, '0', 0, '', 'admin', sysdate(), '每日 04:00 对保留天数>0 的清理目标按时间截点清理；集群单实例，多节点部署也只由一个节点执行');

-- 定时任务管理菜单（幂等：固定 menu_id；仅管理员角色授权）
insert ignore into sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
values
(2040, '定时任务', 2, '4', 'job', 'monitor/job/index', '', '', 1, 0, 'C', '0', '0', 'monitor:job:list', 'clock', 'admin', sysdate(), '', null, '并发定时任务管理（CRON/固定周期触发、SERIAL/PARALLEL 并发、CLUSTER/INSTANCE 执行域、手动执行、执行日志）'),
(2041, '任务查询', 2040, '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:query', '#', 'admin', sysdate(), '', null, ''),
(2042, '任务新增', 2040, '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:add', '#', 'admin', sysdate(), '', null, ''),
(2043, '任务修改', 2040, '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:edit', '#', 'admin', sysdate(), '', null, ''),
(2044, '任务删除', 2040, '4', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:remove', '#', 'admin', sysdate(), '', null, ''),
(2045, '任务执行', 2040, '5', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:run', '#', 'admin', sysdate(), '', null, '手动执行一次（与定时触发同一套并发/集群准入控制）'),
(2046, '任务启停', 2040, '6', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:changeStatus', '#', 'admin', sysdate(), '', null, ''),
(2047, '日志查询', 2040, '7', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:queryLog', '#', 'admin', sysdate(), '', null, ''),
(2048, '日志清空', 2040, '8', '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:job:removeLog', '#', 'admin', sysdate(), '', null, '');
insert ignore into sys_role_menu values ('1', '2040');
insert ignore into sys_role_menu values ('1', '2041');
insert ignore into sys_role_menu values ('1', '2042');
insert ignore into sys_role_menu values ('1', '2043');
insert ignore into sys_role_menu values ('1', '2044');
insert ignore into sys_role_menu values ('1', '2045');
insert ignore into sys_role_menu values ('1', '2046');
insert ignore into sys_role_menu values ('1', '2047');
insert ignore into sys_role_menu values ('1', '2048');

-- ----------------------------
-- 8、多租户组织域（sys_tenant/sys_dept/sys_post/sys_user_post 四新表 + sys_user/sys_notice 加列回填 + 组织域种子）
-- 幂等：create table if not exists / insert ignore 固定ID / T-ADD-COL 条件加列（information_schema+PREPARE）/ 回填仅命中 NULL，可重复执行
-- 注意：隔离表 sys_user/sys_dept/sys_post/sys_notice 须在租户拦截器隔离表白名单注册；共享表 ignore-tables 清单
-- 须包含全部既有表，sys_notice_read（按 user_id/notice_id 关联的共享表）亦须登记，漏登记会被误隔离
-- ----------------------------
-- 8.1 租户信息表（与主建表段 sys_tenant 建表语句一致，IF NOT EXISTS 幂等）
create table if not exists sys_tenant (
  tenant_id         bigint(20)      not null auto_increment    comment '租户ID',
  tenant_code       varchar(64)     not null                   comment '租户编码（字母开头仅含字母数字下划线，活记录范围唯一，应用层校验）',
  tenant_name       varchar(50)     not null                   comment '租户名称',
  contact_user_name varchar(50)     default ''                 comment '联系人',
  contact_phone     varchar(11)     default ''                 comment '联系电话',
  status            char(1)         default '0'                comment '租户状态（0正常 1停用）',
  del_flag          char(1)         default '0'                comment '删除标志（0代表存在 2代表删除）',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default null               comment '备注',
  primary key (tenant_id),
  key idx_tenant_code (tenant_code)
) engine=innodb auto_increment=100 comment = '租户表';

-- 8.2 部门信息表（与主建表段 sys_dept 建表语句一致，IF NOT EXISTS 幂等）
create table if not exists sys_dept (
  dept_id           bigint(20)      not null auto_increment    comment '部门ID',
  tenant_id         bigint(20)      default null               comment '所属租户ID',
  parent_id         bigint(20)      default 0                  comment '父部门ID（0=一级部门）',
  ancestors         varchar(500)    default ''                 comment '祖级列表（如 0,1,5；组树与防环用）',
  dept_name         varchar(50)     not null                   comment '部门名称（同租户内唯一，应用层校验）',
  leader_user_id    bigint(20)      default null               comment '负责人用户ID',
  phone             varchar(11)     default ''                 comment '联系电话',
  order_num         int(4)          default 0                  comment '显示顺序',
  status            char(1)         default '0'                comment '部门状态（0正常 1停用）',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default null               comment '备注',
  primary key (dept_id),
  key idx_dept_tenant (tenant_id, parent_id)
) engine=innodb auto_increment=100 comment = '部门信息表';

-- 8.3 岗位信息表（与主建表段 sys_post 建表语句一致，IF NOT EXISTS 幂等）
create table if not exists sys_post (
  post_id           bigint(20)      not null auto_increment    comment '岗位ID',
  tenant_id         bigint(20)      default null               comment '所属租户ID',
  post_code         varchar(64)     not null                   comment '岗位编码（同租户内唯一，应用层校验）',
  post_name         varchar(50)     not null                   comment '岗位名称（同租户内唯一，应用层校验）',
  order_num         int(4)          default 0                  comment '显示顺序',
  status            char(1)         default '0'                comment '岗位状态（0正常 1停用）',
  create_by         varchar(64)     default ''                 comment '创建者',
  create_time       datetime                                   comment '创建时间',
  update_by         varchar(64)     default ''                 comment '更新者',
  update_time       datetime                                   comment '更新时间',
  remark            varchar(500)    default null               comment '备注',
  primary key (post_id),
  key idx_post_tenant (tenant_id, status)
) engine=innodb auto_increment=100 comment = '岗位信息表';

-- 8.4 用户和岗位关联表（与主建表段 sys_user_post 建表语句一致，IF NOT EXISTS 幂等）
create table if not exists sys_user_post (
  user_id   bigint(20) not null comment '用户ID',
  post_id   bigint(20) not null comment '岗位ID',
  primary key(user_id, post_id),
  key idx_user_post_post (post_id)
) engine=innodb comment = '用户和岗位关联表';

-- 8.5 默认租户种子（幂等：固定 tenant_id=1）
insert ignore into sys_tenant values(1, 'default', '平台默认租户', 'admin', '15888888888', '0', '0', 'admin', sysdate(), '', null, '默认租户（admin 归属，禁停用）');

-- 8.6 sys_user 加列（T-ADD-COL：MySQL 5.7/8.0 幂等，无 ADD COLUMN IF NOT EXISTS）
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'tenant_id');
SET @ddl := IF(@has_col = 0,
  'ALTER TABLE sys_user ADD COLUMN tenant_id bigint(20) default null comment ''所属租户ID'' AFTER dept_id, ADD INDEX idx_user_tenant (tenant_id, status)',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
-- 回填（幂等：admin 及存量用户归属默认租户；回填后不再命中）
update sys_user set tenant_id = 1 where tenant_id is null;

-- 8.7 sys_notice 加列（同款 T-ADD-COL）
SET @has_col := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_notice' AND COLUMN_NAME = 'tenant_id');
SET @ddl := IF(@has_col = 0,
  'ALTER TABLE sys_notice ADD COLUMN tenant_id bigint(20) not null default 1 comment ''所属租户ID''',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
-- 回填说明：not null default 1 列在 ALTER 时 MySQL 自动以默认值 1 填充全部存量行，无需回填 UPDATE；
-- 下方语句为幂等兜底形式（not null 列恒不命中，重复执行零行变更、无副作用）
update sys_notice set tenant_id = 1 where tenant_id is null;

-- 8.8 公司管理员角色种子（幂等：固定 role_id=3）
insert ignore into sys_role values ('3', '公司管理员', 'company_admin', 3, 1, '0', '0', 'admin', sysdate(), '', null, '公司管理员（租户级管理）');

-- 8.9 组织域菜单种子（幂等：固定 menu_id 2050-2075，避开现有 1-2048）
insert ignore into sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
values
(2050, '租户管理', 1, '12', 'tenant', 'system/tenant/index', '', '', 1, 0, 'C', '0', '0', 'system:tenant:list', 'company', 'admin', sysdate(), '', null, '租户管理（公司组织）菜单（超管专用）'),
(2051, '租户查询', 2050, '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:tenant:query', '#', 'admin', sysdate(), '', null, ''),
(2052, '租户新增', 2050, '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:tenant:add', '#', 'admin', sysdate(), '', null, ''),
(2053, '租户修改', 2050, '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:tenant:edit', '#', 'admin', sysdate(), '', null, ''),
(2054, '租户删除', 2050, '4', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:tenant:remove', '#', 'admin', sysdate(), '', null, ''),
(2055, '租户启停', 2050, '5', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:tenant:changeStatus', '#', 'admin', sysdate(), '', null, ''),
(2056, '分配管理员', 2050, '6', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:tenant:assignAdmin', '#', 'admin', sysdate(), '', null, ''),
(2057, '切换视角', 2050, '7', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:tenant:switch', '#', 'admin', sysdate(), '', null, ''),
(2060, '部门管理', 1, '13', 'dept', 'system/dept/index', '', '', 1, 0, 'C', '0', '0', 'system:dept:list', 'tree', 'admin', sysdate(), '', null, '部门管理菜单（租户内部门树）'),
(2061, '部门查询', 2060, '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dept:query', '#', 'admin', sysdate(), '', null, ''),
(2062, '部门新增', 2060, '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dept:add', '#', 'admin', sysdate(), '', null, ''),
(2063, '部门修改', 2060, '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dept:edit', '#', 'admin', sysdate(), '', null, ''),
(2064, '部门删除', 2060, '4', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dept:remove', '#', 'admin', sysdate(), '', null, ''),
(2065, '部门启停', 2060, '5', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:dept:changeStatus', '#', 'admin', sysdate(), '', null, ''),
(2070, '岗位管理', 1, '14', 'post', 'system/post/index', '', '', 1, 0, 'C', '0', '0', 'system:post:list', 'post', 'admin', sysdate(), '', null, '岗位管理菜单（租户内岗位平铺）'),
(2071, '岗位查询', 2070, '1', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:post:query', '#', 'admin', sysdate(), '', null, ''),
(2072, '岗位新增', 2070, '2', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:post:add', '#', 'admin', sysdate(), '', null, ''),
(2073, '岗位修改', 2070, '3', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:post:edit', '#', 'admin', sysdate(), '', null, ''),
(2074, '岗位删除', 2070, '4', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:post:remove', '#', 'admin', sysdate(), '', null, ''),
(2075, '岗位启停', 2070, '5', '#', '', '', '', 1, 0, 'F', '0', '0', 'system:post:changeStatus', '#', 'admin', sysdate(), '', null, '');

-- 8.10 角色-菜单授权（幂等：固定 role_id+menu_id 联合主键去重）
-- role 1（超管）全量；role 3（公司管理员）仅授系统管理目录+用户管理+部门/岗位（租户管理不授，防提权）；role 2（普通角色）不授（V1 收紧，发布说明标注）
insert ignore into sys_role_menu values ('1', '2050');
insert ignore into sys_role_menu values ('1', '2051');
insert ignore into sys_role_menu values ('1', '2052');
insert ignore into sys_role_menu values ('1', '2053');
insert ignore into sys_role_menu values ('1', '2054');
insert ignore into sys_role_menu values ('1', '2055');
insert ignore into sys_role_menu values ('1', '2056');
insert ignore into sys_role_menu values ('1', '2057');
insert ignore into sys_role_menu values ('1', '2060');
insert ignore into sys_role_menu values ('1', '2061');
insert ignore into sys_role_menu values ('1', '2062');
insert ignore into sys_role_menu values ('1', '2063');
insert ignore into sys_role_menu values ('1', '2064');
insert ignore into sys_role_menu values ('1', '2065');
insert ignore into sys_role_menu values ('1', '2070');
insert ignore into sys_role_menu values ('1', '2071');
insert ignore into sys_role_menu values ('1', '2072');
insert ignore into sys_role_menu values ('1', '2073');
insert ignore into sys_role_menu values ('1', '2074');
insert ignore into sys_role_menu values ('1', '2075');
-- 公司管理员：系统管理目录 + 用户管理（查询/新增/修改/删除/重置密码）+ 部门/岗位全按钮；租户管理不授
insert ignore into sys_role_menu values ('3', '1');
insert ignore into sys_role_menu values ('3', '100');
insert ignore into sys_role_menu values ('3', '1000');
insert ignore into sys_role_menu values ('3', '1001');
insert ignore into sys_role_menu values ('3', '1002');
insert ignore into sys_role_menu values ('3', '1003');
insert ignore into sys_role_menu values ('3', '1006');
insert ignore into sys_role_menu values ('3', '1007'); -- 角色查询：用户表单角色下拉数据源 /system/role/optionselect 所需（G7）
insert ignore into sys_role_menu values ('3', '2060');
insert ignore into sys_role_menu values ('3', '2061');
insert ignore into sys_role_menu values ('3', '2062');
insert ignore into sys_role_menu values ('3', '2063');
insert ignore into sys_role_menu values ('3', '2064');
insert ignore into sys_role_menu values ('3', '2065');
insert ignore into sys_role_menu values ('3', '2070');
insert ignore into sys_role_menu values ('3', '2071');
insert ignore into sys_role_menu values ('3', '2072');
insert ignore into sys_role_menu values ('3', '2073');
insert ignore into sys_role_menu values ('3', '2074');
insert ignore into sys_role_menu values ('3', '2075');
