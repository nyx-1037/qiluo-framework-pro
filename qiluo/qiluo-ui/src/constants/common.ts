/**
 * 通用枚举/协议常量（与后端 qiluo-common 的 constant/enums 对应）
 *
 * 约定：页面与工具不得内联这些编码字面量，统一从本文件引用；
 * 各编码族的展示标签（如"正常/停用"）仍由使用处自行决定。
 */

/** AjaxResult 响应码（对应后端 HttpStatus：200 成功 / 401 未授权 / 403 禁止 / 404 资源不存在·跨租户守卫 ADR-08 / 423 已临时封禁 / 429 需验证码 / 601 警告提示） */
export const CODE = {
  SUCCESS: 200,
  UNAUTHORIZED: 401,
  FORBIDDEN: 403,
  NOT_FOUND: 404,
  LOCKED: 423,
  TOO_MANY_REQUESTS: 429,
} as const

/** 通用状态编码 char(1)：正常/启用/显示/默认存储 等（对应后端 UserStatus） */
export const STATUS = {
  NORMAL: '0',
  DISABLE: '1',
} as const

/** 操作日志成败编码：0 成功 / 1 失败（对应后端 BusinessStatus） */
export const OPERATE_STATUS = {
  SUCCESS: '0',
  FAIL: '1',
} as const

/** 限流日志事件类型（对应 sys_rate_limit_log.type：1 验证码挑战 / 2 临时封禁 / 3 黑名单拒绝） */
export const RATE_LIMIT_LOG_TYPE = {
  CAPTCHA: '1',
  BAN: '2',
  BLACKLIST: '3',
} as const

/** 定时任务触发类型（对应 sys_scheduled_task.trigger_type） */
export const JOB_TRIGGER_TYPE = {
  CRON: 'CRON',
  FIXED_RATE: 'FIXED_RATE',
  FIXED_DELAY: 'FIXED_DELAY',
} as const

/** 定时任务并发策略（对应 sys_scheduled_task.concurrency；SERIAL=上次未结束则跳过，PARALLEL=允许并行） */
export const JOB_CONCURRENCY = {
  SERIAL: 'SERIAL',
  PARALLEL: 'PARALLEL',
} as const

/** 定时任务执行域（对应 sys_scheduled_task.scope；CLUSTER=集群单实例，INSTANCE=每节点都执行） */
export const JOB_SCOPE = {
  CLUSTER: 'CLUSTER',
  INSTANCE: 'INSTANCE',
} as const

/** 定时任务执行结果（对应 sys_scheduled_task_log.outcome / last_result） */
export const JOB_OUTCOME = {
  SUCCESS: 'SUCCESS',
  FAILED: 'FAILED',
  TIMEOUT: 'TIMEOUT',
  SKIPPED: 'SKIPPED',
} as const

/** 定时任务跳过原因（对应 sys_scheduled_task_log.skip_code） */
export const JOB_SKIP_CODE = {
  RUNNING: 'RUNNING',
  CLUSTER_BUSY: 'CLUSTER_BUSY',
  LOCK_FAIL: 'LOCK_FAIL',
  DISABLED: 'DISABLED',
  NO_HANDLER: 'NO_HANDLER',
} as const

/** 定时任务触发来源（对应 sys_scheduled_task_log.trigger_source） */
export const JOB_TRIGGER_SOURCE = {
  SCHEDULE: 'SCHEDULE',
  MANUAL: 'MANUAL',
  STARTUP: 'STARTUP',
} as const

/** 布尔型字段编码 char(1)：是/否（如 is_default、supports_thinking） */
export const FLAG = {
  YES: '1',
  NO: '0',
} as const

/** 反向布尔编码 char(1)：0=是 / 1=否（如 is_cache 0缓存、is_frame 0外链，对应后端 UserConstants.YES_FRAME/NO_FRAME） */
export const FLAG_INVERTED = {
  YES: '0',
  NO: '1',
} as const

/** Y/N 型字段编码：如 is_https、config_type（对应后端 UserConstants.YES/NO） */
export const YES_NO = {
  YES: 'Y',
  NO: 'N',
} as const

/** 本地存储 key（token 走 Cookie，其余 localStorage/sessionStorage） */
export const STORAGE_KEYS = {
  TOKEN: 'Qiluo-Token',
  THEME: 'ql-theme',
  SETTINGS: 'ql-settings',
  TAGS: 'ql-tags',
} as const
