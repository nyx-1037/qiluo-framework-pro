// 系统监控扩展接口（数据清理）
import request from '@/utils/request'
import type { ApiResponse } from '@/types/api'

// 库表体量信息（行数为 InnoDB 估算值，大小为字节）
export interface CleanupTableInfo {
  tableName?: string
  tableComment?: string
  tableRows?: number
  dataLength?: number
  indexLength?: number
  totalSize?: number
  [key: string]: unknown
}

// 清理目标（key 对应 sys_config 策略键 sys.cleanup.<key>，值为保留天数，0 停用）
export interface CleanupTarget {
  key?: string
  tableName?: string
  description?: string
  retainDays?: number
  enabled?: boolean
  [key: string]: unknown
}

// 全库表体量清单
export function getCleanupTables() {
  return request.get<ApiResponse<CleanupTableInfo[]>>('/monitor/cleanup/tables')
}

// 已注册清理目标清单
export function getCleanupTargets() {
  return request.get<ApiResponse<CleanupTarget[]>>('/monitor/cleanup/targets')
}

// 修改清理策略（保留天数，0 为停用）
export function updateCleanupPolicy(key: string, retainDays: number) {
  return request.put<ApiResponse<null>>(`/monitor/cleanup/policy/${key}`, null, {
    params: { retainDays },
  })
}

// 立即执行清理（keys 为空执行全部已启用目标），返回 key → 删除行数（-1 为跳过）
export function runCleanup(keys?: string[]) {
  return request.post<ApiResponse<Record<string, number>>>('/monitor/cleanup/run', keys ?? [])
}

// ============ 访问限流（分层限流管控） ============

// 角色 RPM 配置项（rpm=null 表示未单独配置，跟随 defaultRpm；0 为不限流）
export interface RoleRateLimit {
  roleId?: number
  roleName?: string
  roleKey?: string
  status?: string
  rpm?: number | null
  [key: string]: unknown
}

// 服务模块 RPM 配置项（rpm=null 表示未启用模块级限流，跟随全局；0 为该模块不限流）
export interface ModuleRateLimit {
  moduleKey?: string
  moduleName?: string
  apiPrefix?: string
  isBase?: string
  rpm?: number | null
  [key: string]: unknown
}

// 限流配置：全局阈值 + 角色/服务模块列表（阈值均为整数；captchaRatio/banRatio 为 RPM 的百分比；黑白名单分号分隔支持 * 通配）
export interface RateLimitConfig {
  enabled?: boolean
  defaultRpm?: number
  ipRpm?: number
  captchaRatio?: number
  banRatio?: number
  banMinutes?: number
  captchaPassMinutes?: number
  ipWhitelist?: string
  ipBlacklist?: string
  roles?: RoleRateLimit[]
  modules?: ModuleRateLimit[]
  [key: string]: unknown
}

// 活跃封禁记录（type: user/ip/mod，mod 的 value 为 moduleKey:userId；实时扫描非历史台账）
export interface RateLimitBan {
  type?: string
  value?: string
  banTime?: string
  remainSeconds?: number
  [key: string]: unknown
}

// 查询限流配置（全局阈值 + 全部角色）
export function getRateLimitConfig() {
  return request.get<ApiResponse<RateLimitConfig>>('/monitor/ratelimit/config')
}

// 保存限流配置（全局阈值 + 各角色 RPM，写 sys_config 即时生效）
export function updateRateLimitConfig(data: RateLimitConfig) {
  return request.put<ApiResponse<null>>('/monitor/ratelimit/config', data)
}

// 查询当前活跃封禁
export function listRateLimitBans() {
  return request.get<ApiResponse<RateLimitBan[]>>('/monitor/ratelimit/bans')
}

// 手动解禁（type: user/ip）
export function unbanRateLimit(type: string, value: string) {
  return request.delete<ApiResponse<null>>(`/monitor/ratelimit/bans/${type}/${encodeURIComponent(value)}`)
}

// 限流日志（type 对应 RATE_LIMIT_LOG_TYPE：1 验证码挑战 / 2 临时封禁 / 3 黑名单拒绝）
export interface RateLimitLog {
  logId?: number
  type?: string
  userName?: string
  ipaddr?: string
  uri?: string
  msg?: string
  logTime?: string
  [key: string]: unknown
}

// 查询限流日志（分页）
export function listRateLimitLogs(params: {
  pageNum?: number
  pageSize?: number
  type?: string
  userName?: string
  ipaddr?: string
}) {
  return request.list<RateLimitLog>('/monitor/ratelimit/log/list', { params })
}

// 清空限流日志
export function cleanRateLimitLogs() {
  return request.delete<ApiResponse<null>>('/monitor/ratelimit/log/clean')
}

// ============ 定时任务（并发调度引擎） ============

// 任务定义（sys_scheduled_task；triggerType/concurrency/scope 取值见 constants/common 的 JOB_* 常量）
export interface ScheduledTask {
  taskId?: number
  taskKey?: string
  taskName?: string
  handlerBean?: string | null
  triggerType?: string
  cronExpr?: string | null
  fixedSeconds?: number | null
  concurrency?: string
  scope?: string
  timeoutMs?: number | null
  enabled?: string
  runCount?: number
  lastRunTime?: string
  lastResult?: string
  remark?: string
  [key: string]: unknown
}

// 任务执行记录（手动执行的同步返回；字段对应后端 TaskRunRecord）
export interface TaskRunRecord {
  outcome?: string
  skipCode?: string
  message?: string
  startTime?: number
  endTime?: number
  durationMs?: number
  [key: string]: unknown
}

// 任务执行日志（sys_scheduled_task_log）
export interface ScheduledTaskLog {
  logId?: number
  taskId?: number
  taskKey?: string
  taskName?: string
  nodeId?: string
  runId?: string
  triggerSource?: string
  fireTime?: string
  endTime?: string
  durationMs?: number
  outcome?: string
  skipCode?: string
  msg?: string
  logTime?: string
  [key: string]: unknown
}

// 查询定时任务列表（分页）
export function listJobs(params: {
  pageNum?: number
  pageSize?: number
  taskKey?: string
  taskName?: string
  enabled?: string
}) {
  return request.list<ScheduledTask>('/monitor/job/list', { params })
}

// 查询任务详情
export function getJob(taskKey: string) {
  return request.get<ApiResponse<ScheduledTask>>(`/monitor/job/${taskKey}`)
}

// 查询可用的任务执行器 Bean 名
export function getJobHandlers() {
  return request.get<ApiResponse<string[]>>('/monitor/job/handlers')
}

// 新增任务（保存即注册调度）
export function addJob(data: ScheduledTask) {
  return request.post<ApiResponse<null>>('/monitor/job', data)
}

// 修改任务（保存即重建触发器）
export function updateJob(data: ScheduledTask) {
  return request.put<ApiResponse<null>>('/monitor/job', data)
}

// 批量删除任务（注销调度）
export function deleteJobs(taskIds: number[]) {
  return request.delete<ApiResponse<null>>(`/monitor/job/${taskIds.join(',')}`)
}

// 修改任务启停状态
export function changeJobStatus(taskId: number, enabled: string) {
  return request.put<ApiResponse<null>>('/monitor/job/changeStatus', { taskId, enabled })
}

// 手动执行一次（同步返回本次执行记录）
export function runJob(taskKey: string) {
  return request.post<ApiResponse<TaskRunRecord>>(`/monitor/job/run/${taskKey}`)
}

// 查询任务执行日志（分页）
export function listJobLogs(params: {
  pageNum?: number
  pageSize?: number
  taskKey?: string
  outcome?: string
  triggerSource?: string
}) {
  return request.list<ScheduledTaskLog>('/monitor/job/log/list', { params })
}

// 清空任务执行日志
export function cleanJobLogs() {
  return request.delete<ApiResponse<null>>('/monitor/job/log/clean')
}
