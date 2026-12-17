// 租户管理 handler（02 §5.1 T1-T11，超管专用：非超管一律 403，US-16 AC2）
import {
  err,
  getIdentity,
  loadDb,
  mockRule,
  ok,
  page,
  paginate,
  qnum,
  qpage,
  qstr,
  saveDb,
  type MockContext,
  type MockIdentity,
} from '../engine'
import type { TenantInfo, UserOption } from '@/types/api'
import type { MockTenant } from '../data/tenant'

// 超管守卫：租户管理菜单不授 company_admin，直连接口 403（防提权 US-19 AC1）
type Guarded = { denied: true; res: { code: number; msg: string } } | { denied: false; ident: MockIdentity }

function requireSuperAdmin(ctx: MockContext): Guarded {
  const ident = getIdentity(ctx)
  if (!ident) return { denied: true, res: err('认证失败，无法获取用户信息', 401) }
  if (!ident.isSuperAdmin) return { denied: true, res: err('无操作权限', 403) }
  return { denied: false, ident }
}

function activeUserCount(tenantId: number): number {
  return loadDb().users.filter((u) => u.tenantId === tenantId && u.delFlag !== '2').length
}

function withUserCount(t: TenantInfo): TenantInfo {
  return { ...t, userCount: activeUserCount(t.tenantId) }
}

function adminOf(t: TenantInfo): UserOption | null {
  const db = loadDb()
  const adminId = (t as MockTenant).adminUserId
  // 种子 adminUserId 缺失时按 roleKeys 兜底（兼容修复前遗留的持久化数据），缺陷 D1（P10）回显修复
  const u = adminId
    ? db.users.find((x) => x.userId === adminId)
    : db.users.find((x) => x.tenantId === t.tenantId && x.delFlag !== '2' && x.roleKeys.includes('company_admin'))
  return u ? { userId: u.userId, userName: u.userName, nickName: u.nickName ?? '', status: u.status ?? '0' } : null
}

// 停用租户：清该租户全部在线会话（ADR-10 evictTenantSessions 等效行为）
function evictTenantSessions(tenantId: number) {
  const db = loadDb()
  for (const [token, session] of Object.entries(db.sessions)) {
    const user = db.users.find((u) => u.userName === session.userName)
    if (user?.tenantId === tenantId) {
      delete db.sessions[token]
    } else if (session.viewTenantId === tenantId) {
      // 正在视角中的超管会话退出视角
      session.viewTenantId = null
    }
  }
  saveDb()
}

export const tenantRules = [
  // T1 分页列表
  mockRule('get', /^\/system\/tenant\/list$/, (ctx) => {
    const guard = requireSuperAdmin(ctx)
    if (guard.denied) return guard.res
    const tenantName = qstr(ctx, 'tenantName')
    const tenantCode = qstr(ctx, 'tenantCode')
    const status = qstr(ctx, 'status')
    const filtered = loadDb()
      .tenants.filter((t) => t.delFlag !== '2')
      .filter((t) => (tenantName ? t.tenantName.includes(tenantName) : true))
      .filter((t) => (tenantCode ? t.tenantCode.includes(tenantCode) : true))
      .filter((t) => (status ? t.status === status : true))
      .map(withUserCount)
    const { pageNum, pageSize } = qpage(ctx)
    const paged = paginate(filtered, pageNum, pageSize)
    return page(paged.total, paged.rows)
  }),

  // T7 下拉数据源（先于 T2 注册，避免 optionselect 被路径参数规则吞掉）
  mockRule('get', /^\/system\/tenant\/optionselect$/, (ctx) => {
    const guard = requireSuperAdmin(ctx)
    if (guard.denied) return guard.res
    const keyword = qstr(ctx, 'keyword')
    const list = loadDb()
      .tenants.filter((t) => t.delFlag !== '2')
      .filter((t) => (keyword ? t.tenantName.includes(keyword) || t.tenantCode.includes(keyword) : true))
      .slice(0, 100)
      .map((t) => ({ value: t.tenantId, label: t.tenantName, extra: t.tenantCode }))
    return ok(list)
  }),

  // T9 分配管理员（全量替换语义；双方权限即时生效 US-04 AC2/AC3）
  mockRule('put', /^\/system\/tenant\/assignAdmin$/, (ctx) => {
    const guard = requireSuperAdmin(ctx)
    if (guard.denied) return guard.res
    const body = (ctx.body ?? {}) as { tenantId?: number; userId?: number }
    const db = loadDb()
    const tenant = db.tenants.find((t) => t.tenantId === Number(body.tenantId))
    if (!tenant || tenant.delFlag === '2') return err('资源不存在', 404)
    const user = db.users.find((u) => u.userId === Number(body.userId))
    if (!user || user.delFlag === '2' || user.status !== '0' || user.tenantId !== tenant.tenantId) {
      return err('用户状态已变更')
    }
    // 全量替换语义（T9/US-04 AC3，缺陷 D1/P10 修复）：先摘除该租户现有管理员的 company_admin
    // （种子 adminUserId 与 roleKeys 双口径，兼容修复前无 adminUserId 的持久化数据），再绑定并授予新管理员
    const tenantRow = tenant as MockTenant
    const prevIds = new Set<number>()
    if (tenantRow.adminUserId) prevIds.add(tenantRow.adminUserId)
    for (const u of db.users) {
      if (u.tenantId === tenant.tenantId && u.delFlag !== '2' && u.roleKeys.includes('company_admin')) {
        prevIds.add(u.userId)
      }
    }
    for (const id of prevIds) {
      if (id === user.userId) continue
      const prev = db.users.find((u) => u.userId === id)
      if (prev) prev.roleKeys = prev.roleKeys.filter((k) => k !== 'company_admin')
    }
    tenantRow.adminUserId = user.userId
    if (!user.roleKeys.includes('company_admin')) user.roleKeys.push('company_admin')
    saveDb()
    return ok(null)
  }),

  // T8 管理员候选（远程搜索，仅该租户启用用户）
  mockRule('get', /^\/system\/tenant\/adminCandidates\/(\d+)$/, (ctx) => {
    const guard = requireSuperAdmin(ctx)
    if (guard.denied) return guard.res
    const tenantId = Number(ctx.params[0])
    const db = loadDb()
    const tenant = db.tenants.find((t) => t.tenantId === tenantId)
    if (!tenant || tenant.delFlag === '2') return err('资源不存在', 404)
    const userName = qstr(ctx, 'userName')
    const list = db.users
      .filter((u) => u.tenantId === tenantId && u.delFlag !== '2' && u.status === '0')
      .filter((u) =>
        userName ? u.userName.includes(userName) || (u.nickName ?? '').includes(userName) : true,
      )
      .map((u) => ({ userId: u.userId, userName: u.userName, nickName: u.nickName ?? '', status: u.status ?? '0' }))
    const { pageNum, pageSize } = qpage(ctx)
    const paged = paginate(list, pageNum, pageSize)
    return page(paged.total, paged.rows)
  }),

  // T10 进入租户视角（停用/不存在 → 404，US-26/ADR-06）
  mockRule('post', /^\/system\/tenant\/switch\/(\d+)$/, (ctx) => {
    const guard = requireSuperAdmin(ctx)
    if (guard.denied) return guard.res
    const tenantId = Number(ctx.params[0])
    const db = loadDb()
    const tenant = db.tenants.find((t) => t.tenantId === tenantId)
    if (!tenant || tenant.delFlag === '2' || tenant.status !== '0') return err('资源不存在或已停用', 404)
    const session = db.sessions[guard.ident!.token]
    if (session) session.viewTenantId = tenantId
    saveDb()
    return ok(null)
  }),

  // T11 退出视角
  mockRule('delete', /^\/system\/tenant\/switch$/, (ctx) => {
    const guard = requireSuperAdmin(ctx)
    if (guard.denied) return guard.res
    const session = loadDb().sessions[guard.ident!.token]
    if (session) session.viewTenantId = null
    saveDb()
    return ok(null)
  }),

  // T5 启停（默认租户禁停用 US-03；停用触发清会话 ADR-10）
  mockRule('put', /^\/system\/tenant\/changeStatus$/, (ctx) => {
    const guard = requireSuperAdmin(ctx)
    if (guard.denied) return guard.res
    const body = (ctx.body ?? {}) as { tenantId?: number; status?: string }
    const tenant = loadDb().tenants.find((t) => t.tenantId === Number(body.tenantId))
    if (!tenant || tenant.delFlag === '2') return err('资源不存在', 404)
    const status = body.status ?? '0'
    if (tenant.tenantId === 1 && status === '1') return err('平台默认租户不允许停用')
    if (tenant.status !== status) {
      tenant.status = status
      saveDb()
      if (status === '1') evictTenantSessions(tenant.tenantId)
    }
    return ok(null)
  }),

  // T6 批量软删（有用户拒绝，US-05 AC1）
  mockRule('delete', /^\/system\/tenant\/(\d+(?:,\d+)*)$/, (ctx) => {
    const guard = requireSuperAdmin(ctx)
    if (guard.denied) return guard.res
    const ids = (ctx.params[0] ?? '').split(',').map(Number)
    const db = loadDb()
    for (const id of ids) {
      const tenant = db.tenants.find((t) => t.tenantId === id)
      if (!tenant || tenant.delFlag === '2') return err('资源不存在', 404)
      if (id === 1) return err('平台默认租户不允许删除')
      const count = activeUserCount(id)
      if (count > 0) return err(`该租户下存在 ${count} 个用户，请先处理后再删除`)
    }
    for (const id of ids) {
      const tenant = db.tenants.find((t) => t.tenantId === id)
      if (tenant) (tenant as TenantInfo & { delFlag?: string }).delFlag = '2'
    }
    saveDb()
    return ok(null)
  }),

  // T2 详情（admins 为当前管理员，US-04 回显）
  mockRule('get', /^\/system\/tenant\/(\d+)$/, (ctx) => {
    const guard = requireSuperAdmin(ctx)
    if (guard.denied) return guard.res
    const tenant = loadDb().tenants.find((t) => t.tenantId === Number(ctx.params[0]))
    if (!tenant || tenant.delFlag === '2') return err('资源不存在', 404)
    const admin = adminOf(tenant)
    return { code: 200, msg: '操作成功', data: withUserCount(tenant), admins: admin ? [admin] : [] }
  }),

  // T3 新增（编码唯一校验 AC3）
  mockRule('post', /^\/system\/tenant$/, (ctx) => {
    const guard = requireSuperAdmin(ctx)
    if (guard.denied) return guard.res
    const body = (ctx.body ?? {}) as Partial<TenantInfo>
    if (!body.tenantName) return err('公司名称不能为空')
    if (!body.tenantCode) return err('租户编码不能为空')
    const db = loadDb()
    if (db.tenants.some((t) => t.delFlag !== '2' && t.tenantCode === body.tenantCode)) {
      return err('租户编码已存在')
    }
    const maxId = Math.max(0, ...db.tenants.map((t) => t.tenantId))
    db.tenants.push({
      tenantId: maxId + 1,
      tenantCode: body.tenantCode,
      tenantName: body.tenantName,
      contactUserName: body.contactUserName,
      contactPhone: body.contactPhone,
      status: body.status ?? '0',
      remark: body.remark,
      createTime: new Date().toLocaleString('zh-CN', { hour12: false }),
    })
    saveDb()
    return ok(null)
  }),

  // T4 编辑
  mockRule('put', /^\/system\/tenant$/, (ctx) => {
    const guard = requireSuperAdmin(ctx)
    if (guard.denied) return guard.res
    const body = (ctx.body ?? {}) as Partial<TenantInfo>
    const db = loadDb()
    const tenant = db.tenants.find((t) => t.tenantId === Number(body.tenantId))
    if (!tenant || tenant.delFlag === '2') return err('资源不存在', 404)
    if (body.tenantCode && db.tenants.some((t) => t.delFlag !== '2' && t.tenantId !== tenant.tenantId && t.tenantCode === body.tenantCode)) {
      return err('租户编码已存在')
    }
    Object.assign(tenant, {
      tenantName: body.tenantName ?? tenant.tenantName,
      tenantCode: body.tenantCode ?? tenant.tenantCode,
      contactUserName: body.contactUserName,
      contactPhone: body.contactPhone,
      remark: body.remark,
    })
    saveDb()
    return ok(null)
  }),
]
