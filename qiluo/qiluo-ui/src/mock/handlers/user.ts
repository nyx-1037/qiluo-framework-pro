// 用户归属管理 handler（02 §5.4 U1-U6 + authRole/authModule 桩；§5.7 防伪造总则）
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
import { ROLE_ID_BY_KEY, ROLE_KEY_BY_ID, ROLE_POOL } from '../personas'
import type { MockUser } from '../data/user'
import type { SysUser } from '@/types/api'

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

/** 列表/详情出参：剥密码 + join tenantName/deptName（停用部门追加标记）/postNames + roleIds */
function toRow(u: MockUser): SysUser {
  const db = loadDb()
  const { password: _pwd, roleKeys: _rk, delFlag: _df, ...rest } = u
  const tenant = db.tenants.find((t) => t.tenantId === u.tenantId)
  const dept = u.deptId ? db.depts.find((d) => d.deptId === u.deptId) : undefined
  const deptName = dept ? (dept.status === '1' ? `${dept.deptName}（已停用）` : dept.deptName) : undefined
  const posts = (u.postIds ?? [])
    .map((pid) => db.posts.find((p) => p.postId === pid)?.postName)
    .filter((n): n is string => !!n)
  return {
    ...(rest as SysUser),
    roleIds: u.roleKeys.map((k) => ROLE_ID_BY_KEY[k] ?? 2),
    tenantName: tenant?.tenantName,
    deptName,
    postNames: posts.join(',') || undefined,
  }
}

/** 提交侧部门/岗位归属校验（US-12 AC5：归属失效统一提示） */
function validateOwnership(db: ReturnType<typeof loadDb>, tenantId: number, body: Partial<MockUser>): string | null {
  if (body.deptId) {
    const dept = db.depts.find((d) => d.deptId === Number(body.deptId))
    if (!dept || dept.tenantId !== tenantId || dept.status !== '0') {
      return '部门/岗位状态已变更，请重新选择'
    }
  }
  for (const pid of body.postIds ?? []) {
    const post = db.posts.find((p) => p.postId === Number(pid))
    if (!post || post.tenantId !== tenantId || post.status !== '0') {
      return '部门/岗位状态已变更，请重新选择'
    }
  }
  return null
}

export const userRules = [
  // U6 用户候选远程搜索（负责人/管理员候选，US-07 AC4 / US-04 AC1）
  mockRule('get', /^\/system\/user\/optionselect$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const scope = scopeOf(guard.ident, qnum(ctx, 'tenantId'))
    const keyword = qstr(ctx, 'keyword')
    const list = loadDb()
      .users.filter((u) => u.delFlag !== '2' && u.status === '0')
      .filter((u) => (scope === undefined ? true : u.tenantId === scope))
      .filter((u) =>
        keyword ? u.userName.includes(keyword) || (u.nickName ?? '').includes(keyword) : true,
      )
      .map((u) => ({ userId: u.userId, userName: u.userName, nickName: u.nickName ?? '', status: u.status ?? '0' }))
    const { pageNum, pageSize } = qpage(ctx)
    const paged = paginate(list, pageNum, pageSize)
    return page(paged.total, paged.rows)
  }),

  // U1 用户分页列表（rows 增 tenantName/deptName/postNames）
  mockRule('get', /^\/system\/user\/list$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const scope = scopeOf(guard.ident, qnum(ctx, 'tenantId'))
    const userName = qstr(ctx, 'userName')
    const phonenumber = qstr(ctx, 'phonenumber')
    const status = qstr(ctx, 'status')
    const list = loadDb()
      .users.filter((u) => u.delFlag !== '2')
      .filter((u) => (scope === undefined ? true : u.tenantId === scope))
      .filter((u) => (userName ? u.userName.includes(userName) : true))
      .filter((u) => (phonenumber ? (u.phonenumber ?? '').includes(phonenumber) : true))
      .filter((u) => (status ? u.status === status : true))
      .map(toRow)
    const { pageNum, pageSize } = qpage(ctx)
    const paged = paginate(list, pageNum, pageSize)
    return page(paged.total, paged.rows)
  }),

  // changeStatus / resetPwd / authRole / authModule（路径先于详情规则注册）
  mockRule('put', /^\/system\/user\/changeStatus$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const body = (ctx.body ?? {}) as { userId?: number; status?: string }
    const user = loadDb().users.find((u) => u.userId === Number(body.userId))
    if (!user) return err('资源不存在', 404)
    // 公司管理员动超管 → 403（U5 契约）；须先于归属守卫执行，否则超管恒属租户 1 会被跨租户 404 吞掉（缺陷 D3/P12）
    if (!guard.ident!.isSuperAdmin && user.userId === 1) return err('无操作权限', 403)
    if (!tenantGuard(guard.ident, user.tenantId)) return err('资源不存在', 404)
    user.status = body.status ?? '0'
    saveDb()
    return ok(null)
  }),
  mockRule('put', /^\/system\/user\/resetPwd$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const body = (ctx.body ?? {}) as { userId?: number; password?: string }
    const user = loadDb().users.find((u) => u.userId === Number(body.userId))
    if (!user) return err('资源不存在', 404)
    // 公司管理员动超管 → 403（U5 契约）；先于归属守卫（缺陷 D3/P12 同 changeStatus）
    if (!guard.ident!.isSuperAdmin && user.userId === 1) return err('无操作权限', 403)
    if (!tenantGuard(guard.ident, user.tenantId)) return err('资源不存在', 404)
    user.password = body.password ?? user.password
    saveDb()
    return ok(null)
  }),
  mockRule('put', /^\/system\/user\/authRole$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const userId = qnum(ctx, 'userId')
    const roleIds = (qstr(ctx, 'roleIds') ?? '').split(',').filter(Boolean).map(Number)
    const user = loadDb().users.find((u) => u.userId === userId)
    if (!user || !tenantGuard(guard.ident, user.tenantId)) return err('资源不存在', 404)
    user.roleKeys = roleIds.map((id) => ROLE_KEY_BY_ID[id] ?? 'common')
    saveDb()
    return ok(null)
  }),
  mockRule('put', /^\/system\/user\/authModule$/, () => ok(null)),
  mockRule('get', /^\/system\/user\/authModule\/(\d+)$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const user = loadDb().users.find((u) => u.userId === Number(ctx.params[0]))
    if (!user || !tenantGuard(guard.ident, user.tenantId)) return err('资源不存在', 404)
    return { code: 200, msg: '操作成功', data: toRow(user), modules: [] }
  }),

  // U3 新增（tenantId 仅超管生效；公司管理员强制会话租户 US-17 AC2）
  mockRule('post', /^\/system\/user$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const ident = guard.ident!
    const body = (ctx.body ?? {}) as Partial<MockUser>
    if (!body.userName) return err('用户名称不能为空')
    if (!body.nickName) return err('用户昵称不能为空')
    const db = loadDb()
    if (db.users.some((u) => u.delFlag !== '2' && u.userName === body.userName)) {
      return err('用户账号已存在')
    }
    const tenantId = ident.isSuperAdmin ? Number(body.tenantId) : ident.user.tenantId
    if (!tenantId) return err('请选择归属公司')
    const invalid = validateOwnership(db, tenantId, body)
    if (invalid) return err(invalid)
    const maxId = Math.max(0, ...db.users.map((u) => u.userId))
    db.users.push({
      userId: maxId + 1,
      tenantId,
      deptId: body.deptId ? Number(body.deptId) : null,
      userName: body.userName,
      nickName: body.nickName,
      password: body.password ?? '123456',
      phonenumber: body.phonenumber,
      email: body.email,
      sex: body.sex ?? '2',
      status: body.status ?? '0',
      remark: body.remark,
      roleKeys: (body.roleIds ?? []).map((id) => ROLE_KEY_BY_ID[Number(id)] ?? 'common'),
      postIds: (body.postIds ?? []).map(Number),
      createTime: new Date().toLocaleString('zh-CN', { hour12: false }),
    })
    saveDb()
    return ok(null)
  }),

  // U4 编辑（禁改 tenantId：归属变更不在 V1 范围，服务端忽略该字段）
  mockRule('put', /^\/system\/user$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const ident = guard.ident!
    const body = (ctx.body ?? {}) as Partial<MockUser>
    const db = loadDb()
    const user = db.users.find((u) => u.userId === Number(body.userId))
    if (!user) return err('资源不存在', 404)
    // 公司管理员动超管 → 403（U5 契约）；先于归属守卫（缺陷 D3/P12 同 changeStatus）
    if (!ident.isSuperAdmin && user.userId === 1) return err('无操作权限', 403)
    if (!tenantGuard(ident, user.tenantId)) return err('资源不存在', 404)
    if (body.userName && db.users.some((u) => u.delFlag !== '2' && u.userId !== user.userId && u.userName === body.userName)) {
      return err('用户账号已存在')
    }
    const invalid = validateOwnership(db, user.tenantId, body)
    if (invalid) return err(invalid)
    Object.assign(user, {
      userName: body.userName ?? user.userName,
      nickName: body.nickName ?? user.nickName,
      phonenumber: body.phonenumber,
      email: body.email,
      sex: body.sex ?? user.sex,
      status: body.status ?? user.status,
      remark: body.remark,
      deptId: body.deptId !== undefined ? (body.deptId ? Number(body.deptId) : null) : user.deptId,
    })
    if (body.postIds) user.postIds = body.postIds.map(Number)
    if (body.roleIds) user.roleKeys = body.roleIds.map((id) => ROLE_KEY_BY_ID[Number(id)] ?? 'common')
    saveDb()
    return ok(null)
  }),

  // 删除（批量）
  mockRule('delete', /^\/system\/user\/(\d+(?:,\d+)*)$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const ids = (ctx.params[0] ?? '').split(',').map(Number)
    const db = loadDb()
    for (const id of ids) {
      const user = db.users.find((u) => u.userId === id)
      if (!user) return err('资源不存在', 404)
      // 公司管理员动超管 → 403（U5 契约）；先于归属守卫（缺陷 D3/P12）
      if (user.userId === 1 && !guard.ident!.isSuperAdmin) return err('无操作权限', 403)
      if (!tenantGuard(guard.ident, user.tenantId)) return err('资源不存在', 404)
      if (user.userId === 1) return err('不允许删除超级管理员')
    }
    for (const id of ids) {
      const user = db.users.find((u) => u.userId === id)
      if (user) user.delFlag = '2'
    }
    saveDb()
    return ok(null)
  }),

  // U2 详情（data=用户、roleIds/roles/postIds 平铺顶层；跨租户 404）
  mockRule('get', /^\/system\/user\/(\d+)$/, (ctx) => {
    const guard = requireOrgAdmin(ctx)
    if (guard.denied) return guard.res
    const user = loadDb().users.find((u) => u.userId === Number(ctx.params[0]))
    if (!user || !tenantGuard(guard.ident, user.tenantId)) return err('资源不存在', 404)
    const row = toRow(user)
    return {
      code: 200,
      msg: '操作成功',
      data: row,
      roleIds: row.roleIds,
      postIds: user.postIds ?? [],
      roles: ROLE_POOL,
    }
  }),
]
