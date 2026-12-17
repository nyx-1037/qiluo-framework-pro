// 部门管理 handler（02 §5.2 D1-D9；非超管强制会话租户，§5.7 防伪造总则）
import {
  err,
  getIdentity,
  loadDb,
  mockRule,
  ok,
  qnum,
  qstr,
  saveDb,
  type MockContext,
  type MockIdentity,
} from '../engine'
import type { DeptItem, DeptTreeNode } from '@/types/api'

// 组织域接口守卫：超管或公司管理员可调（普通角色 V1 不授，403）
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

function withLeaderName(d: DeptItem): DeptItem {
  if (!d.leaderUserId) return { ...d, leaderName: d.leaderName }
  const u = loadDb().users.find((x) => x.userId === d.leaderUserId)
  return { ...d, leaderName: u?.nickName ?? d.leaderName }
}

function buildDeptTree(list: DeptItem[]): DeptTreeNode[] {
  const map = new Map<number, DeptTreeNode>()
  const roots: DeptTreeNode[] = []
  for (const d of list) map.set(d.deptId, { id: d.deptId, label: d.deptName, status: d.status })
  // 按 parentId 关联（seed 平铺无 children）
  const byId = new Map<number, DeptItem>(list.map((d) => [d.deptId, d]))
  for (const d of list) {
    const node = map.get(d.deptId)!
    const parent = d.parentId ? byId.get(d.parentId) : undefined
    if (parent && map.has(parent.deptId)) {
      const parentNode = map.get(parent.deptId)!
      ;(parentNode.children ??= []).push(node)
    } else {
      roots.push(node)
    }
  }
  const sortRec = (nodes: DeptTreeNode[]) => {
    nodes.sort((a, b) => {
      const oa = byId.get(a.id)?.orderNum ?? 0
      const ob = byId.get(b.id)?.orderNum ?? 0
      return oa - ob
    })
    for (const n of nodes) if (n.children?.length) sortRec(n.children)
  }
  sortRec(roots)
  return roots
}

function descendantsOf(list: DeptItem[], rootId: number): Set<number> {
  const ids = new Set<number>([rootId])
  let grew = true
  while (grew) {
    grew = false
    for (const d of list) {
      if (d.parentId && ids.has(d.parentId) && !ids.has(d.deptId)) {
        ids.add(d.deptId)
        grew = true
      }
    }
  }
  return ids
}

export const deptRules = [
  // D8 树选择数据源（先注册，避免被 D2 路径参数吞掉）
  mockRule('get', /^\/system\/dept\/treeselect$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const status = qstr(ctx, 'status')
    const scope = scopeOf(guard.ident, qnum(ctx, 'tenantId'))
    const list = loadDb()
      .depts.filter((d) => (scope === undefined ? true : d.tenantId === scope))
      .filter((d) => (status ? d.status === status : true))
    return ok(buildDeptTree(list))
  }),

  // D9 平铺简表
  mockRule('get', /^\/system\/dept\/optionselect$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const status = qstr(ctx, 'status')
    const scope = scopeOf(guard.ident, qnum(ctx, 'tenantId'))
    const list = loadDb()
      .depts.filter((d) => (scope === undefined ? true : d.tenantId === scope))
      .filter((d) => (status ? d.status === status : true))
      .map((d) => ({ value: d.deptId, label: d.deptName, extra: withLeaderName(d).leaderName }))
    return ok(list)
  }),

  // D3 编辑排除自身及子孙
  mockRule('get', /^\/system\/dept\/list\/exclude\/(\d+)$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const excludeId = Number(ctx.params[0])
    const db = loadDb()
    const target = db.depts.find((d) => d.deptId === excludeId)
    if (!target) return err('资源不存在', 404)
    if (!tenantGuard(guard.ident, target.tenantId)) return err('资源不存在', 404)
    const excluded = descendantsOf(db.depts, excludeId)
    const list = db.depts
      .filter((d) => tenantGuard(guard.ident, d.tenantId))
      .filter((d) => !excluded.has(d.deptId))
      .map(withLeaderName)
    return ok(list)
  }),

  // D1 平铺列表（前端组树）
  mockRule('get', /^\/system\/dept\/list$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const deptName = qstr(ctx, 'deptName')
    const status = qstr(ctx, 'status')
    const scope = scopeOf(guard.ident, qnum(ctx, 'tenantId'))
    const list = loadDb()
      .depts.filter((d) => (scope === undefined ? true : d.tenantId === scope))
      .filter((d) => (deptName ? d.deptName.includes(deptName) : true))
      .filter((d) => (status ? d.status === status : true))
      .map(withLeaderName)
    return ok(list)
  }),

  // D6 启停
  mockRule('put', /^\/system\/dept\/changeStatus$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const body = (ctx.body ?? {}) as { deptId?: number; status?: string }
    const dept = loadDb().depts.find((d) => d.deptId === Number(body.deptId))
    if (!dept || !tenantGuard(guard.ident, dept.tenantId)) return err('资源不存在', 404)
    dept.status = body.status ?? '0'
    saveDb()
    return ok(null)
  }),

  // D7 删除（子部门/部门用户守卫，US-08 AC1/AC2）
  mockRule('delete', /^\/system\/dept\/(\d+)$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const deptId = Number(ctx.params[0])
    const db = loadDb()
    const dept = db.depts.find((d) => d.deptId === deptId)
    if (!dept || !tenantGuard(guard.ident, dept.tenantId)) return err('资源不存在', 404)
    const childCount = db.depts.filter((d) => d.parentId === deptId).length
    if (childCount > 0) return err(`存在 ${childCount} 个子部门，请先处理`)
    const userCount = db.users.filter((u) => u.deptId === deptId && u.delFlag !== '2').length
    if (userCount > 0) return err(`该部门下存在 ${userCount} 个用户，请先转移用户`)
    db.depts = db.depts.filter((d) => d.deptId !== deptId)
    saveDb()
    return ok(null)
  }),

  // D4 新增（同租户名称唯一；父部门归属校验）
  mockRule('post', /^\/system\/dept$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const ident = guard.ident!
    const body = (ctx.body ?? {}) as Partial<DeptItem>
    if (!body.deptName) return err('部门名称不能为空')
    const db = loadDb()
    const tenantId = ident.isSuperAdmin ? Number(body.tenantId) : ident.user.tenantId
    if (!tenantId) return err('请选择归属公司')
    const parentId = Number(body.parentId ?? 0)
    if (parentId !== 0) {
      const parent = db.depts.find((d) => d.deptId === parentId)
      if (!parent || parent.tenantId !== tenantId) return err('上级部门已失效，请刷新后重试')
    }
    if (db.depts.some((d) => d.tenantId === tenantId && d.deptName === body.deptName)) {
      return err('部门名称已存在')
    }
    const maxId = Math.max(0, ...db.depts.map((d) => d.deptId))
    db.depts.push({
      deptId: maxId + 1,
      tenantId,
      parentId,
      deptName: body.deptName,
      leaderUserId: body.leaderUserId,
      phone: body.phone,
      orderNum: body.orderNum ?? 0,
      status: body.status ?? '0',
    })
    saveDb()
    return ok(null)
  }),

  // D5 编辑（禁选自身/子孙为上级 US-07 AC2）
  mockRule('put', /^\/system\/dept$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const body = (ctx.body ?? {}) as Partial<DeptItem>
    const db = loadDb()
    const dept = db.depts.find((d) => d.deptId === Number(body.deptId))
    if (!dept || !tenantGuard(guard.ident!, dept.tenantId)) return err('资源不存在', 404)
    const parentId = Number(body.parentId ?? dept.parentId)
    if (parentId !== 0) {
      if (parentId === dept.deptId) return err('上级部门不能选择自身或下级')
      const excluded = descendantsOf(db.depts, dept.deptId)
      if (excluded.has(parentId)) return err('上级部门不能选择自身或下级')
      const parent = db.depts.find((d) => d.deptId === parentId)
      if (!parent || parent.tenantId !== dept.tenantId) return err('上级部门已失效，请刷新后重试')
    }
    if (body.deptName && db.depts.some((d) => d.tenantId === dept.tenantId && d.deptId !== dept.deptId && d.deptName === body.deptName)) {
      return err('部门名称已存在')
    }
    Object.assign(dept, {
      parentId,
      deptName: body.deptName ?? dept.deptName,
      leaderUserId: body.leaderUserId,
      phone: body.phone,
      orderNum: body.orderNum ?? dept.orderNum,
      status: body.status ?? dept.status,
    })
    saveDb()
    return ok(null)
  }),

  // D2 详情（跨租户 404，ADR-08）
  mockRule('get', /^\/system\/dept\/(\d+)$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const dept = loadDb().depts.find((d) => d.deptId === Number(ctx.params[0]))
    if (!dept || !tenantGuard(guard.ident!, dept.tenantId)) return err('资源不存在', 404)
    return ok(withLeaderName(dept))
  }),
]
