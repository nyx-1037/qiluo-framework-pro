// mock 引擎（ADR-09）：axios 请求拦截器按规则表接管命中请求，未命中透传真实 adapter；
// 300-800ms 延迟注入 + 500/403/404 错误注入（localStorage 配置，运行时可改）+ localStorage 持久化（US-28 AC1）
import type { AxiosInstance, AxiosResponse, InternalAxiosRequestConfig } from 'axios'
import type { DeptItem, PostItem, TenantBrief, TenantInfo } from '@/types/api'
import { seedTenants } from './data/tenant'
import { seedDepts } from './data/dept'
import { seedPosts } from './data/post'
import type { MockUser } from './data/user'
import { seedUsers } from './data/user'

// ============ 数据库形态（localStorage 持久化，刷新不丢） ============

export interface MockSession {
  userName: string
  /** 超管视角租户（null=全量视角；仅超管会话可非空） */
  viewTenantId: number | null
}

export interface MockDb {
  tenants: TenantInfo[]
  depts: DeptItem[]
  posts: PostItem[]
  users: MockUser[]
  sessions: Record<string, MockSession>
}

const DB_KEY = 'qiluo-mock-db-v1'
const FAIL_KEY = 'qiluo-mock-fail'

let db: MockDb | null = null

export function loadDb(): MockDb {
  if (db) return db
  try {
    const raw = localStorage.getItem(DB_KEY)
    if (raw) {
      db = JSON.parse(raw) as MockDb
      return db
    }
  } catch {
    // 持久化数据损坏即重建种子
  }
  db = {
    tenants: seedTenants.map((t) => ({ ...t })),
    depts: seedDepts.map((d) => ({ ...d })),
    posts: seedPosts.map((p) => ({ ...p })),
    users: seedUsers.map((u) => ({ ...u })),
    sessions: {},
  }
  saveDb()
  return db
}

export function saveDb() {
  if (db) localStorage.setItem(DB_KEY, JSON.stringify(db))
}

/** 重建种子数据（控制台 window.$mockReset() 调用） */
export function resetDb() {
  db = null
  localStorage.removeItem(DB_KEY)
  loadDb()
}

// ============ 请求上下文与规则 ============

export interface MockContext {
  /** 正则捕获组（path 参数） */
  params: string[]
  query: Record<string, unknown>
  body: unknown
  headers: Record<string, unknown>
}

export type MockHandler = (ctx: MockContext) => unknown

export interface MockRule {
  method: string[]
  pattern: RegExp
  handler: MockHandler
}

export function mockRule(method: string, pattern: RegExp, handler: MockHandler): MockRule {
  return { method: [method], pattern, handler }
}

// query 取值助手（axios params 值可能为 string/number/undefined）
export function qstr(ctx: MockContext, key: string): string | undefined {
  const v = ctx.query[key]
  if (v === undefined || v === null || v === '') return undefined
  return String(v)
}

export function qnum(ctx: MockContext, key: string): number | undefined {
  const s = qstr(ctx, key)
  if (s === undefined) return undefined
  const n = Number(s)
  return Number.isNaN(n) ? undefined : n
}

export function qpage(ctx: MockContext): { pageNum: number; pageSize: number } {
  return { pageNum: qnum(ctx, 'pageNum') ?? 1, pageSize: qnum(ctx, 'pageSize') ?? 10 }
}

// ============ 响应构造（HTTP 200 + body code，对齐 AjaxResult/TableDataInfo） ============

export const ok = (data?: unknown) => ({ code: 200, msg: '操作成功', data })

export const err = (msg: string, code = 500) => ({ code, msg })

export const page = (total: number, rows: unknown[]) => ({
  code: 200,
  msg: '查询成功',
  total,
  rows,
})

/** 分页切片 */
export function paginate<T>(list: T[], pageNum: number, pageSize: number): { total: number; rows: T[] } {
  const start = (pageNum - 1) * pageSize
  return { total: list.length, rows: list.slice(start, start + pageSize) }
}

function buildResponse(config: InternalAxiosRequestConfig, body: unknown): AxiosResponse {
  return { data: body, status: 200, statusText: 'OK', headers: {}, config }
}

function parseBody(data: unknown): unknown {
  if (typeof data !== 'string' || !data) return data ?? null
  try {
    return JSON.parse(data)
  } catch {
    return data
  }
}

// ============ 延迟 / 错误注入（US-30：联调异常态可模拟） ============

export async function delay(): Promise<void> {
  const ms = 300 + Math.random() * 500
  await new Promise((resolve) => setTimeout(resolve, ms))
}

function failMessage(code: number): string {
  if (code === 403) return 'mock 注入：无操作权限（403）'
  if (code === 404) return 'mock 注入：资源不存在或无权访问（404）'
  return 'mock 注入：服务端异常（500）'
}

function getFailInjection(url: string): number | null {
  try {
    const raw = localStorage.getItem(FAIL_KEY)
    if (!raw) return null
    const conf = JSON.parse(raw) as { keyword?: string; code?: number }
    if (conf.keyword && url.includes(conf.keyword)) return conf.code ?? 500
  } catch {
    // 配置损坏视为无注入
  }
  return null
}

// 控制台错误注入：$mockFail('/system/tenant/list', 500) / $mockFail(null) 关闭
declare global {
  interface Window {
    $mockFail?: (keyword: string | null, code?: number) => void
    $mockReset?: () => void
  }
}
if (typeof window !== 'undefined') {
  window.$mockFail = (keyword, code = 500) => {
    if (!keyword) localStorage.removeItem(FAIL_KEY)
    else localStorage.setItem(FAIL_KEY, JSON.stringify({ keyword, code }))
  }
  window.$mockReset = resetDb
}

// ============ 会话身份（登录链 handler 写 sessions，业务 handler 读身份） ============

export interface MockIdentity {
  user: MockUser
  token: string
  isSuperAdmin: boolean
  isCompanyAdmin: boolean
  viewTenantId: number | null
  /** 会话归属公司（超管全量视角为 null，与 getInfo.tenant 契约一致） */
  tenant: TenantBrief | null
  permissions: string[]
  /** 数据范围租户：非超管=归属租户；超管视角=viewTenantId；超管全量=undefined（ADR-06） */
  scopeTenantId: number | undefined
}

export function tenantBrief(t: TenantInfo): TenantBrief {
  return { tenantId: t.tenantId, tenantName: t.tenantName, tenantCode: t.tenantCode, status: t.status }
}

export function getIdentity(ctx: MockContext): MockIdentity | null {
  const database = loadDb()
  const auth = String(ctx.headers.Authorization ?? ctx.headers.authorization ?? '')
  const token = auth.replace(/^Bearer\s+/i, '').trim()
  const session = database.sessions[token]
  if (!session) return null
  const user = database.users.find((u) => u.userName === session.userName)
  if (!user || user.delFlag === '2') return null

  const isSuperAdmin = user.userId === 1
  const isCompanyAdmin = !isSuperAdmin && user.roleKeys.includes('company_admin')
  const viewTenantId = isSuperAdmin ? (session.viewTenantId ?? null) : null
  let scopeTenantId: number | undefined
  if (!isSuperAdmin) {
    scopeTenantId = user.tenantId
  } else if (viewTenantId !== null) {
    scopeTenantId = viewTenantId
  }
  const viewed = viewTenantId !== null ? database.tenants.find((t) => t.tenantId === viewTenantId) : undefined
  const own = database.tenants.find((t) => t.tenantId === user.tenantId)
  const tenant = viewed
    ? tenantBrief(viewed)
    : isSuperAdmin
      ? null
      : own
        ? tenantBrief(own)
        : null
  return { user, token, isSuperAdmin, isCompanyAdmin, viewTenantId, tenant, scopeTenantId, permissions: [] }
}

// ============ installMock：单点挂载（request.ts 静态门控调用） ============

/**
 * 挂载 mock adapter：注册请求拦截器，命中规则表的请求改走 mock（延迟+错误注入+handler），
 * 未命中保持原 adapter 透传（联调期可混合）。业务代码零感知（US-28 AC3）。
 */
export function installMock(service: AxiosInstance, rules: MockRule[]) {
  loadDb()
  const findRule = (method: string, url: string): MockRule | undefined =>
    rules.find((r) => r.method.includes(method) && r.pattern.test(url))
  service.interceptors.request.use((config) => {
    const method = (config.method ?? 'get').toLowerCase()
    const url = config.url ?? ''
    const matched = findRule(method, url)
    if (!matched) return config
    config.adapter = async (reqConfig: InternalAxiosRequestConfig) => {
      await delay()
      const fail = getFailInjection(url)
      if (fail) {
        return buildResponse(reqConfig, { code: fail, msg: failMessage(fail) })
      }
      const match = url.match(matched.pattern)
      const ctx: MockContext = {
        params: match ? match.slice(1) : [],
        query: (reqConfig.params ?? {}) as Record<string, unknown>,
        body: parseBody(reqConfig.data),
        headers: (reqConfig.headers ?? {}) as Record<string, unknown>,
      }
      const body = await matched.handler(ctx)
      return buildResponse(reqConfig, body)
    }
    return config
  })
}
