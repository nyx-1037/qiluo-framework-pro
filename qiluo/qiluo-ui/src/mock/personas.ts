// 三 persona 会话（US-29 AC2）：超管 / 公司管理员 / 普通用户，驱动 getInfo/getRouters 差异
// 菜单树为 RouterVo 形态（对齐 stores/permission.ts filterAsyncRouter 期望字段）
import type { MenuItem, ServiceModule } from '@/types/api'
import type { MockUser } from './data/user'

/** 三 persona 登录账号（密码统一 admin123；公司管理员可被「分配管理员」流替换） */
export const PERSONAS = [
  { username: 'admin', password: 'admin123', label: '超级管理员：平台全量视角，含租户/部门/岗位管理' },
  { username: 'huayuadmin', password: 'admin123', label: '公司管理员：华宇科技，仅用户/部门/岗位' },
  { username: 'zhangsan', password: 'admin123', label: '普通用户：华宇科技，不含组织管理' },
]

// 角色池（role_id 对齐 02 §5.6 种子：1 超管 / 2 普通角色 / 3 公司管理员）
export const ROLE_POOL = [
  { roleId: 1, roleName: '超级管理员', roleKey: 'superadmin', status: '0', remark: 'userId==1 硬编码特判' },
  { roleId: 2, roleName: '普通角色', roleKey: 'common', status: '0', remark: 'V1 未授组织域菜单' },
  { roleId: 3, roleName: '公司管理员', roleKey: 'company_admin', status: '0', remark: '租户级管理（§5.6 矩阵）' },
]

export const ROLE_KEY_BY_ID: Record<number, string> = { 1: 'superadmin', 2: 'common', 3: 'company_admin' }
export const ROLE_ID_BY_KEY: Record<string, number> = { superadmin: 1, common: 2, company_admin: 3 }

// §5.6 授权矩阵：company_admin 仅组织域（租户管理明确不授，防提权 US-19 AC1）
export const COMPANY_ADMIN_PERMS = [
  'system:user:list',
  'system:user:query',
  'system:user:add',
  'system:user:edit',
  'system:user:remove',
  'system:user:resetPwd',
  'system:dept:list',
  'system:dept:query',
  'system:dept:add',
  'system:dept:edit',
  'system:dept:remove',
  'system:dept:changeStatus',
  'system:post:list',
  'system:post:query',
  'system:post:add',
  'system:post:edit',
  'system:post:remove',
  'system:post:changeStatus',
]

// 普通角色 V1 不授部门/岗位/租户菜单（§6 种子清单）
export const COMMON_PERMS: string[] = []

export function buildPermissions(user: MockUser): string[] {
  if (user.userId === 1) return ['*:*:*']
  if (user.roleKeys.includes('company_admin')) return [...COMPANY_ADMIN_PERMS]
  return [...COMMON_PERMS]
}

// 服务模块开通（mock：base 全账号默认开通；ai/file/screen 仅超管，演示模块闸锁标）
export function buildModules(isSuperAdmin: boolean): ServiceModule[] {
  const base: ServiceModule = {
    moduleId: 1,
    moduleKey: 'base',
    moduleName: '基础服务',
    description: '系统基础能力（全账号默认开通，不可取消）',
    isBase: '1',
    selfOpen: '0',
    status: '0',
    opened: true,
  }
  if (!isSuperAdmin) return [base]
  return [
    base,
    { moduleId: 2, moduleKey: 'ai_chat', moduleName: 'AI 对话', isBase: '0', selfOpen: '1', status: '0', opened: false, apiPrefix: '/ai' },
    { moduleId: 3, moduleKey: 'file_service', moduleName: '文件服务', isBase: '0', selfOpen: '1', status: '0', opened: false },
    { moduleId: 4, moduleKey: 'screen', moduleName: '数据大屏', isBase: '0', selfOpen: '1', status: '0', opened: false },
  ]
}

function leaf(path: string, name: string, component: string, title: string, icon: string): MenuItem {
  return { path, name, component, meta: { title, icon } }
}

// 超管菜单：系统管理（含租户/部门/岗位）+ 系统监控
const SUPER_MENUS: MenuItem[] = [
  {
    path: '/system',
    name: 'System',
    component: 'Layout',
    redirect: '/system/user',
    meta: { title: '系统管理', icon: 'system' },
    children: [
      leaf('user', 'User', 'system/user/index', '用户管理', 'user'),
      leaf('role', 'Role', 'system/role/index', '角色管理', 'peoples'),
      leaf('menu', 'Menu', 'system/menu/index', '菜单管理', 'edit'),
      leaf('tenant', 'Tenant', 'system/tenant/index', '租户管理', 'apps'),
      leaf('dept', 'Dept', 'system/dept/index', '部门管理', 'configcenter'),
      leaf('post', 'Post', 'system/post/index', '岗位管理', 'form'),
      leaf('module', 'Module', 'system/module/index', '服务模块', 'sparkles'),
      leaf('notice', 'Notice', 'system/notice/index', '通知公告', 'message'),
    ],
  },
  {
    path: '/monitor',
    name: 'Monitor',
    component: 'Layout',
    redirect: '/monitor/online',
    meta: { title: '系统监控', icon: 'monitor' },
    children: [
      leaf('online', 'Online', 'monitor/online/index', '在线用户', 'online'),
      leaf('job', 'Job', 'monitor/job/index', '定时任务', 'server'),
      leaf('operlog', 'OperLog', 'monitor/operlog/index', '操作日志', 'log'),
      leaf('logininfor', 'Logininfor', 'monitor/logininfor/index', '登录日志', 'logininfor'),
    ],
  },
]

// 公司管理员菜单：仅用户/部门/岗位（§5.6 矩阵；租户管理不下发，直连 403 由服务端拦截器兜底）
const COMPANY_ADMIN_MENUS: MenuItem[] = [
  {
    path: '/system',
    name: 'System',
    component: 'Layout',
    redirect: '/system/user',
    meta: { title: '系统管理', icon: 'system' },
    children: [
      leaf('user', 'User', 'system/user/index', '用户管理', 'user'),
      leaf('dept', 'Dept', 'system/dept/index', '部门管理', 'configcenter'),
      leaf('post', 'Post', 'system/post/index', '岗位管理', 'form'),
    ],
  },
]

export function buildMenus(user: MockUser): MenuItem[] {
  if (user.userId === 1) return SUPER_MENUS.map((m) => ({ ...m }))
  if (user.roleKeys.includes('company_admin')) return COMPANY_ADMIN_MENUS.map((m) => ({ ...m }))
  return []
}
