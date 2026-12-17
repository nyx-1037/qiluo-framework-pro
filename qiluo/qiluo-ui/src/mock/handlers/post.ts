// 岗位管理 handler（02 §5.3 P1-P7；非超管强制会话租户，§5.7 防伪造总则）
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
import type { PostItem } from '@/types/api'

type Guarded = { denied: true; res: { code: number; msg: string } } | { denied: false; ident: MockIdentity }

function requireOrgAdmin(ctx: MockContext): Guarded {
  const ident = getIdentity(ctx)
  if (!ident) return { denied: true, res: err('认证失败，无法获取用户信息', 401) }
  if (!ident.isSuperAdmin && !ident.isCompanyAdmin) return { denied: true, res: err('无操作权限', 403) }
  return { denied: false, ident }
}

/** 数据范围租户（US-26/ADR-06，缺陷 D2/P11 修复）：非超管=归属租户；超管视角=viewTenantId（视角优先于显式参数，与真实 TenantContext 拦截器同构）；超管全量=显式参数/全量 */
function scopeOf(ident: MockIdentity, explicit?: number): number | undefined {
  return ident.scopeTenantId ?? (ident.isSuperAdmin ? explicit : ident.user.tenantId)
}

function tenantGuard(ident: MockIdentity, rowTenantId: number): boolean {
  // 跨租户访问 404（ADR-08）：视角/归属租户须一致；超管全量视角恒放行
  if (ident.scopeTenantId !== undefined) return rowTenantId === ident.scopeTenantId
  return ident.isSuperAdmin
}

/** 岗位已分配用户数（删除守卫 US-11 AC1，含停用用户口径 del_flag='0'） */
function assignedUserCount(postId: number): number {
  return loadDb().users.filter((u) => u.delFlag !== '2' && (u.postIds ?? []).includes(postId)).length
}

export const postRules = [
  // P7 多选下拉数据源（先注册，避免被 P2 路径参数吞掉）
  mockRule('get', /^\/system\/post\/optionselect$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const status = qstr(ctx, 'status')
    const scope = scopeOf(guard.ident, qnum(ctx, 'tenantId'))
    const list = loadDb()
      .posts.filter((p) => (scope === undefined ? true : p.tenantId === scope))
      .filter((p) => (status ? p.status === status : true))
      .map((p) => ({ value: p.postId, label: p.postName, extra: p.postCode }))
    return ok(list)
  }),

  // P1 分页列表
  mockRule('get', /^\/system\/post\/list$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const postName = qstr(ctx, 'postName')
    const postCode = qstr(ctx, 'postCode')
    const status = qstr(ctx, 'status')
    const scope = scopeOf(guard.ident, qnum(ctx, 'tenantId'))
    const list = loadDb()
      .posts.filter((p) => (scope === undefined ? true : p.tenantId === scope))
      .filter((p) => (postName ? p.postName.includes(postName) : true))
      .filter((p) => (postCode ? p.postCode.includes(postCode) : true))
      .filter((p) => (status ? p.status === status : true))
    const { pageNum, pageSize } = qpage(ctx)
    const paged = paginate(list, pageNum, pageSize)
    return page(paged.total, paged.rows)
  }),

  // P5 启停
  mockRule('put', /^\/system\/post\/changeStatus$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const body = (ctx.body ?? {}) as { postId?: number; status?: string }
    const post = loadDb().posts.find((p) => p.postId === Number(body.postId))
    if (!post || !tenantGuard(guard.ident, post.tenantId)) return err('资源不存在', 404)
    post.status = body.status ?? '0'
    saveDb()
    return ok(null)
  }),

  // P6 批量删（已分配用户拒绝）
  mockRule('delete', /^\/system\/post\/(\d+(?:,\d+)*)$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const ids = (ctx.params[0] ?? '').split(',').map(Number)
    const db = loadDb()
    for (const id of ids) {
      const post = db.posts.find((p) => p.postId === id)
      if (!post || !tenantGuard(guard.ident, post.tenantId)) return err('资源不存在', 404)
      const count = assignedUserCount(id)
      if (count > 0) return err(`该岗位已分配给 ${count} 个用户`)
    }
    db.posts = db.posts.filter((p) => !ids.includes(p.postId))
    for (const u of db.users) {
      if (u.postIds?.length) u.postIds = u.postIds.filter((pid) => !ids.includes(pid))
    }
    saveDb()
    return ok(null)
  }),

  // P3 新增（同租户编码唯一 AC3）
  mockRule('post', /^\/system\/post$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const ident = guard.ident!
    const body = (ctx.body ?? {}) as Partial<PostItem>
    if (!body.postName) return err('岗位名称不能为空')
    if (!body.postCode) return err('岗位编码不能为空')
    const db = loadDb()
    const tenantId = ident.isSuperAdmin ? Number(body.tenantId) : ident.user.tenantId
    if (!tenantId) return err('请选择归属公司')
    if (db.posts.some((p) => p.tenantId === tenantId && p.postCode === body.postCode)) {
      return err('岗位编码已存在')
    }
    const maxId = Math.max(0, ...db.posts.map((p) => p.postId))
    db.posts.push({
      postId: maxId + 1,
      tenantId,
      postName: body.postName,
      postCode: body.postCode,
      orderNum: body.orderNum ?? 0,
      status: body.status ?? '0',
    })
    saveDb()
    return ok(null)
  }),

  // P4 编辑
  mockRule('put', /^\/system\/post$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const body = (ctx.body ?? {}) as Partial<PostItem>
    const db = loadDb()
    const post = db.posts.find((p) => p.postId === Number(body.postId))
    if (!post || !tenantGuard(guard.ident!, post.tenantId)) return err('资源不存在', 404)
    if (body.postCode && db.posts.some((p) => p.tenantId === post.tenantId && p.postId !== post.postId && p.postCode === body.postCode)) {
      return err('岗位编码已存在')
    }
    Object.assign(post, {
      postName: body.postName ?? post.postName,
      postCode: body.postCode ?? post.postCode,
      orderNum: body.orderNum ?? post.orderNum,
      status: body.status ?? post.status,
    })
    saveDb()
    return ok(null)
  }),

  // P2 详情（跨租户 404，ADR-08）
  mockRule('get', /^\/system\/post\/(\d+)$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const post = loadDb().posts.find((p) => p.postId === Number(ctx.params[0]))
    if (!post || !tenantGuard(guard.ident!, post.tenantId)) return err('资源不存在', 404)
    return ok(post)
  }),
]
