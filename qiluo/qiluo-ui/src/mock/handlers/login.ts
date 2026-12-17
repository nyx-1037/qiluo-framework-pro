// 登录/会话链 handler（02 §5.5）：site/config、captcha 桩、login、logout、getInfo、getRouters
// 附 dashboard/profile 等首页链路桩，保证 mock 场景零后端全流程可测（US-29 AC1）
import {
  err,
  getIdentity,
  loadDb,
  mockRule,
  ok,
  type MockContext,
  type MockIdentity,
} from '../engine'
import { buildMenus, buildModules, buildPermissions, ROLE_POOL } from '../personas'
import type { InfoResult, MenuItem } from '@/types/api'
import type { MockUser } from '../data/user'

function stripPassword(user: MockUser): Record<string, unknown> {
  const { password: _pwd, ...rest } = user
  return rest as Record<string, unknown>
}

// 会话上下文（无会话 → 401，与 request.ts 拦截器语义一致）
function requireAuth(ctx: MockContext): MockIdentity | { code: number; msg: string } {
  const ident = getIdentity(ctx)
  if (!ident) return err('认证失败，无法获取用户信息', 401)
  return ident
}

export const loginRules = [
  // 站点公开配置（登录页读取；mock 关闭验证码与注册，简化登录链）
  mockRule('get', /^\/site\/config$/, () => ({
    code: 200,
    msg: '操作成功',
    siteName: '七洛框架 Pro（Mock）',
    siteTitle: 'QILUO MOCK',
    registerEnabled: false,
    captchaEnabled: false,
  })),

  // 滑块验证码桩（captchaEnabled=false 时不被调用；保留契约形态）
  mockRule('get', /^\/captcha\/generate$/, () => ok(null)),
  mockRule('post', /^\/captcha\/check$/, () => ({ code: 200, msg: '操作成功', ticket: 'mock-ticket', uuid: 'mock-uuid' })),
  mockRule('post', /^\/captcha\/verify$/, () => ok(null)),

  // POST /login：校验用户与租户状态（ADR-10：停用租户登录拒绝）
  mockRule('post', /^\/login$/, (ctx) => {
    const body = (ctx.body ?? {}) as { username?: string; password?: string }
    const db = loadDb()
    const user = db.users.find((u) => u.userName === body.username)
    if (!user || user.delFlag === '2') return err('用户不存在/密码错误')
    if (user.password !== body.password) return err('用户不存在/密码错误')
    if (user.status !== '0') return err('用户已停用，请联系管理员')
    const tenant = db.tenants.find((t) => t.tenantId === user.tenantId)
    if (!tenant || tenant.status !== '0') return err('所属公司已停用，请联系平台管理员')
    const token = `mock-token-${user.userName}-${Date.now()}`
    db.sessions[token] = { userName: user.userName, viewTenantId: null }
    // 旧 token 清理（防 localStorage 膨胀：仅保留最近 20 个会话）
    const tokens = Object.keys(db.sessions)
    if (tokens.length > 20) for (const t of tokens.slice(0, tokens.length - 20)) delete db.sessions[t]
    return { code: 200, msg: '登录成功', token }
  }),

  // POST /logout
  mockRule('post', /^\/logout$/, (ctx) => {
    const auth = String(ctx.headers.Authorization ?? ctx.headers.authorization ?? '')
    const token = auth.replace(/^Bearer\s+/i, '').trim()
    const db = loadDb()
    if (token) delete db.sessions[token]
    return ok(null)
  }),

  // GET /getInfo：user/roles/permissions/modules + 多租户四字段（§3.5）
  mockRule('get', /^\/getInfo$/, (ctx) => {
    const auth = requireAuth(ctx)
    if ('code' in auth) return auth
    const roles = auth.isSuperAdmin ? ['superadmin'] : [...auth.user.roleKeys]
    const res: InfoResult & Record<string, unknown> = {
      code: 200,
      msg: '操作成功',
      user: stripPassword(auth.user) as InfoResult['user'],
      roles,
      permissions: buildPermissions(auth.user),
      modules: buildModules(auth.isSuperAdmin),
      isSuperAdmin: auth.isSuperAdmin,
      isCompanyAdmin: auth.isCompanyAdmin,
      viewTenantId: auth.viewTenantId,
      tenant: auth.tenant,
    }
    return res
  }),

  // GET /getRouters：菜单按 persona 出（US-29 AC2）
  mockRule('get', /^\/getRouters$/, (ctx) => {
    const auth = requireAuth(ctx)
    if ('code' in auth) return auth
    const menus: MenuItem[] = buildMenus(auth.user)
    return ok(menus)
  }),

  // 首页链路桩（dashboard/home 登录即可见、notices 为空列表）
  mockRule('get', /^\/dashboard\/home$/, () => ok({ fileStats: [], unreadNoticeCount: 0 })),
  mockRule('get', /^\/dashboard\/notices$/, (ctx) => {
    const auth = requireAuth(ctx)
    if ('code' in auth) return auth
    return ok({ list: [], unread: 0 })
  }),

  // 个人中心桩（下拉入口可达，避免 mock 场景报错）
  mockRule('get', /^\/system\/user\/profile$/, (ctx) => {
    const auth = requireAuth(ctx)
    if ('code' in auth) return auth
    return { code: 200, msg: '操作成功', data: stripPassword(auth.user), roleGroup: auth.isSuperAdmin ? '超级管理员' : auth.isCompanyAdmin ? '公司管理员' : '普通用户' }
  }),
  mockRule('get', /^\/system\/user\/profile\/modules$/, (ctx) => {
    const auth = requireAuth(ctx)
    if ('code' in auth) return auth
    return ok(buildModules(auth.isSuperAdmin))
  }),
  mockRule('put', /^\/system\/user\/profile\/updatePwd$/, (ctx) => {
    const auth = requireAuth(ctx)
    if ('code' in auth) return auth
    const body = (ctx.body ?? {}) as { oldPassword?: string; newPassword?: string }
    if (auth.user.password !== body.oldPassword) return err('旧密码错误')
    auth.user.password = body.newPassword ?? auth.user.password
    return ok(null)
  }),
  mockRule('post', /^\/system\/user\/profile\/avatar$/, () => ok(null)),
  // mock 环境未开放注册
  mockRule('post', /^\/register$/, () => err('Mock 环境未开放注册')),
  // 角色池（用户表单角色下拉 roleOptionselect）：非超管过滤超管角色 roleId=1（US-19 AC1 防提权，P14 修正）
  mockRule('get', /^\/system\/role\/optionselect$/, (ctx) => {
    const ident = getIdentity(ctx)
    if (!ident) return err('认证失败，无法获取用户信息', 401)
    return ok(ident.isSuperAdmin ? ROLE_POOL : ROLE_POOL.filter((r) => r.roleId !== 1))
  }),
]
